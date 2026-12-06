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
;
