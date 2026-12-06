'use strict';
// Fonctions partagées : mêmes noms de fichiers et même Markdown que l'appli Android.

const DEFAULT_REPO = 'thomasdar-lgtm/koalapage-data';
const VERSION = browser.runtime.getManifest().version;

async function getSettings() {
  const s = await browser.storage.local.get({ token: '', repo: DEFAULT_REPO, shots: true });
  s.repo = (s.repo || DEFAULT_REPO).trim().replace(/^https:\/\/github\.com\//, '').replace(/^\/+|\/+$/g, '');
  return s;
}

function host(url) {
  try { return new URL(url).hostname.replace(/^www\./, ''); } catch (e) { return url; }
}

function slug(s, max) {
  const n = (s || '').normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase()
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, max || 50).replace(/^-+|-+$/g, '');
  return n || 'page';
}

const pad = (n) => String(n).padStart(2, '0');

function basePath(url, title, d) {
  const stamp = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}_${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}`;
  return `pages/${stamp}_${slug(host(url), 30)}_${slug(title, 50)}`;
}

function fmtStamp(d) {
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} à ${pad(d.getHours())}h${pad(d.getMinutes())}`;
}

function pretty(s) {
  try { return JSON.stringify(JSON.parse(s), null, 1); } catch (e) { return s; }
}

function markdown(p, d, shotName) {
  const out = [];
  out.push(`# ${p.title || host(p.url)}\n`);
  out.push(`- Adresse : ${p.url}`);
  out.push(`- Capturée le : ${fmtStamp(d)} (Koalapage Firefox ${VERSION})`);
  if (shotName) out.push(`- Capture d'écran : ${shotName}`);
  if (p.meta && p.meta.length) {
    out.push('\n## Infos de la page\n');
    p.meta.forEach(([k, v]) => out.push(`- ${k} : ${v}`));
  }
  if (p.ld && p.ld.length) {
    out.push('\n## Données structurées (JSON-LD)');
    p.ld.forEach((j) => out.push('\n```json\n' + pretty(j) + '\n```'));
  }
  out.push('\n## Contenu\n');
  out.push(p.text || '(aucun texte visible)');
  if (p.links && p.links.length) {
    out.push('\n## Liens\n');
    p.links.forEach(([t, h]) => out.push(`- [${t.replace(/]/g, ')')}](${h})`));
  }
  return out.join('\n') + '\n';
}

function utf8Base64(str) {
  const bytes = new TextEncoder().encode(str);
  let bin = '';
  for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(bin);
}

function explain(code, body, repo) {
  if (code === 401) return 'Jeton refusé (expiré ou mal copié)';
  if (code === 403) return `Jeton sans droit d'écriture sur ${repo}`;
  if (code === 404) return `Dépôt ${repo} introuvable pour ce jeton`;
  let m = '';
  try { m = JSON.parse(body).message || ''; } catch (e) { /* rien */ }
  return `GitHub : erreur ${code} ${m}`.trim();
}

function ghHeaders(token) {
  return {
    Authorization: `Bearer ${token}`,
    Accept: 'application/vnd.github+json',
    'X-GitHub-Api-Version': '2022-11-28',
  };
}

async function ghTest(token, repo) {
  const r = await fetch(`https://api.github.com/repos/${repo}`, { headers: ghHeaders(token) });
  const b = await r.text();
  if (r.status !== 200) return explain(r.status, b, repo);
  const perms = JSON.parse(b).permissions;
  if (perms && !perms.push) return 'Jeton en lecture seule : il faut « Contents : Read and write »';
  return null;
}

async function ghPut(token, repo, path, base64, message) {
  const r = await fetch(`https://api.github.com/repos/${repo}/contents/${path}`, {
    method: 'PUT',
    headers: Object.assign({ 'Content-Type': 'application/json' }, ghHeaders(token)),
    body: JSON.stringify({ message, content: base64 }),
  });
  if (r.status !== 200 && r.status !== 201) throw new Error(explain(r.status, await r.text(), repo));
}
