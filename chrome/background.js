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

function b64FromDataUrl(u) { return u.slice(u.indexOf(',') + 1); }

async function send(tabId, progress) {
  const s = await getSettings();
  if (!s.token) throw new Error('Ajoute d\'abord ton jeton GitHub dans les réglages');
  const tab = await chrome.tabs.get(tabId);
  progress('Chargement de toute la page…');
  await chrome.scripting.executeScript({ target: { tabId }, func: scrollAll });
  progress('Lecture de la page…');
  const [res] = await chrome.scripting.executeScript({ target: { tabId }, files: ['extract.js'] });
  if (!res || typeof res.result !== 'string') throw new Error('Lecture de la page impossible');
  const page = JSON.parse(res.result);
  const url = page.url || tab.url;
  const d = new Date();
  const base = basePath(url, page.title, d);
  let shot = null;
  if (s.shots) {
    try { shot = b64FromDataUrl(await chrome.tabs.captureVisibleTab(tab.windowId, { format: 'jpeg', quality: 80 })); } catch (e) { shot = null; }
  }
  const shotName = shot ? base.split('/').pop() + '.jpg' : null;
  const md = markdown(page, d, shotName);
  progress('Envoi à Claude…');
  const msg = `Koalapage Chrome : ${page.title || host(url)}`.slice(0, 120);
  if (shot) await ghPut(s.token, s.repo, base + '.jpg', shot, msg);
  await ghPut(s.token, s.repo, base + '.md', utf8Base64(md), msg);
  return { path: base + '.md', title: page.title || host(url), shot: !!shot };
}

// L'envoi tourne ici (et non dans la fenêtre du bouton) pour aller au bout même si elle se ferme.
const running = {};
chrome.runtime.onMessage.addListener((m, sender, reply) => {
  if (m.type === 'send') {
    if (!running[m.tabId]) {
      const st = { label: 'Préparation…', done: null, error: null };
      running[m.tabId] = st;
      send(m.tabId, (l) => { st.label = l; })
        .then((r) => { st.done = r; })
        .catch((e) => { st.error = e.message || String(e); })
        .finally(() => { st.label = null; });
    }
    reply(true);
  } else if (m.type === 'status') {
    reply(running[m.tabId] || null);
  } else if (m.type === 'reset') {
    delete running[m.tabId];
    reply(true);
  }
  return false;
});
