// ---- Video styles: Catalog → Templates → Video styles (2026-12-27), laid out like Motion effects: a card for each
// style, saying whether it works on any scene or needs its own artwork, and the play area on the right, where pressing
// a card plays a sample scene in that style. A card's ⋮ has ✎ Change and try (its settings, played as they change;
// nothing is saved) and ＋ Add its Creation style card (for agents; added as your own only when you have no card of
// that name, so nothing of yours is changed). A style is picked in the template editor under Camera → Video style.
if (typeof cardFields === "function") cardFields("video-styles", [["works", "Where it works"], ["created", "Created time", true]]);
const VST_WORKS = { any: "Works on any scene", artwork: "Needs its own artwork", "3d": "For 3D scenes" };   // (2026-12-28: 3D, only listed when the 3D player is installed)
// A style's words on its card: without the two sentences every style ends with (the page says them once).
const vstShort = (s) => String(s.what || "").replace(/ (Captions stay clear above it|Part of the video styles add-on)\./g, "");
// ✎ Change and try: the style's controls beside the sample scene; nothing is kept.
function vstTry(style) {
  modal(`<h2>${esc(style.name)}</h2><div class="muted" style="font-size:var(--size-note)">Change it and see it play. Nothing is kept here: pick the style in the template editor under Camera → Video style to use it.</div>
    <div class="bk-ed"><div class="ss-grid vst-controls">${vstControls(style, vstSettings(style, {}))}</div><div>${previewBox("tp-mid")}</div></div>
    <div class="row window-buttons"><button value="cancel" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true, onClose: () => $("#modal-body .tp-stage")?._stop?.() });
  const root = $("#modal-body");
  const at = vstSampleOf(style);
  const pv = wirePreviewBox($(".tp-pv", root), () => { const set = vstSettings(style, vstReadControls(root, style)); return [at?.slots, { video_style: { id: style.id, settings: set, seed: vstSeed("sample", style.id, set.variation) } }, at?.sample || null, at?.secs || 4]; });
  const again = () => { clearTimeout(again.t); again.t = setTimeout(pv.refresh, 250); };
  root.addEventListener("input", (ev) => { const sv = ev.target.matches("[data-vst][type=range]") && ev.target.parentElement.querySelector(".vst-v"); if (sv) sv.textContent = ev.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); again(); });
  root.addEventListener("change", again);
  $(".tp-pv-play", root)?.click();
}
// Whether the person already has a Creation style card of this title (theirs is never changed or added twice).
const vstHasCard = (style) => (S.styles || []).some((x) => String(x.title || "").trim().toLowerCase() === String(style.creation_style?.title || "").trim().toLowerCase());
function vstAddCard(style) {
  const c = style.creation_style;
  if (!c?.title || !c?.text) return;
  if (vstHasCard(style)) return toast(`You have a Creation style called “${c.title}” already: it's left as it is`);
  let made = null;
  act(`Added the Creation style “${short(c.title, 40)}”`, async () => (made = await call("POST", "styles", { title: c.title, text: c.text, header: c.header || "Visual style", by: "video styles" })), () => call("DELETE", `styles/${made.id}`)).then(() => renderVideoStyles()).catch(() => {});
}
function renderVideoStyles() {
  const all = vstList(), slots = vstSampleSlots();
  const found = searchedList("vstyles", all, { textOf: (s) => [s.name, s.what, VST_WORKS[s.works] || ""], nameOf: (s) => s.name || "", placeholder: "Search video styles…",
    note: `${all.length} style${all.length === 1 ? "" : "s"}. Pick one in the template editor under Camera → Video style.` });
  const card = (s) => `<div class="tp-card" data-vstyle="${esc(s.id)}" tabindex="0" role="button" aria-label="Play ${esc(s.name)}">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${slots ? PLAY_BTN : ""}<b class="tp-name grow">${esc(s.name)}</b>
        ${kebab([["try", "✎ Change and try"], ...(s.creation_style?.title ? [["card", vstHasCard(s) ? "✓ You have its Creation style card" : "＋ Add its Creation style card"]] : [])])}</div>
        <div class="muted tp-note">${esc(vstShort(s))}</div>
        <div class="tp-needs" data-ct="works">${esc(VST_WORKS[s.works] || VST_WORKS.any)}</div>
        ${s.works === "3d" && !vstSampleOf(s)?.sample ? `<div class="muted tp-note">No template here has a 3D scene as its preview, so the sample plays as it is. Pick it on a scene whose picture behind is a 3D scene.</div>` : ""}</div></div>`;
  $("#main").innerHTML = `
    ${catalogNav("motion")}
    ${tplSubNav("video-styles")}
    <div class="card">${pageHead("Video style", help("Whole looks for a video, from the video styles add-on. Press a card to play a sample scene in that style on the right; its ⋮ lets you change its settings and try them, or add its Creation style card, which tells AI agents how to write scenes that suit it. To use a style, pick it in the template editor under Camera → Video style, for a template or for one scene. Everything starts at None, so nothing changes until you pick one. “Works on any scene” styles change any pictures; “Needs its own artwork” styles look right only with pictures made for them."))}</div>
    <div class="tp-layout">${playList("video-styles", found, found.list.map(card))}
    ${playAreaHtml("A sample scene in each style. The captions stay clear above every style. Only one plays at a time.")}</div>`;
  found.wire(() => renderVideoStyles());
  const pa = wirePlayArea($("#main"));
  $$(".tp-card[data-vstyle]").forEach((el) => {
    const s = all.find((x) => x.id === el.dataset.vstyle);
    if (!s) return;
    pa.wire(el, `vstyle:${s.id}`, s.name, slots ? (st) => vstPlay(st, s, {}, s.sample) : null);
    el.addEventListener("kebab", (ev) => {
      if (ev.detail === "try" && slots) vstTry(s);
      if (ev.detail === "card") vstAddCard(s);
    });
  });
}
addOnTplTab("video-styles", { icon: "🎞", label: "Video style", line: "filmstrip", count: () => vstList().length, render: renderVideoStyles });
