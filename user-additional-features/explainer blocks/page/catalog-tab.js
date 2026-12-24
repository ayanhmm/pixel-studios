// ---- Explainer blocks: Catalog → Templates → Explainer blocks (2026-12-13; laid out like Template blocks 2026-12-17,
// the owner). A tab along the top for each group of blocks (and All), a card for each block, and the play area on the
// right: pressing a card plays its sample there. A card's ⋮ has ✎ Change and try (its own fields and look, played as
// they change) and ＋ Add to a scene… (a video's scene, then that scene's 📊 Explainer blocks… with the block added);
// ＋ at the top does the same for any block. Nothing here is saved until a scene is.
if (typeof cardFields === "function") cardFields("explainers", [["what", "What it does"], ["made", "How a sample is made"], ["needs", "Where it is set"], ["created", "Created time", true]]);   // (2026-12-24) Contents
const XB_GROUPS = [["data", "Charts and data", ["chart", "timeline", "map"]], ["talk", "Quizzes and stories", ["quiz", "comic-panels"]], ["clips", "Clips", ["manim-clips"]]];
let XB_TAB = "";   // the group whose blocks show ("": all of them)
const xbGroupOf = (id) => XB_GROUPS.find(([, , ids]) => ids.includes(id))?.[0] || "other";
const xbGroups = () => [...XB_GROUPS.map(([g, name]) => [g, name, XB_BLOCKS.filter((b) => xbGroupOf(b.id) === g)]), ["other", "Other", XB_BLOCKS.filter((b) => xbGroupOf(b.id) === "other")]].filter(([, , bs]) => bs.length);
const XB_SAMPLE_PLACE = { x: 50, y: 50, w: 88 };
// The sample scene a block plays in: the Story card template with the block over it (a map's outlines read first).
// (2026-12-21, owner: "manim clips still dont seem to work, cannot see its preview") The data goes through the block's own
// resolve first, as a real scene's does (xbResolved): a Manim clip's sample is only its clip id, and its address and length come
// from resolve. Without it the clip had no address and the block drew nothing, so the card and ✎ Change and try played an empty scene.
function xbSampleScene(b, data, look = { theme: "dark" }) {
  const story = tplOf("story-card");
  let ready = data || {};
  try { ready = b.resolve?.(data || {}, null) || ready; } catch (e) { console.error("explainer sample:", e); }   // (a block that needs a video to resolve: drawn as it is)
  return story ? [story.slots, { ...(story.settings || {}), explainers: [{ block: b.id, place: { ...XB_SAMPLE_PLACE }, look, data: ready }] }, { place: SAMPLE.place, chars: [], things: [], text: "", narration: "" }, 7] : null;
}
function xbPlayOn(stage, b, data, look) {
  const sc = xbSampleScene(b, data, look);
  if (!sc) return;
  Promise.resolve(b.ready?.(data)).catch(() => {}).finally(() => { if (stage.isConnected && stage.parentElement?.classList.contains("on")) tplPreview(stage, sc[0], sc[1], true, sc[2], sc[3]); });
}
// ✎ Change and try: the block's own fields and its look, with the sample scene beside them. ＋ Add to a scene… takes
// what is set here along.
// (2026-12-18) a block's sample: its own, or one it finds now (a Manim clip: the newest one made on this Mac)
const xbSample = (b) => b.sample || (typeof b.sampleNow === "function" ? b.sampleNow() : null);
function xbTry(b) {
  const data0 = JSON.parse(JSON.stringify(xbSample(b) || {}));
  modal(`<h2>${xbE(b.icon)} ${xbE(b.name)}</h2><div class="muted" style="font-size:13px">Change it and see it play. Nothing is kept unless you add it to a scene.</div>
    <div class="xb-dialog"><div class="card"><div class="ss-grid xb-form">${b.form(data0, null)}</div>
      <div class="ss-grid" style="margin-top:8px"><label>Look</label><span class="row" style="gap:6px"><select class="xb-theme" style="width:auto">${[["dark", "Dark panel"], ["light", "Light panel"], ["none", "No panel"]].map(([t, l]) => `<option value="${t}">${l}</option>`).join("")}</select><input type="color" class="xb-accent" value="#ffc83d" style="width:52px;height:30px;padding:2px" data-tip="Its colour"></span></div></div>
      <div class="xb-side">${previewBox("xb-stage")}</div></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="scene">＋ Add to a scene…</button></div>`,
  () => { setTimeout(() => xbToScene(b, cur()), 0); }, { cls: "xb-modal", nodirty: true, onClose: () => $("#modal-body .tp-stage")?._stop?.() });
  const root = $("#modal-body"), form = $(".xb-form", root);
  let data = data0;
  b.wire?.(form, data);
  const look = () => ({ theme: $(".xb-theme", root).value, accent: $(".xb-accent", root).value });
  const cur = () => { data = b.read(form, data); return { data, look: look() }; };
  const pv = wirePreviewBox($(".tp-pv", root), () => { const c = cur(); Promise.resolve(b.ready?.(c.data)).catch(() => {}); return xbSampleScene(b, c.data, c.look); });
  const again = () => { clearTimeout(again.t); again.t = setTimeout(pv.refresh, 300); };
  root.addEventListener("input", again);
  root.addEventListener("change", again);
  if (xbSample(b)) $(".tp-pv-play", root).click();
}
// ＋ Add to a scene…: pick a video and one of its scenes made from a template, then its 📊 Explainer blocks… opens
// with the block added (saved, with undo, only when that pop-up is saved).
function xbToScene(b0 = null, given = null) {
  const reels = (S.reels || []).filter((r) => (r.clips || []).some((c) => tplOf(c.template_effective)));
  if (!reels.length) return toast("No video has a scene made from a template yet");
  const sceneOpts = (r) => (r.clips || []).map((c, i) => [c, i]).filter(([c]) => tplOf(c.template_effective)).map(([c, i]) => `<option value="${xbE(c.id)}">${xbE(clipLabel(c, i))}${xbOf(r, c).length ? ` (${xbOf(r, c).length} block${xbOf(r, c).length === 1 ? "" : "s"})` : ""}</option>`).join("");
  modal(`<h2>Add an explainer block to a scene</h2><div class="muted" style="font-size:13px">Pick the scene. Its 📊 Explainer blocks… opens with the block added, to place and time before you save.</div>
    <div class="ss-grid" style="margin-top:10px">${b0 ? "" : `<label>Block</label><select class="xbt-block">${XB_BLOCKS.map((b) => `<option value="${xbE(b.id)}">${xbE(b.icon)} ${xbE(b.name)}</option>`).join("")}</select>`}
      <label>Video</label><select class="xbt-video">${reels.map((r) => `<option value="${xbE(r.id)}">${xbE(short(r.title || r.id))}</option>`).join("")}</select>
      <label>Scene</label><select class="xbt-scene" name="scene" required>${sceneOpts(reels[0])}</select></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="open">Open its 📊 Explainer blocks…</button></div>`, () => {
    const root = $("#modal-body"), b = b0 || xbBlock($(".xbt-block", root).value), r = reelOf($(".xbt-video", root).value);
    const i = (r?.clips || []).findIndex((c) => c.id === $(".xbt-scene", root).value);
    if (!b || i < 0) return false;
    const item = { block: b.id, place: { ...XB_PLACE }, look: given?.look || { theme: "dark" }, data: JSON.parse(JSON.stringify(given?.data || xbSample(b) || {})) };
    xbSceneDialog(r, r.clips[i], i, item);
    return false;   // (the scene's pop-up is drawn in this one's place)
  }, { nodirty: true });
  $(".xbt-video", $("#modal-body")).onchange = (e) => { $(".xbt-scene", $("#modal-body")).innerHTML = sceneOpts(reelOf(e.target.value)); };
}
function xbCatalog(main) {
  const groups = xbGroups();
  if (XB_TAB && !groups.some(([g]) => g === XB_TAB)) XB_TAB = "";
  const shown = (XB_TAB ? groups.filter(([g]) => g === XB_TAB) : groups).flatMap(([, , bs]) => bs);
  const what = (b) => xbList().find((x) => x.id === b.id)?.what || "";
  const list = sortList("xb", shown.filter((b) => matches("xb", [b.name, what(b)].join(" "))));
  const card = (b) => `<div class="tp-card" data-xb="${xbE(b.id)}" tabindex="0" role="button" aria-label="Play ${xbE(b.name)}">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${xbSample(b) ? PLAY_BTN : ""}<b class="tp-name grow">${xbE(b.icon)} ${xbE(b.name)}</b>
        ${kebab([...(xbSample(b) || b.form ? [["try", "✎ Change and try"]] : []), ["scene", "＋ Add to a scene…"]])}</div>
        <div class="muted tp-note" data-ct="what">${xbE(what(b))}</div>
        ${b.sample ? "" : `<div class="tp-needs" data-ct="made">Made on this Mac with Manim (see the guide's Manim clips steps): ✎ Change and try makes one${xbSample(b) ? ", and the newest plays here" : ""}.</div>`}
        <div class="tp-needs" data-ct="needs">Set in: a scene's template editor → Staging → 📊 Explainer blocks</div>${ctWhen(b)}</div></div>`;
  const tabs = `<nav class="re-tabs sub-nav mi-nav" aria-label="Groups of explainer blocks">${[["", "All", XB_BLOCKS], ...groups].map(([g, name, bs]) =>
    `<button type="button" class="re-tab ${g === XB_TAB ? "on" : ""}" ${g === XB_TAB ? 'aria-current="page"' : ""} data-xb-tab="${xbE(g)}">${xbE(name)} <span class="muted">${bs.length}</span></button>`).join("")}</nav>`;
  main.innerHTML = `${catalogNav("explainers")}${tplSubNav("explainers")}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Explainer blocks</h2>${help("Blocks from the explainer blocks add-on, in groups along the top. Press a card to play its sample in the play area on the right; its ⋮ lets you change it and try it, or add it to a scene. A scene made from a template takes up to 3 blocks, each coming in at a moment of the scene (its start, a word), set with 📊 Explainer blocks… in the scene's Scene tab.")}</div>
      <button type="button" class="icon-only" id="xb-new" data-tip="Add an explainer block to a scene" aria-label="Add an explainer block to a scene">＋</button></div></div>
    ${tabs}
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search"><span class="muted" style="font-size:12px">${XB_BLOCKS.length} block${XB_BLOCKS.length === 1 ? "" : "s"}, up to ${XB_MAX} per scene.</span><span class="grow"></span>${searchBox("xb", "Search explainer blocks…")}${sortSelect("xb", [])}</div>
      <div class="card-grid tp-grid" data-ct-page="explainers">${list.map(card).join("") || emptyBox()}</div></div>
    ${playAreaHtml("With a sample scene. Only one plays at a time.")}</div>`;
  wireSearch("xb", () => xbCatalog(main));
  $$("[data-xb-tab]", main).forEach((x) => x.onclick = () => { XB_TAB = x.dataset.xbTab; xbCatalog(main); });
  $("#xb-new", main).onclick = () => xbToScene();
  const pa = wirePlayArea(main);
  $$(".tp-card[data-xb]", main).forEach((el) => {
    const b = xbBlock(el.dataset.xb);
    if (!b) return;
    const smp = xbSample(b);
    pa.wire(el, "xb:" + b.id, b.name, smp ? (st) => xbPlayOn(st, b, smp) : null);
    el.addEventListener("kebab", (e) => {
      if (e.detail === "try") xbTry(b);
      if (e.detail === "scene") xbToScene(b);
    });
  });
}
