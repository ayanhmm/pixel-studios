// ---- Motion effects: Catalog → Templates → Motion effects (2026-12-12; laid out like Template blocks 2026-12-17, the
// owner). One page, a card for each of its looks, and the play area on the right:
// pressing a card plays it there. A card's ⋮ has ✎ Change and try (its settings, words of your own, played as you
// change them) and ＋ Make a block with it (a title text or captions block of your own with this look set); ＋ at the top
// does the same from a list of looks. An effect is also set in any block's Settings tab, or on a cast member's path.
if (typeof cardFields === "function") cardFields("motion-effects", [["effect", "Which effect it belongs to"], ["needs", "Where it is set"], ["created", "Created time", true]]);   // (2026-12-24) Contents
const MFX_WHERE = { big_text: "Title text", captions: "Captions", cast: "a cast member's path (Staging → Cast)" };
const MFX_SAMPLE = "Make it move";
// The scene the cards play: the studio's Story card template with its Gold fade big text (any template and any big
// text block, if those aren't there), every other part off.
function mfxSampleSlots() {
  const t = TPL(), story = tplOf("story-card") || t.templates[0];
  const bt = (t.blocks || []).find((b) => b.id === "gold-fade") || (t.blocks || []).find((b) => b.kind === "big_text" && b.motion !== "none");
  return story && bt ? { ...partOnly(story.slots, "big_text"), big_text: bt.id } : null;
}
const mfxContent = (words) => ({ place: SAMPLE.place, chars: [], things: [], text: words || MFX_SAMPLE, narration: "" });
const mfxPlay = (stage, slots, settings, words) => tplPreview(stage, slots, { big_text: { ...settings, delay: 0.2 } }, true, mfxContent(words), 3.5);
// The block a new block with this effect starts from: the sample's big text block, or a captions block for an effect
// that is only for captions; null for one only set on a cast member's path.
function mfxBase(e) {
  const blocks = TPL().blocks || [];
  if ((e.parts || []).includes("big_text")) return blockOf(mfxSampleSlots()?.big_text) || blocks.find((b) => b.kind === "big_text") || null;
  if ((e.parts || []).includes("captions")) return blocks.find((b) => b.kind === "captions" && b.id !== offBlock("captions")?.id) || null;
  return null;
}
// ＋ Make a block with it: the block dialog (Template blocks' own), starting from the base block with this look's settings.
function mfxNewBlock(e, look, values = look.settings) {
  const base = mfxBase(e);
  if (!base) return toast(`${e.name} is set on a cast member's path (Staging → Cast), not in a block`);
  blockDialog({ ...base, name: `${base.name}, ${look.name}`, settings: (base.settings || []).map((s) => Object.hasOwn(values, s.key) ? { ...s, default: values[s.key] } : s) }, false);
}
// ✎ Change and try: the look's own settings and words of your own, played beside them as they change. Nothing is saved
// unless ＋ Make a block with these is pressed.
function mfxTry(e, look, slots) {
  const base = mfxBase(e) || blockOf(slots.big_text), mine = { ...base, settings: (base?.settings || []).filter((s) => s.addon === e.name || Object.hasOwn(look.settings, s.key)) };   // (the effect's own settings)
  modal(`<h2>${esc(e.name)}: ${esc(look.name)}</h2><div class="muted" style="font-size:var(--size-note)">Change it and see it play. Nothing is kept unless you make a block with it.</div>
    <div class="bk-ed"><div><label>Words</label><input class="mfx-words" maxlength="80" value="${esc(look.sample || MFX_SAMPLE)}" data-nodirty>
      <div style="margin-top:10px"><b style="font-size:var(--size-note)">Its settings</b></div>${blockSettingsFields(mine, look.settings)}</div>
      <div>${previewBox("tp-mid")}</div></div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button>${mfxBase(e) ? `<button value="make">＋ Make a block with these</button>` : ""}</div>`,
  () => { const vals = readBlockFields($("#modal-body"), mine); setTimeout(() => mfxNewBlock(e, look, vals), 0); }, { cls: "wide", nodirty: true, onClose: () => $("#modal-body .tp-stage")?._stop?.() });
  const root = $("#modal-body");
  const pv = wirePreviewBox($(".tp-pv", root), () => [slots, { big_text: { ...readBlockFields(root, mine), delay: 0.2 } }, mfxContent($(".mfx-words", root).value.trim()), 3.5]);
  const again = () => { clearTimeout(again.t); again.t = setTimeout(pv.refresh, 250); };
  root.addEventListener("input", (ev) => { const sv = ev.target.matches("[data-bs]") && ev.target.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = ev.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); again(); });
  root.addEventListener("change", again);
  $(".tp-pv-play", root).click();
}
// ＋ at the top: pick a look (this tab's, or every effect's) to make a block with.
function mfxNewDialog(list) {
  const rows = list.filter(mfxBase).flatMap((e) => e.looks.map((l, li) => ({ e, l, li })));
  modal(`<h2>A new block with a motion effect</h2><div class="muted" style="font-size:var(--size-note)">Pick a look. It becomes a title text (or captions) block of your own, with the look set, to change as you like.</div>
    <div class="nb-list">${rows.map(({ e, l, li }) => `<button type="button" class="mv-card" data-mfx-new="${esc(e.id)}" data-look="${li}"><b>${esc(l.name)}</b><span class="muted">${esc(e.name)}</span></button>`).join("") || emptyBox("No effect here is set in a block.")}</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $$("[data-mfx-new]", $("#modal-body")).forEach((x) => x.onclick = () => { const e = list.find((y) => y.id === x.dataset.mfxNew); mfxNewBlock(e, e.looks[Number(x.dataset.look)]); });
}
function renderMotionEffects() {
  const all = mfxList(), slots = mfxSampleSlots();
  // (2026-12-27, owner) one tab of Catalog → Text: every effect's looks, or one effect's (the menu beside the search: /catalog/motion-effects/<effect>)
  const eff = all.find((e) => e.id === view.sub), shown = eff ? [eff] : all;
  if (!all.length) return void ($("#main").innerHTML = `${catalogNav("motion")}<div class="card">${pageHead("Motion effects")}${emptyBox("No motion effect is installed.")}</div>`);
  const found = searchedList("mfx", shown.flatMap((e) => e.looks.map((l, li) => ({ e, l, li }))), { textOf: ({ e, l }) => [l.name, e.name, e.what], nameOf: (x) => x.l.name || "", placeholder: "Search motion effects…",
    note: eff?.what || "", before: `<select class="mfx-effect" data-own-menu aria-label="Effect" style="width:auto"><option value="">All effects</option>${optionList(all.map((e) => [e.id, e.name]), eff?.id || "")}</select>` }), looks = found.list;
  const card = ({ e, l, li }) => `<div class="tp-card" data-mfx="${esc(e.id)}" data-look="${li}" tabindex="0" role="button" aria-label="Play ${esc(e.name)}: ${esc(l.name)}">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${slots ? PLAY_BTN : ""}<b class="tp-name grow">${esc(l.name)}</b>
        ${kebab([["try", "✎ Change and try"], ...(mfxBase(e) ? [["new", "＋ Make a block with it"]] : [])])}</div>
        <div class="muted tp-note" data-ct="effect">${esc(e.name)}</div>
        <div class="tp-needs" data-ct="needs">Set in: ${esc(e.parts.map((p) => MFX_WHERE[p] || p).join(", "))}</div>${ctWhen(l)}</div></div>`;
  $("#main").innerHTML = `
    ${catalogNav("motion")}
    ${tplSubNav("motion-effects")}
    <div class="card">${pageHead("Motion effects", help("A motion effect, from the motion effects add-on. Press a card to play it in the play area on the right; its ⋮ lets you change it and try it with your own words, or make a title text or captions block of your own with it (＋ at the top too). To use an effect on a template or a scene, pick Text → Title text or Captions and set the effect in its Settings tab (each effect starts as None, so nothing changes until you pick one). Motion paths also add Smooth curve and Turns along the way to a cast member's path."),
      addButton({ id: "mfx-new", tip: "A new block of your own with a motion effect", label: "New block with a motion effect" }))}</div>
    <div class="tp-layout">${playList("motion-effects", found, looks.map(card))}
    ${playAreaHtml("With a sample scene. Only one plays at a time.")}</div>`;
  found.wire(() => renderMotionEffects());
  $(".mfx-effect").onchange = (e) => go("templates", "motion-effects" + (e.target.value ? "/" + e.target.value : ""));
  $("#mfx-new").onclick = () => mfxNewDialog(shown);
  const pa = wirePlayArea($("#main"));
  $$(".tp-card[data-mfx]").forEach((el) => {
    const e = all.find((x) => x.id === el.dataset.mfx), look = e?.looks[Number(el.dataset.look)];
    if (!look) return;
    pa.wire(el, `mfx:${e.id}:${el.dataset.look}`, `${e.name}: ${look.name}`, slots ? (st) => mfxPlay(st, slots, look.settings, look.sample) : null);
    el.addEventListener("kebab", (ev) => {
      if (ev.detail === "try" && slots) mfxTry(e, look, slots);
      if (ev.detail === "new") mfxNewBlock(e, look);
    });
  });
}
addOnTplTab("motion-effects", { icon: "✦", label: "Motion effects", count: () => MFX_EFFECTS.length, render: renderMotionEffects });
