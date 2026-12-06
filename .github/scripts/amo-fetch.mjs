// Attend que Mozilla ait signé la version, puis télécharge le .xpi signé (API AMO v5).
import crypto from 'node:crypto';
import fs from 'node:fs';

const [, , guid, version, out] = process.argv;
const iss = process.env.WEB_EXT_API_KEY, secret = process.env.WEB_EXT_API_SECRET;
const b64 = (o) => Buffer.from(typeof o === 'string' ? o : JSON.stringify(o)).toString('base64url');
function jwt() {
  const now = Math.floor(Date.now() / 1000);
  const h = b64({ alg: 'HS256', typ: 'JWT' });
  const p = b64({ iss, jti: crypto.randomUUID(), iat: now, exp: now + 60 });
  const s = crypto.createHmac('sha256', secret).update(`${h}.${p}`).digest('base64url');
  return `${h}.${p}.${s}`;
}
const get = (url) => fetch(url, { headers: { Authorization: `JWT ${jwt()}` } });
const api = `https://addons.mozilla.org/api/v5/addons/addon/${encodeURIComponent(guid)}/versions/v${version}/`;

const end = Date.now() + 50 * 60 * 1000;
while (Date.now() < end) {
  const r = await get(api);
  const t = await r.text();
  if (r.ok) {
    const v = JSON.parse(t);
    const f = v.file || {};
    console.log(`statut : ${f.status}`);
    if (f.status === 'public' && f.url) {
      const d = await get(f.url);
      if (!d.ok) throw new Error(`téléchargement ${d.status}`);
      fs.writeFileSync(out, Buffer.from(await d.arrayBuffer()));
      console.log(`signé : ${out}`);
      process.exit(0);
    }
    if (f.status === 'disabled') { console.log('Refusée par Mozilla'); process.exit(1); }
  } else {
    console.log(`API ${r.status} ${t.slice(0, 200)}`);
  }
  await new Promise((ok) => setTimeout(ok, 30000));
}
console.log('Toujours pas signée après 50 min');
process.exit(1);
