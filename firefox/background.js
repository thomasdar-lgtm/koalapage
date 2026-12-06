'use strict';

// Fait défiler la page pour charger les contenus qui arrivent au fil du défilement, puis revient en haut.
const SCROLL = `new Promise(function (done) {
  var i = 0;
  (function step() {
    var y = window.scrollY;
    window.scrollBy(0, window.innerHeight);
    i++;
    if (window.scrollY > y && i < 14) setTimeout(step, 350);
    else { window.scrollTo(0, 0); setTimeout(function () { done(true); }, 600); }
  })();
})`;

async function send(tabId, progress) {
  const s = await getSettings();
  if (!s.token) throw new Error('Ajoute d\'abord ton jeton GitHub dans les réglages');
  const tab = await browser.tabs.get(tabId);
  progress('Chargement de toute la page…');
  await browser.tabs.executeScript(tabId, { code: SCROLL });
  progress('Lecture de la page…');
  const [raw] = await browser.tabs.executeScript(tabId, { file: '/extract.js' });
  const page = JSON.parse(raw);
  const url = page.url || tab.url;
  const d = new Date();
  const base = basePath(url, page.title, d);
  let shot = null;
  if (s.shots) {
    try {
      const dataUrl = await browser.tabs.captureVisibleTab(tab.windowId, { format: 'jpeg', quality: 80 });
      shot = dataUrl.slice(dataUrl.indexOf(',') + 1);
    } catch (e) { shot = null; }
  }
  const shotName = shot ? base.split('/').pop() + '.jpg' : null;
  const md = markdown(page, d, shotName);
  progress('Envoi à Claude…');
  const msg = `Koalapage Firefox : ${page.title || host(url)}`.slice(0, 120);
  if (shot) await ghPut(s.token, s.repo, base + '.jpg', shot, msg);
  await ghPut(s.token, s.repo, base + '.md', utf8Base64(md), msg);
  return { path: base + '.md', title: page.title || host(url), shot: !!shot };
}

// L'envoi tourne ici (et non dans la fenêtre du bouton) pour aller au bout même si elle se ferme.
const running = {};
browser.runtime.onMessage.addListener((m) => {
  if (m.type === 'send') {
    if (!running[m.tabId]) {
      const st = { label: 'Préparation…', done: null, error: null };
      running[m.tabId] = st;
      send(m.tabId, (l) => { st.label = l; })
        .then((r) => { st.done = r; })
        .catch((e) => { st.error = e.message || String(e); })
        .finally(() => { setTimeout(() => { delete running[m.tabId]; }, 60000); st.label = null; });
    }
    return Promise.resolve(true);
  }
  if (m.type === 'status') return Promise.resolve(running[m.tabId] || null);
  if (m.type === 'reset') { delete running[m.tabId]; return Promise.resolve(true); }
  return undefined;
});
