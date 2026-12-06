package com.koala.page

import org.json.JSONArray
import org.json.JSONObject

/** Ce qu'on retire d'une page affichée dans le WebView. */
data class Page(
    val title: String,
    val url: String,
    val meta: List<Pair<String, String>>,
    val ld: List<String>,
    val text: String,
    val links: List<Pair<String, String>>,
)

object Capture {
    /**
     * Lit la page telle qu'elle est affichée (après JavaScript, connexion, captcha…) :
     * texte visible en Markdown simple, balises meta, données structurées JSON-LD (prix, avis…) et liens.
     */
    val JS = """
(function(){
  var MAX = 400000;
  function clean(s){ return (s||'').replace(/[\s ]+/g,' ').trim(); }
  var SKIP = {SCRIPT:1,STYLE:1,NOSCRIPT:1,SVG:1,IFRAME:1,TEMPLATE:1,CANVAS:1,HEAD:1,VIDEO:1,AUDIO:1,OBJECT:1,PICTURE:0};
  var BLOCK = /^(P|DIV|SECTION|ARTICLE|UL|OL|TABLE|TBODY|THEAD|DL|DT|DD|FORM|HEADER|FOOTER|MAIN|ASIDE|NAV|BLOCKQUOTE|PRE|FIGURE|FIGCAPTION|LABEL|SPAN_)$/;
  var out = [], size = 0;
  function push(s){ if(size < MAX){ out.push(s); size += s.length; } }
  function shown(el){
    if (el.checkVisibility) return el.checkVisibility({checkOpacity:true, checkVisibilityCSS:true});
    var cs = getComputedStyle(el); return cs.display != 'none' && cs.visibility != 'hidden';
  }
  function walk(n){
    if (size >= MAX) return;
    if (n.nodeType == 3){ var t = clean(n.textContent); if (t) push(t + ' '); return; }
    if (n.nodeType != 1) return;
    var tag = n.tagName;
    if (SKIP[tag]) return;
    if (!shown(n)) return;
    if (/^H[1-6]$/.test(tag)){ var h = clean(n.innerText); if (h) push('\n\n' + '######'.slice(0, +tag.charAt(1)) + ' ' + h + '\n\n'); return; }
    if (tag == 'IMG'){ var a = clean(n.alt); if (a.length > 2) push('[image : ' + a + '] '); return; }
    if (tag == 'BR'){ push('\n'); return; }
    if (tag == 'LI') push('\n- ');
    else if (tag == 'TR') push('\n| ');
    else if (BLOCK.test(tag)) push('\n');
    if (n.shadowRoot) for (var s = n.shadowRoot.firstChild; s; s = s.nextSibling) walk(s);
    for (var c = n.firstChild; c; c = c.nextSibling) walk(c);
    if (tag == 'TD' || tag == 'TH') push(' | ');
    else if (BLOCK.test(tag) || tag == 'LI' || tag == 'TR') push('\n');
  }
  walk(document.body || document.documentElement);
  var lines = out.join('').split('\n'), text = [], prev = null, blank = 0;
  for (var i = 0; i < lines.length; i++){
    var l = lines[i].replace(/[ \t]+/g,' ').trim();
    if (l == '- ' || l == '-' || l == '|' || l == '| |') l = '';
    if (!l){ blank++; if (blank == 1) text.push(''); continue; }
    if (l == prev) continue;
    blank = 0; prev = l; text.push(l);
  }
  var meta = [];
  document.querySelectorAll('meta[name],meta[property]').forEach(function(m){
    var k = m.getAttribute('name') || m.getAttribute('property'), v = clean(m.getAttribute('content'));
    if (v && /^(description|keywords|author|og:|product:|twitter:title|twitter:description|price)/i.test(k)) meta.push([k, v.slice(0, 1000)]);
  });
  var canon = document.querySelector('link[rel=canonical]');
  if (canon && canon.href) meta.push(['canonical', canon.href]);
  var ld = [];
  document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s){ var t = (s.textContent||'').trim(); if (t) ld.push(t.slice(0, 60000)); });
  var links = [], seen = {};
  document.querySelectorAll('a[href]').forEach(function(a){
    if (links.length >= 200) return;
    var h = a.href; if (!/^https?:/.test(h) || seen[h]) return;
    var t = clean(a.innerText || a.getAttribute('aria-label') || a.title); if (t.length < 3) return;
    seen[h] = 1; links.push([t.slice(0, 120), h]);
  });
  return JSON.stringify({title: document.title, url: location.href, meta: meta, ld: ld.slice(0, 8), text: text.join('\n').trim(), links: links});
})()
""".trimIndent()

    /** Le WebView renvoie le résultat JavaScript encodé en JSON (donc une chaîne entre guillemets). */
    fun parse(jsResult: String): Page {
        val raw = if (jsResult.startsWith("\"")) JSONArray("[$jsResult]").getString(0) else jsResult
        val o = JSONObject(raw)
        fun pairs(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }
        val ld = o.optJSONArray("ld")
        return Page(
            title = o.optString("title").trim(),
            url = o.optString("url"),
            meta = pairs(o.optJSONArray("meta")),
            ld = (0 until (ld?.length() ?: 0)).map { ld!!.getString(it) },
            text = o.optString("text"),
            links = pairs(o.optJSONArray("links")),
        )
    }

    /** JSON-LD lisible : indenté si valide, tel quel sinon. */
    private fun pretty(s: String): String = runCatching {
        if (s.trimStart().startsWith("[")) JSONArray(s).toString(1) else JSONObject(s).toString(1)
    }.getOrDefault(s)

    fun markdown(p: Page, time: Long, shotName: String?): String = buildString {
        append("# ").append(p.title.ifBlank { Links.host(p.url) }).append("\n\n")
        append("- Adresse : ").append(p.url).append('\n')
        append("- Capturée le : ").append(fmtStamp(time)).append(" (Koalapage ").append(BuildConfig.VERSION_NAME).append(")\n")
        if (shotName != null) append("- Capture d'écran : ").append(shotName).append('\n')
        if (p.meta.isNotEmpty()) {
            append("\n## Infos de la page\n\n")
            p.meta.forEach { (k, v) -> append("- ").append(k).append(" : ").append(v).append('\n') }
        }
        if (p.ld.isNotEmpty()) {
            append("\n## Données structurées (JSON-LD)\n")
            p.ld.forEach { append("\n```json\n").append(pretty(it)).append("\n```\n") }
        }
        append("\n## Contenu\n\n").append(p.text.ifBlank { "(aucun texte visible)" }).append('\n')
        if (p.links.isNotEmpty()) {
            append("\n## Liens\n\n")
            p.links.forEach { (t, h) -> append("- [").append(t.replace("]", ")")).append("](").append(h).append(")\n") }
        }
    }
}
