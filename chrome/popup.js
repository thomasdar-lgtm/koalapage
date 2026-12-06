'use strict';
const $ = (id) => document.getElementById(id);
let tabId = null;
let timer = null;

function show(id, on) { $(id).hidden = !on; }

async function openSettings(on) {
  show('settings', on);
  show('main', !on);
  if (on) {
    const s = await getSettings();
    $('repo').value = s.repo;
    $('token').value = s.token;
    $('shots').checked = s.shots;
    $('testRes').textContent = '';
  }
}

async function save() {
  await browser.storage.local.set({ repo: $('repo').value.trim(), token: $('token').value.trim(), shots: $('shots').checked });
}

function render(st) {
  const busy = !!(st && st.label);
  show('busy', busy);
  $('busyLabel').textContent = busy ? st.label : '';
  show('done', !!(st && st.done));
  show('err', !!(st && st.error));
  $('err').textContent = st && st.error ? 'Échec : ' + st.error : '';
  $('send').disabled = busy;
  $('send').textContent = st && st.done ? 'Renvoyer' : 'Envoyer à Claude';
  return busy;
}

async function poll() {
  const st = await browser.runtime.sendMessage({ type: 'status', tabId });
  if (render(st)) timer = setTimeout(poll, 300);
}

async function init() {
  $('ver').textContent = 'Koalapage Chrome ' + VERSION;
  const [tab] = await browser.tabs.query({ active: true, currentWindow: true });
  tabId = tab.id;
  $('title').textContent = tab.title || 'Page sans titre';
  $('host').textContent = host(tab.url || '');
  const okPage = /^https?:/.test(tab.url || '');
  $('send').disabled = !okPage;
  if (!okPage) { $('err').textContent = 'Cette page ne peut pas être envoyée (page interne du navigateur).'; show('err', true); }
  const s = await getSettings();
  if (!s.token) { await openSettings(true); return; }
  if (okPage) poll();
}

$('gear').onclick = () => openSettings($('settings').hidden);

$('send').onclick = async () => {
  await browser.runtime.sendMessage({ type: 'reset', tabId });
  await browser.runtime.sendMessage({ type: 'send', tabId });
  clearTimeout(timer);
  poll();
};

$('save').onclick = async () => {
  await save();
  const s = await getSettings();
  if (s.token) { await openSettings(false); init(); }
  else { $('testRes').className = 'ko'; $('testRes').textContent = 'Colle ton jeton GitHub'; }
};

$('test').onclick = async () => {
  await save();
  const s = await getSettings();
  $('testRes').className = '';
  $('testRes').textContent = 'Test…';
  let err;
  try { err = await ghTest(s.token, s.repo); } catch (e) { err = 'Pas de connexion : ' + e.message; }
  $('testRes').className = err ? 'ko' : 'ok';
  $('testRes').textContent = err || 'Tout est prêt';
};

// Nouvelle version publiée sur GitHub ?
async function checkUpdate() {
  try {
    const r = await fetch('https://raw.githubusercontent.com/thomasdar-lgtm/koalapage/main/chrome/manifest.json', { cache: 'no-store' });
    const v = (await r.json()).version;
    const a = v.split('.').map(Number), b = VERSION.split('.').map(Number);
    let newer = false;
    for (let i = 0; i < 3; i++) { if ((a[i] || 0) !== (b[i] || 0)) { newer = (a[i] || 0) > (b[i] || 0); break; } }
    if (newer) {
      $('upd').href = `https://github.com/thomasdar-lgtm/koalapage/releases/download/chrome-v${v}/koalapage-chrome.zip`;
      $('upd').textContent = `Nouvelle version ${v} : télécharger, remplacer le dossier, puis ↻ dans chrome://extensions`;
      show('upd', true);
    }
  } catch (e) { /* hors ligne : tant pis */ }
}

init();
checkUpdate();
