'use strict';
importScripts('shim.js', 'common.js');

// Fait défiler la page pour charger les contenus qui arrivent au fil du défilement, puis revient en haut.
function scrollAll() {
  return new Promise(function (done) {
    var i = 0;
    (function step() {
      var y = window.scrollY;
      window.scrollBy(0, window.innerHeight);
      i++;
      if (window.scrollY > y && i < 14) setTimeout(step, 350);
      else { window.scrollTo(0, 0); setTimeout(function () { done(true); }, 600); }
    })();
  });
}

const sleep = (ms) => new Promise((ok) => setTimeout(ok, ms));
const isWeb = (u) => /^https?:\/\//.test(u || '');

/** Attend la fin du chargement d'un onglet (30 s max). */
async function waitLoaded(tabId) {
  const end = Date.now() + 30000;
  while (Date.now() < end) {
    const t = await chrome.tabs.get(tabId);
    if (t.status === 'complete' && isWeb(t.url)) return t;
    await sleep(300);
  }
  return chrome.tabs.get(tabId);
}

/** Met l'onglet au premier plan (nécessaire pour la capture d'écran et le défilement). */
async function bringToFront(tabId) {
  const t = await chrome.tabs.update(tabId, { active: true });
  await chrome.windows.update(t.windowId, { focused: true }).catch(() => {});
  await waitLoaded(tabId);
  await sleep(500);
}

async function send(tabId, progress, used) {
  const s = await getSettings();
  if (!s.token) throw new Error('Ajoute d\'abord ton jeton GitHub dans les réglages');
  const tab = await chrome.tabs.get(tabId);
  if (!isWeb(tab.url)) throw new Error('page interne du navigateur');
  progress('Chargement de toute la page…');
  await chrome.scripting.executeScript({ target: { tabId }, func: scrollAll });
  progress('Lecture de la page…');
  const [res] = await chrome.scripting.executeScript({ target: { tabId }, files: ['extract.js'] });
  if (!res || typeof res.result !== 'string') throw new Error('lecture de la page impossible');
  const page = JSON.parse(res.result);
  const url = page.url || tab.url;
  const d = new Date();
  let base = basePath(url, page.title, d);
  for (let n = 2; used.has(base); n++) base = basePath(url, page.title, d) + '-' + n;
  used.add(base);
  let shot = null;
  if (s.shots) {
    try {
      const u = await chrome.tabs.captureVisibleTab(tab.windowId, { format: 'jpeg', quality: 80 });
      shot = u.slice(u.indexOf(',') + 1);
    } catch (e) { shot = null; }
  }
  const shotName = shot ? base.split('/').pop() + '.jpg' : null;
  const md = markdown(page, d, shotName);
  progress('Envoi à Claude…');
  const msg = `Koalapage Chrome : ${page.title || host(url)}`.slice(0, 120);
  if (shot) await ghPut(s.token, s.repo, base + '.jpg', shot, msg);
  await ghPut(s.token, s.repo, base + '.md', utf8Base64(md), msg);
  return { path: base + '.md', title: page.title || host(url) };
}

function badge(text, color) {
  chrome.action.setBadgeText({ text }).catch(() => {});
  if (color) chrome.action.setBadgeBackgroundColor({ color }).catch(() => {});
}

// Un seul envoi à la fois : une page, tous les onglets, ou une liste de liens.
let job = null;

async function run(items, backTo) {
  const j = { total: items.length, index: 0, label: 'Préparation…', sent: [], errors: [], finished: false };
  job = j;
  const used = new Set();
  for (let i = 0; i < items.length; i++) {
    const it = items[i];
    j.index = i + 1;
    const step = (l) => { j.label = l; };
    if (j.total > 1) badge(`${i + 1}/${j.total}`, '#011E46');
    let opened = null;
    try {
      let tabId = it.tabId;
      if (it.url) {
        step('Ouverture du lien…');
        opened = await chrome.tabs.create({ url: it.url, active: true, windowId: it.windowId });
        tabId = opened.id;
        await waitLoaded(tabId);
        await sleep(1500);
      }
      if (j.total > 1 || it.url) await bringToFront(tabId);
      j.sent.push(await send(tabId, step, used));
    } catch (e) {
      j.errors.push({ what: it.url || it.title || 'onglet', why: e.message || String(e) });
    } finally {
      if (opened) await chrome.tabs.remove(opened.id).catch(() => {});
    }
  }
  if (backTo != null) await chrome.tabs.update(backTo, { active: true }).catch(() => {});
  j.label = null;
  j.finished = true;
  j.endedAt = Date.now();
  if (j.errors.length) badge('!', '#E63946');
  else { badge('✓', '#1FA67A'); setTimeout(() => { if (job === j) badge(''); }, 8000); }
}

chrome.runtime.onMessage.addListener((m, sender, reply) => {
  const busy = job && !job.finished;
  if (m.type === 'status') { reply(job); return false; }
  if (busy) { reply({ error: 'Un envoi est déjà en cours' }); return false; }
  if (m.type === 'sendOne') {
    run([{ tabId: m.tabId, title: m.title }], null);
  } else if (m.type === 'sendTabs') {
    chrome.tabs.query({ windowId: m.windowId }).then((tabs) => {
      const items = tabs.filter((t) => isWeb(t.url)).map((t) => ({ tabId: t.id, title: t.title }));
      run(items, m.backTo);
    });
  } else if (m.type === 'sendUrls') {
    run(m.urls.map((url) => ({ url, windowId: m.windowId })), m.backTo);
  }
  reply({ ok: true });
  return false;
});
