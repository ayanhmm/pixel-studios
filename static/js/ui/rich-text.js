// ------------------------------------------------------------ Rich text (fonts) for Idea Board notes
// Notes are kept as a small, filtered piece of HTML (html) plus a plain copy (text) for search, scripts and agents.
const FONTS = {
  "": ["Default", ""],
  sans: ["Sans-serif", '-apple-system, "Helvetica Neue", Arial, sans-serif'],
  serif: ["Serif", 'Georgia, "Times New Roman", serif'],
  typewriter: ["Typewriter", '"American Typewriter", "Courier New", monospace'],
  mono: ["Monospace", 'Menlo, Monaco, "Courier New", monospace'],
  handwriting: ["Handwriting", '"Bradley Hand", "Segoe Print", "Comic Sans MS", cursive'],
  marker: ["Marker", '"Marker Felt", "Chalkboard SE", fantasy'],
  display: ["Display", 'Futura, "Avenir Next Condensed", "Trebuchet MS", sans-serif'],
  rounded: ["Rounded", 'ui-rounded, "SF Pro Rounded", "Arial Rounded MT Bold", sans-serif'],
  elegant: ["Elegant", 'Didot, "Bodoni 72", "Palatino", serif'],
};
const SIZES = [["", "Size"], ["2", "Small"], ["3", "Normal"], ["5", "Large"], ["6", "Huge"], ["7", "Giant"]];   // an array: keeps this order
const ALLOWED_TAGS = new Set(["B", "STRONG", "I", "EM", "U", "S", "STRIKE", "SPAN", "BR", "DIV", "P", "UL", "OL", "LI", "A", "H1", "H2", "H3", "BLOCKQUOTE"]);
const ALLOWED_STYLE = ["font-family", "font-size", "color", "background-color", "font-weight", "font-style", "text-decoration", "text-decoration-line", "text-align"];

