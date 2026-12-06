// Chrome expose « chrome » (avec promesses en Manifest V3) ; le code partagé utilise « browser ».
if (typeof globalThis.browser === 'undefined') globalThis.browser = chrome;
