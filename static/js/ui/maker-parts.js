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