/** Keep only harmless tags and styles; anything else (scripts, event handlers, other links) is dropped. */
function cleanHtml(html) {
  const tpl = document.createElement("template");
  tpl.innerHTML = html || "";
  const walk = (node) => {
    [...node.childNodes].forEach((n) => {
      if (n.nodeType === Node.TEXT_NODE) return;
      if (n.nodeType !== Node.ELEMENT_NODE) { n.remove(); return; }
      let el = n;
      if (el.tagName === "FONT") {   // old-style <font face color size> → <span style>
        const span = document.createElement("span");
        if (el.getAttribute("face")) span.style.fontFamily = el.getAttribute("face");
        if (el.getAttribute("color")) span.style.color = el.getAttribute("color");
        const sz = { 1: "x-small", 2: "small", 3: "medium", 4: "large", 5: "x-large", 6: "xx-large", 7: "xxx-large" }[el.getAttribute("size")];
        if (sz) span.style.fontSize = sz;
        span.append(...el.childNodes);
        el.replaceWith(span);
        el = span;
      }
      if (!ALLOWED_TAGS.has(el.tagName)) {
        if (["SCRIPT", "STYLE", "IFRAME", "OBJECT", "EMBED", "IMG", "VIDEO", "AUDIO", "SVG", "MATH", "TEMPLATE"].includes(el.tagName)) { el.remove(); return; }
        const kids = [...el.childNodes];
        el.replaceWith(...kids);
        kids.forEach((k) => k.parentNode && walk(k.parentNode));
        return;
      }
      const style = ALLOWED_STYLE.map((p) => [p, el.style.getPropertyValue(p)]).filter(([, v]) => v && !/url\(|expression/i.test(v));
      const href = el.tagName === "A" ? el.getAttribute("href") : null;
      [...el.attributes].forEach((a) => el.removeAttribute(a.name));
      style.forEach(([p, v]) => el.style.setProperty(p, v));
      if (href && /^https?:\/\//i.test(href)) { el.setAttribute("href", href); el.setAttribute("target", "_blank"); el.setAttribute("rel", "noopener"); }
      walk(el);
    });
  };
  walk(tpl.content);
  return tpl.innerHTML;
}

function richEditor(id, html, placeholder) {
  return `<div class="rich" data-rich="${id}">
    <div class="rich-bar">
      <select data-cmd="font" title="Font (with nothing selected: the whole note)">${Object.entries(FONTS).map(([k, [l, stack]]) => `<option value="${k}" style="font-family:${esc(stack)}">${l}</option>`).join("")}</select>
      <select data-cmd="size" title="Size (with nothing selected: the whole note)">${SIZES.map(([k, l]) => `<option value="${k}">${l}</option>`).join("")}</select>
      <button type="button" data-cmd="bold" title="Bold (⌘B)"><b>B</b></button>
      <button type="button" data-cmd="italic" title="Italic (⌘I)"><i>I</i></button>
      <button type="button" data-cmd="underline" title="Underline (⌘U)"><u>U</u></button>
      <button type="button" data-cmd="strikeThrough" title="Strike through"><s>S</s></button>
      <label class="rich-color" title="Text colour">A<input type="color" data-cmd="foreColor" value="#ff6b6b"></label>
      <label class="rich-color hl" title="Highlight">ab<input type="color" data-cmd="hiliteColor" value="${getComputedStyle(document.documentElement).getPropertyValue("--mark").trim() || "#ffe58a"}"></label>
      <button type="button" data-cmd="insertUnorderedList" title="Bulleted list">•</button>
      <button type="button" data-cmd="insertOrderedList" title="Numbered list">1.</button>
      <button type="button" data-cmd="link" title="Link the selected words">🔗</button>
      <button type="button" data-cmd="removeFormat" title="Clear formatting from the selection">Tx</button>
    </div>
    <div class="rich-text idea-text" contenteditable="true" id="${id}" data-placeholder="${esc(placeholder)}">${cleanHtml(html)}</div>
  </div>`;
}

/** Wire a rich editor's toolbar. onChange(html, text) runs after every change. */
function wireRich(id, onChange) {
  const ed = document.getElementById(id), box = ed.closest(".rich");
  const changed = () => onChange?.(cleanHtml(ed.innerHTML), ed.innerText.trim());
  const run = (cmd, value) => {
    ed.focus();
    document.execCommand("styleWithCSS", false, true);
    const sel = getSelection();
    const whole = ["fontName", "fontSize"].includes(cmd) && (!sel.rangeCount || sel.isCollapsed || !ed.contains(sel.anchorNode));
    if (whole) { const r = document.createRange(); r.selectNodeContents(ed); sel.removeAllRanges(); sel.addRange(r); }
    document.execCommand(cmd, false, value);
    if (whole) sel.collapseToEnd();
    changed();
  };
  $$("[data-cmd]", box).forEach((c) => {
    c.addEventListener("mousedown", (e) => { if (c.tagName === "BUTTON") e.preventDefault(); });   // keep the selection
    const cmd = c.dataset.cmd;
    if (cmd === "font") c.onchange = () => { run("fontName", FONTS[c.value]?.[1] || "inherit"); c.value = ""; };
    else if (cmd === "size") c.onchange = () => { if (c.value) run("fontSize", c.value); c.value = ""; };
    else if (cmd === "foreColor" || cmd === "hiliteColor") c.oninput = () => run(cmd, c.value);
    else if (cmd === "link") c.onclick = () => {
      if (getSelection().isCollapsed) return toast("Select the words to link first.");
      const url = prompt("Link to (https://…)");
      if (url && /^https?:\/\//i.test(url.trim())) run("createLink", url.trim());
      else if (url) toast("Links must start with https://");
    };
    else c.onclick = () => run(cmd);
  });
  ed.addEventListener("input", changed);
  ed.addEventListener("paste", (e) => {
    if (e.clipboardData?.files?.length) return;   // pictures: handled by the Idea Board
    e.preventDefault();                           // paste words without the source's formatting
    document.execCommand("insertText", false, e.clipboardData.getData("text/plain"));
  });
  return ed;
}

let ideaHits = null;   // {q, ids}: server search over the full notes
const plainToHtml = (t) => linkify(t || "").replace(/\n/g, "<br>");

