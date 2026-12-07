'use strict';
const $ = (id) => document.getElementById(id);
let tab = null;
let timer = null;
let webTabs = 0;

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

/** Liens trouvés dans le texte collé (sans doublons). */
function parseUrls(text) {
  const seen = new Set();
  return (text.match(/https?:\/\/[^\s"'<>]+/g) || [])
    .map((u) => u.replace(/[.,;)\]!?]+$/, ''))
    .filter((u) => !seen.has(u) && seen.add(u));
}

function setButtons(busy) {
  const okPage = /^https?:/.test((tab && tab.url) || '');
  const n = parseUrls($('urls').value).length;
  $('send').disabled = busy || !okPage;
  $('tabs').disabled = busy || webTabs < 2;
  $('tabs').textContent = `Tous les onglets (${webTabs})`;
  $('sendList').disabled = busy || n === 0;
  $('sendList').textContent = n ? `Envoyer la liste (${n} lien${n > 1 ? 's' : ''})` : 'Envoyer la liste';
}

function render(j) {
  const busy = !!(j && !j.finished);
  // Un résultat terminé reste affiché 5 minutes
  const recent = j && j.finished && Date.now() - j.endedAt < 5 * 60 * 1000;
  show('busy', busy);
  if (busy) $('busyLabel').textContent = (j.total > 1 ? `Page ${j.index}/${j.total} · ` : '') + (j.label || '');
  const ok = recent && j.sent.length > 0;
  show('done', ok);
  if (ok) {
    const many = j.sent.length > 1;
    $('doneTitle').textContent = many ? `✓ ${j.sent.length} pages envoyées à Claude` : '✓ Envoyée à Claude';
    $('doneHint').textContent = many ? 'Dis-lui : « regarde mes dernières pages Koalapage »' : 'Dis-lui : « regarde ma dernière page Koalapage »';
  }
  const errs = recent && j.errors.length;
  show('err', !!errs);
  if (errs) {
    $('err').textContent = j.errors.length > 1 ? `${j.errors.length} échecs :` : 'Échec :';
    const ul = document.createElement('ul');
    j.errors.forEach((e) => { const li = document.createElement('li'); li.textContent = `${e.what} — ${e.why}`; ul.appendChild(li); });
    $('err').appendChild(ul);
  }
  setButtons(busy);
  return busy;
}

async function poll() {
  clearTimeout(timer);
  const j = await browser.runtime.sendMessage({ type: 'status' });
  if (render(j)) timer = setTimeout(poll, 400);
}

async function start(msg) {
  const r = await browser.runtime.sendMessage(msg);
  if (r && r.error) { $('err').textContent = r.error; show('err', true); return; }
  setTimeout(poll, 150);
}

async function init() {
  $('ver').textContent = 'Koalapage Chrome ' + VERSION;
  [tab] = await browser.tabs.query({ active: true, currentWindow: true });
  $('title').textContent = tab.title || 'Page sans titre';
  $('host').textContent = /^https?:/.test(tab.url || '') ? host(tab.url) : 'Page interne du navigateur : rien à envoyer ici';
  webTabs = (await browser.tabs.query({ windowId: tab.windowId })).filter((t) => /^https?:/.test(t.url || '')).length;
  setButtons(false);
  const s = await getSettings();
  if (!s.token) { await openSettings(true); return; }
  poll();
}

$('gear').onclick = () => openSettings($('settings').hidden);
$('send').onclick = () => start({ type: 'sendOne', tabId: tab.id, title: tab.title });
$('tabs').onclick = () => start({ type: 'sendTabs', windowId: tab.windowId, backTo: tab.id });
$('listBtn').onclick = () => { show('list', $('list').hidden); if (!$('list').hidden) $('urls').focus(); };
$('urls').oninput = () => setButtons(false);
$('sendList').onclick = () => start({ type: 'sendUrls', urls: parseUrls($('urls').value), windowId: tab.windowId, backTo: tab.id });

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
