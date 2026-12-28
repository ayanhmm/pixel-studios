// ---- Smart overlays → Look (2026-12-28, owner: "allow changing colors of all elements via the look option - and aswell as
// change dimentions wherever possible too"): the panel and the main colour, then a colour box for every part of the
// overlay and a slider for every size (core/look.js says which there are). A part nobody changed follows the panel and the main
// colour, and isn't saved. The scene's Smart overlays and the Catalog's ✎ Change and try both draw these.

const xbHexIn = (lk, css) => xbHex(css, xbAlpha(lk.th.panel) ? lk.th.panel : "#0e1016");
const xbBackBtn = (what, on) => `<button type="button" class="mini-btn xb-back" data-tip="Back to its usual ${what}" aria-label="Back to its usual ${what}" ${on ? "" : "hidden"}>↺</button>`;
function xbLookHtml(b, d, look = {}, open = []) {
  const lk = b ? xbLook(b, d, look) : null, n = (o) => Object.keys(o || {}).length, said = (o) => (n(o) ? `${n(o)} changed` : "as usual");
  const fold = (id, name, o, body) => `<details class="xb-more" data-more="${id}" ${open.includes(id) ? "open" : ""}><summary>${name} <span class="muted">${said(o)}</span></summary><div class="xb-parts">${body}</div></details>`;
  return `<div class="ss-grid"><label>Panel</label><select class="xb-theme" aria-label="Panel">${optionList([["dark", "Dark panel"], ["light", "Light panel"], ["none", "No panel"]], look.theme || "dark")}</select>
      <label>Main colour ${help("Every part you haven't given a colour of its own follows it: bars, lines, pins, the right answer.")}</label><span><input type="color" class="xb-accent" value="${xbE(xbColour(look.accent, "#ffc83d"))}" aria-label="Main colour"></span></div>
    ${!lk ? "" : fold("colours", "Colour of each part", look.colours, lk.colours.map(([k, name, css]) => { const on = lk.changed(k);
      return `<div class="xb-one" data-k="${xbE(k)}"><input type="color" data-col="${xbE(k)}" ${on ? 'data-set="1"' : ""} value="${xbHexIn(lk, on ? lk.col(k) : css)}" aria-label="${xbE(name)}"><span class="xb-name" title="${xbE(name)}">${xbE(name)}</span>${xbBackBtn("colour", on)}</div>`; }).join(""))
    + fold("sizes", "Size of each part", look.sizes, lk.sizes.map(([k, name, lo, hi, , unit = "%"]) => { const v = lk.raw(k);
      return `<div class="xb-one is-size"><span class="xb-name" title="${xbE(name)}">${xbE(name)}</span><span class="xb-slide"><input type="range" data-size="${xbE(k)}" ${lk.given(k) ? 'data-set="1"' : ""} min="${lo}" max="${hi}" step="1" value="${v}" data-unit="${unit}" aria-label="${xbE(name)}"><output>${v}${unit && ` ${unit}`}</output></span>${xbBackBtn("size", lk.given(k))}</div>`; }).join(""))}`;
}
/** What the boxes say now. A part that isn't on show (another kind of chart's) keeps what it had. */
function xbReadLook(root, old = {}) {
  const colours = { ...(old.colours || {}) }, sizes = { ...(old.sizes || {}) };
  $$("[data-col]", root).forEach((x) => { if (x.dataset.set) colours[x.dataset.col] = x.value; else delete colours[x.dataset.col]; });
  $$("[data-size]", root).forEach((x) => { if (x.dataset.set) sizes[x.dataset.size] = Number(x.value); else delete sizes[x.dataset.size]; });
  return { theme: $(".xb-theme", root).value, accent: $(".xb-accent", root).value, ...(Object.keys(colours).length ? { colours } : {}), ...(Object.keys(sizes).length ? { sizes } : {}) };
}
/** Keeps the boxes in step: a part that follows another shows its colour as that one changes, and other parts are listed when
 *  the overlay's own fields change (a bar more, a line instead of bars). box: where xbLookHtml was drawn; form: the
 *  overlay's fields; data(): what they say now; look0: what was saved. */
function xbWireLook(box, form, b, data, look0 = {}) {
  if (!b) return;
  let kept = look0, listed = "";
  const names = (lk) => JSON.stringify([lk.colours.map((x) => x.slice(0, 2)), lk.sizes.map((x) => x.slice(0, 2))]);
  const opened = () => $$(".xb-more[open]", box).map((x) => x.dataset.more);
  const redraw = () => { const d = data(); kept = xbReadLook(box, kept); listed = names(xbLook(b, d, kept)); box.innerHTML = xbLookHtml(b, d, kept, opened()); };
  const follow = () => {
    kept = xbReadLook(box, kept);
    const lk = xbLook(b, data(), kept), said = { colours: kept.colours, sizes: kept.sizes };
    $$("[data-col]", box).forEach((x) => { if (!x.dataset.set) x.value = xbHexIn(lk, lk.colours.find(([k]) => k === x.dataset.col)?.[2]); });
    $$("[data-size]", box).forEach((x) => { if (!x.dataset.set) x.value = lk.raw(x.dataset.size); x.nextElementSibling.textContent = `${x.value}${x.dataset.unit && ` ${x.dataset.unit}`}`; });
    $$(".xb-one", box).forEach((x) => { $(".xb-back", x).hidden = !$("[data-set]", x); });
    $$(".xb-more", box).forEach((x) => { const n = Object.keys(said[x.dataset.more] || {}).length; $("summary .muted", x).textContent = n ? `${n} changed` : "as usual"; });
  };
  listed = names(xbLook(b, data(), kept));
  box.addEventListener("input", (e) => { if (e.target.matches("[data-col],[data-size]")) e.target.dataset.set = "1"; follow(); });
  box.addEventListener("change", follow);
  box.addEventListener("click", (e) => { const btn = e.target.closest(".xb-back"); if (!btn) return; const x = $("[data-set]", btn.closest(".xb-one")); if (!x) return; delete x.dataset.set; follow(); x.focus(); x.dispatchEvent(new Event("change", { bubbles: true })); });
  form.addEventListener("change", () => { if (names(xbLook(b, data(), kept)) !== listed) redraw(); else follow(); });
}
