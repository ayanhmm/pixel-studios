// Small pieces every maker and window uses, the studio's and its add-ons' (2026-12-26: they were written again in five places).
// Their looks: styles/popups/maker-parts.css.
/** A drawn canvas as a PNG file's contents (a Blob; null when it couldn't be made). */
const canvasPng = (cv) => new Promise((done) => cv.toBlob(done, "image/png"));
/** Gives the person a file: what is a Blob, or text with its type. */
function saveFile(what, name, type = "text/plain") {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(what instanceof Blob ? what : new Blob([what], { type })); a.download = name;
  document.body.append(a); a.click(); a.parentNode.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
/** A new picture for the library's Images: its name, its contents and its tags. → the saved picture. */
const saveImage = (name, blob, tags = []) => upload(`images/upload?${new URLSearchParams({ name: name.slice(0, 80), tags: tags.join(",") })}`, blob, `${name.slice(0, 80)}.png`);
/** A slider with its number beside it. cls: its class (how a maker finds it); unit: said after the number. The number follows the slider by itself; to set both, use setRange. */
const rangeBox = (cls, min, max, value, { step = 1, unit = "%", label = "" } = {}) =>
  `<span class="rng"><input type="range" class="${cls}" min="${min}" max="${max}" step="${step}" value="${value}" data-unit="${unit}"${label ? ` aria-label="${esc(label)}"` : ""}><output>${value}${unit}</output></span>`;
const setRange = (el, value) => { el.value = value; el.nextElementSibling.value = Math.round(value * 100) / 100 + el.dataset.unit; };
document.addEventListener("input", (e) => { if (e.target.matches?.(".rng > input")) setRange(e.target, Number(e.target.value)); });
/** A name that follows what is being made until the person types their own. → suggest(name, always): always replaces a typed one too. */
function suggestName(el) {
  el.addEventListener("input", () => { el.dataset.auto = "0"; });
  return (name, always = false) => { if (always || !el.value || el.dataset.auto === "1") { el.value = name; el.dataset.auto = "1"; } };
}
/** Calls gone() once root has left the page (a closed window's preview lets go of its graphics). */
function whenGone(root, gone) {
  const watch = new MutationObserver(() => { if (!root.isConnected) { gone(); watch.disconnect(); } });
  watch.observe(document.body, { childList: true, subtree: true });
}
/** Runs draw(host) with a box of that size nobody sees, and takes the box away after. → what draw answers. */
async function offScreen(width, height, draw) {
  const host = document.createElement("div");
  host.style.cssText = `position:fixed;left:-10000px;top:0;width:${width}px;height:${height}px`;
  document.body.append(host);
  try { return await draw(host); } finally { host.remove(); }
}
/** A slow preview, one at a time: asked for again while it is made, it is made once more after (if live() still says so), with what is set by then. */
function oneAtATime(make, live = () => true) {
  let busy = false, again = false;
  return async function run() {
    if (busy) { again = true; return; }
    busy = true; again = false;
    try { await make(); } finally { busy = false; if (again && live()) run(); }
  };
}
/** A maker's preview with its settings beside it (below it on a narrow window). */
const besidePreview = (preview, settings) => `<div class="row mk-beside"><div>${preview}</div>
      <div class="mk-settings">${settings}</div></div>`;
/** The words of one tab of a side menu (.mk-side): its symbol, its name, and how many it holds when that says something. */
// (2026-12-27, owner: "The tabs and the headers should only show the heading, not the number of selected and all") a tab never shows a count
const sideTab = (icon, name) => `<span>${lineIcon(icon, 22)}</span> ${name}`;
