// ------------------------------------------------------------ The pinned tabs as symbols (2026-12-25, owner)
// "Lots of tabs in some pages" made the row under the top bar tiring to read. Each tab of that row gets a round symbol, and the
// person picks one of three looks in Site Settings → Appearance → Top tabs (prefs.topTabs, styles/shell/tab-symbols.css):
//   "open"   symbols that slide open to their name when pointed at (the default); "named" symbols with the name under; "names" words only.
// The name is always in the page, so screen readers and code that reads a tab's words still find it. Pages keep writing plain tabs
// (tabBar, <a class="re-tab">): this adds the symbols. The pictures are in tab-symbol-pictures.js.
const TOP_TABS = ["open", "named", "names"];
function applyTopTabs(look) { document.documentElement.dataset.toptabs = TOP_TABS.includes(look) ? look : TOP_TABS[0]; }
applyTopTabs(prefs.topTabs);
// A tab whose name isn't listed shows its first two letters; an add-on gives its own tabs a picture with nameTabSymbols().
// A tab's name (small letters) → its picture. In one row no two tabs share a picture.
const TAB_SYMBOLS = {
  overview: "/catalog",
  // Videos, and a video's own page
  "all videos": "/all-generations", compiling: "/compiling", "clips editor": "film", setup: "sliders", branding: "/branding", components: "puzzle", publish: "plane",
  // a project's page
  videos: "/all-generations", description: "about", "default settings": "sliders", prompts: "/user-instructions",
  // Connections
  generation: "sparkle", clipping: "/video-clipping", renderers: "clapper", scoring: "/scoring", "background removal": "/background-removal", captions: "/captions", providers: "plug", "semantic index": "/semantic-index",
  // Auto-pilot
  "agent chat": "chat", "agent workflows": "flow", "mcp server": "plug",
  // Workshop
  "templates desk": "/templates", "drawing desk": "sliders", "svg code": "script", "cover desk": "/thumbnails", "watermark desk": "/watermarks", "film desk": "clapper", "character desk": "person", "props desk": "sword", "movements desk": "runner", characters: "person", props: "sword", movements: "runner", worlds: "blockyworld", "walk around": "compass", "voice desk": "mic", "idea board": "ideas", "voice studio": "mic", "sfx desk": "speaker", "build from skeleton": "person", "draw from scratch": "nib", "make an svg movement": "runner", "paste svg code": "script", "sculta prop maker": "puzzle", "3d prop maker": "sword", "3d movement maker": "runner", "film editor": "clapper", "cover maker": "/thumbnails", "watermark maker": "/watermarks",
  "3d player": "cube", "import a 3d model": "bring", "make a movement": "runner", "make a prop": "sword", "3d words": "letters3d",
  "3d character maker": "person", "build a 3d character": "personadd", "blocky character maker": "blocky", "build a blocky character": "blockyadd",
  "record a new voice": "mic", "make a music bed": "/audio", "make a sound effect": "speaker", "sound from text": "textsound", equaliser: "equaliser", "audio bridge": "/audio",
  "make an svg": "nib", showcase: "shop", "create pack": "packadd",
};
// For an add-on's own tabs: names → a picture's name
const nameTabSymbols = (more) => Object.entries(more).forEach(([name, ic]) => { TAB_SYMBOLS[name.toLowerCase()] = ic; });
// A tab's words without its count
function tabWords(tab) {
  const copy = tab.cloneNode(true);
  copy.querySelectorAll(".muted, svg, img, [aria-hidden='true']").forEach((x) => x.remove());
  return copy.textContent.replace(/\s+/g, " ").trim();
}
const tabLetters = (words) => `<b class="tab-two">${esc(words.replace(/^(Make|Build|Create|Add) (an? )?/i, "").slice(0, 2) || "?")}</b>`;
// The rows it turns into symbols: the one pinned under the top bar, and the guides' own (whose tabs bring their pictures)
function symbolTabs() {
  document.querySelectorAll("#main > nav.sub-nav:first-child, #main .guide-tabs").forEach((nav) => {
    nav.classList.add("sym-tabs");
    nav.querySelectorAll(".re-tab, .guide-tab").forEach((tab) => {
      if (tab.querySelector(":scope > .tab-name")) return;
      const words = tabWords(tab), span = (cls) => Object.assign(document.createElement("span"), { className: cls });
      const ic = span("tab-ic"), name = span("tab-name"), word = span("tab-word"), own = tab.matches(".guide-tab") && tab.querySelector("img, svg");
      ic.setAttribute("aria-hidden", "true");
      if (own || tab.querySelector("img")) tab.classList.add("own-pic");   // the words-only look keeps a picture the page itself gave
      if (own) ic.append(own); else if (tab.dataset.tabpic) ic.innerHTML = linePicture(tab.dataset.tabpic, catalogColour([...nav.children].indexOf(tab) + 1)); else ic.innerHTML = tabPicture(TAB_SYMBOLS[words.toLowerCase()]) || tabLetters(words);
      [...tab.childNodes].forEach((n) => { if (n.nodeType === 1 && n.matches("svg, img")) n.remove(); else word.append(n); });
      if (word.firstChild?.nodeType === 3) word.firstChild.nodeValue = word.firstChild.nodeValue.trimStart();
      name.append(word); tab.append(ic, name); tab.classList.add("sym-tab");
    });
  });
}
// Moving right along the row, the tab you leave closes and everything after it moves left. If that tab's name was much longer, the
// one you moved to would slide out from under the pointer; so it opens at least as wide as the one that closes.
function keepUnderPointer(e) {
  const tab = e.target.closest?.(".sym-tab"), nav = tab?.parentElement;
  if (!tab || tab === nav.lastTab || !tab.closest("#main")) return;
  const was = nav.lastTab, before = was?.isConnected && !was.matches(".on") && (was.compareDocumentPosition(tab) & Node.DOCUMENT_POSITION_FOLLOWING);
  tab.querySelector(".tab-name")?.style.setProperty("--least", before ? Math.round(was.querySelector(".tab-name").getBoundingClientRect().width) + "px" : "0px");
  nav.lastTab = tab;
}
// (a page redraws its row in many ways: this runs right after any of them, before the screen is painted, so plain names never flash)
(() => {
  const main = document.getElementById("main");
  if (!main) return;
  new MutationObserver(symbolTabs).observe(main, { childList: true, subtree: true });
  main.addEventListener("pointerover", keepUnderPointer);
  main.addEventListener("pointerout", (e) => { const nav = e.target.closest?.(".sym-tabs"); if (nav && !nav.contains(e.relatedTarget)) nav.lastTab = null; });
  symbolTabs();
})();
