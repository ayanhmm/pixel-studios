// ---- Motion effects: Catalog → Templates → Motion effects (2026-12-12). Every effect and its looks as cards that
// play a short sample while the pointer is on them (or once tapped), and where each is set. Nothing here is saved:
// an effect is picked in a block's Settings tab (a template's or a scene's), or on a cast member's path.
const MFX_WHERE = { big_text: "Big text", captions: "Captions", cast: "a cast member's path (Staging → Cast)" };
const MFX_SAMPLE = "Make it move";
// The scene the cards play: the studio's Story card template with its Gold fade big text (any template and any big
// text block, if those aren't there), every other part off.
function mfxSampleSlots() {
  const t = TPL(), story = tplOf("story-card") || t.templates[0];
  const bt = (t.blocks || []).find((b) => b.id === "gold-fade") || (t.blocks || []).find((b) => b.kind === "big_text" && b.motion !== "none");
  return story && bt ? { ...partOnly(story.slots, "big_text"), big_text: bt.id } : null;
}
function renderMotionEffects() {
  const list = mfxList(), slots = mfxSampleSlots();
  $("#main").innerHTML = `
    ${catalogNav("motion")}
    ${tplSubNav("motion-effects")}
    <div class="card"><div class="row" style="gap:6px"><h2>Motion effects</h2>${help("Effects from the motion effects add-on. Point at a card to see it (or press it, which also works with the keyboard). To use one, open a template or a scene, pick its Big text or Captions part, and set the effect in its Settings tab (each effect starts as None, so nothing changes until you pick one). Motion paths also add Smooth curve and Turns along the way to a cast member's path.")}</div>
      <div class="muted" style="font-size:13px;margin-top:4px">${list.length} effect${list.length === 1 ? "" : "s"}. Each one is set in a block's Settings tab.</div></div>
    ${list.map((e) => `<section class="card mfx-effect" aria-label="${esc(e.name)}"><div class="row between"><h3 style="margin:0">${esc(e.name)}</h3><span class="muted" style="font-size:12px">Set in: ${esc(e.parts.map((p) => MFX_WHERE[p] || p).join(", "))}</span></div>
      <div class="muted" style="font-size:13px;margin:4px 0 10px">${esc(e.what)}</div>
      <div class="mfx-grid">${e.looks.map((l, li) => `<button type="button" class="mfx-card" data-mfx="${esc(e.id)}" data-look="${li}" aria-pressed="false" aria-label="Play ${esc(e.name)}: ${esc(l.name)}"><div class="tp-stage mfx-stage"></div><span class="mfx-name">${esc(l.name)}</span></button>`).join("")}</div></section>`).join("")}`;
  if (!slots) return;
  const play = (card) => {
    const e = list.find((x) => x.id === card.dataset.mfx), look = e?.looks[Number(card.dataset.look)];
    if (!look) return;
    tplPreview($(".mfx-stage", card), slots, { big_text: { ...look.settings, delay: 0.2 } }, true, { place: SAMPLE.place, chars: [], things: [], text: look.sample || MFX_SAMPLE, narration: "" }, 3.5);
    card.classList.add("on"); card.setAttribute("aria-pressed", "true");
  };
  const stop = (card) => { const st = $(".mfx-stage", card); st._stop?.(); st.innerHTML = ""; card.classList.remove("on"); card.setAttribute("aria-pressed", "false"); };
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;   // (less motion asked for: a card plays only when pressed)
  $$(".mfx-card").forEach((c) => {
    if (!still) { c.addEventListener("mouseenter", () => play(c)); c.addEventListener("mouseleave", () => stop(c)); }
    c.addEventListener("click", () => (c.classList.contains("on") ? stop(c) : play(c)));
  });
}
addOnTplTab("motion-effects", { icon: "✦", label: "Motion effects", count: () => MFX_EFFECTS.length, render: renderMotionEffects });
