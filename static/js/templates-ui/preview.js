// What a template's preview shows: the sample pictures and words, or the template's own (2026-12-26, owner: "the Blocky town · 3D scene, this
// template seems faulty": it is for 3D scenes and its preview showed a flat lake). t: {slots, cast, preview: {place (a picture's id), text, narration}}.
function tplSample(t) {
  const p = t.preview || {}, im = p.place && imageOf(p.place), n = Array.isArray(t.cast?.characters) ? t.cast.characters.length : blockOf(t.slots?.layout)?.needs?.characters ?? 0;
  const stage3d = im?.scene3d && addOn("3d-player")?.backdrop ? im.scene3d : null;   // a 3D scene plays, as in a video's scene
  return { place: im ? "/" + im.url.replace(/^\//, "") : SAMPLE.place, ...(stage3d ? { stage3d } : {}), chars: Array.from({ length: Math.max(n, 0) }, (_, i) => SAMPLE.chars[i % SAMPLE.chars.length]), things: SAMPLE.things, text: p.text || SAMPLE.text, narration: p.narration || SAMPLE.narration };
}
const tplSampleSecs = (t) => { const s = imageOf(t.preview?.place)?.scene3d?.seconds; return s ? Math.max(PREVIEW_SECS, Math.min(10, s)) : PREVIEW_SECS; };   // long enough to see a 3D scene's shots
// Plays a scene made of these blocks on a stage element, with sample pictures: the same HTML a renderer gets, looping.
// play = false draws it still (as it looks a moment before it ends). Calling it again on the same stage replaces it.
// (code review 2026-12-02 #35) it always plays; play stays a parameter so the callers' places don't move
function tplPreview(stage, slots, settings = {}, play = true, content = null, duration = PREVIEW_SECS, sfx = []) {
  const music = stage._music; stage._music = null;   // (2026-12-28) the Audio card's track goes on when only the settings changed
  stage._stop?.();
  const sounds = [];   // its SFX, played at their moments each time it plays (a preview only)
  const hush = () => { sounds.splice(0).forEach((x) => { clearTimeout(x.t); x.a?.pause(); }); };
  const draw = () => {
    if (!stage.isConnected) return stage._stop?.();   // its page was left
    const c0 = content || tplSample({ slots, cast: settings.cast });
    const { html, events, moveSfx } = sceneDoc(slots, settings, { ...c0, chars: (c0.chars || []).map(svgChar), things: (c0.things || []).map(svgChar) }, { duration, preview: true });
    if ((sfx || []).length || moveSfx.length) { hush(); [...sfxTimes(events, sfx), ...moveSfx].forEach((x) => { const a = audioOf(x.audio); if (!a) return; const s0 = { t: setTimeout(() => { s0.a = new Audio(audUrl(a)); s0.a.volume = Math.min(1, (x.volume ?? 100) / 100); s0.a.play().catch(() => {}); }, x.at * 1000) }; sounds.push(s0); }); }
    stage._lt?.(); stage._lt = null;
    stage.innerHTML = html;
    addOn("3d-player")?.mount(stage);
    playLotties(stage, true).then((stop) => { stage._lt = stop; });
  };
  draw();
  stage._music = previewMusic(stage, slots, settings, music);
  const loading = [...Object.values(SVG_TEXT).filter((v) => v instanceof Promise),   // an SVG character still loading, or a thing being measured: draw again once it's here
    ...(content || { things: SAMPLE.things }).things?.map((u) => FIT[fitKey(u)]).filter((v) => v instanceof Promise) || []];
  if (loading.length) Promise.all(loading).then(() => { if (stage.isConnected && stage._stop) draw(); });
  const timer = setInterval(draw, duration * 1000 + 350);
  stage._stop = () => { clearInterval(timer); hush(); stage._music?.audio.pause(); stage._music = null; stage._lt?.(); stage._lt = null; stage._stop = null; };
}
// A preview spot: empty until ▶ is pressed (nothing is built or animated before that), ⏹ stops it and empties it
// again. get() gives [slots, settings] at the moment it plays, so changed settings show on the next ▶ (or refresh()).
const previewBox = (cls) => `<div class="tp-pv ${cls}"><div class="tp-stage"></div><button type="button" class="tp-pv-play" data-tip="Play a preview with sample pictures" aria-label="Play the preview">▶</button><span class="tp-pv-note">Preview</span></div>`;
function wirePreviewBox(box, get) {
  const stage = $(".tp-stage", box), btn = $(".tp-pv-play", box);
  const stop = () => { stage._stop?.(); stage.innerHTML = ""; box.classList.remove("on"); btn.textContent = "▶"; btn.dataset.tip = "Play a preview with sample pictures"; };
  // get() gives [slots, settings, content, duration, sfx, ready]: ready (optional) is a promise to wait for before drawing
  const play = () => {
    const [slots, settings, content, duration, sfx, ready] = get(), n = (box._n = (box._n || 0) + 1);
    const draw = () => { if (box._n === n && box.classList.contains("on")) tplPreview(stage, slots, settings, true, content, duration, sfx); };
    box.classList.add("on"); btn.textContent = "⏹"; btn.dataset.tip = "Stop the preview";
    if (ready) Promise.resolve(ready).catch(() => null).then(draw); else draw();
  };
  btn.onclick = (e) => { e.preventDefault(); e.stopPropagation(); hideTip(); if (box.classList.contains("on")) stop(); else play(); };
  return { refresh: () => { if (box.classList.contains("on")) play(); }, stop };
}
// A block's or template's instruction with values filled in (as the server does it), for showing what a renderer follows.
function fillInstr(b, values = {}) {
  let t = b?.instruction || "";
  for (const s of b?.settings || []) {
    let v = values[s.key] ?? s.default;
    if (s.type === "image") v = v ? `${v} (${imageOf(v)?.name || "?"})` : "(none: use the place)";
    if (s.type === "audio") v = v ? `${v} (${audioOf(v)?.name || "?"}; the studio plays it at Compile, so the scene itself has no music)` : "(none: choose by mood)";
    if (s.type === "font") v = fontOf(v).name;
    t = t.replaceAll(`{${s.key}}`, String(v));
  }
  return t;
}
const tplInstr = (slots, settings = {}) => [...TPL_SLOTS.map((k) => fillInstr(blockOf(slots[k]), { ...(settings[k] || {}) })),
  ...(settings.elements || []).map((e) => { const b = blockOf(e.element), im = imageOf(e.image); return b ? fillInstr(b, { ...(e.settings || {}) }) + (im ? ` Its picture: “${im.name}”.` : " (No picture is set yet, so it isn't drawn.)") : ""; })].filter(Boolean).join("\n");
// the SVGs of a scene's rigged background elements (loaded before it's drawn for a build)
const elementSvgs = (settings) => (settings?.elements || []).map((e) => imageOf(e.image)).filter((im) => im && (im.rig || []).length && /\.svg$/i.test(im.url)).map((im) => "/" + im.url);
// A block shown on its own: the "Story card" template with this block in its slot.
const elementSolo = (b, values = {}) => [{ ...(tplOf("story-card")?.slots || {}), character: "still-character" }, { elements: [{ element: b.id, ...(Object.keys(values).length ? { settings: values } : {}) }] }];   // a BG element on the sample scene
// (2026-12-01) the template editor's "<part> only": this template with every other part off (a still background and
// standing characters, no big text, captions, camera move, transition or music), so only that part moves
const partOnly = (slots, k) => Object.fromEntries(TPL_SLOTS.map((x) => [x, x === k || x === "layout" ? slots[x] : offBlock(x)?.id || slots[x]]));
const soloSlots = (b) => ({ ...(tplOf("story-card")?.slots || {}), ...(b.kind === "layout" && b.needs?.characters === 0 ? { character: "still-character" } : {}), [b.kind]: b.id });

// Resources → Templates: Templates, Template blocks (every block, in a folder per kind: layouts, backgrounds,
// characters, big text, captions, camera, transitions, sound), Audios and Images.
// /templates/<kind> (older links) opens Template blocks with that folder open.
const TP_TABS = ["templates", "motion", "explainers", "movements", "poses", "aspects", "audios", "images", "videos"];
let TP_PLAYING = "";
let MI_KIND = "";   // the kind of block Template blocks shows (a tab along the top); TP_PLAYING: what the play area plays ("tpl:<id>" or "blk:<id>"), so it carries on when the page is drawn again
const tplTagsOf = (t) => { const n = Number(t.needs?.characters || 0);
  return [t.builtin ? "built in" : "yours", n ? `${n} character${n === 1 ? "" : "s"}` : "no characters", ...(t.needs?.place === "required" ? ["needs a place"] : []), ...(t.needs?.text === "required" ? ["needs words"] : []), ...(t.tags || [])]; };
const blkTagsOf = (b) => [b.builtin ? "built in" : "yours", ...(b.tags || [])];
const tagLine = (x) => (x.tags || []).length ? `<div class="tp-tags">${x.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : "";
// Catalog → Templates → Movable aspects (2026-11-30): every named part a rigged drawing can have (its id is its name in
// the drawing, id="ps-<id>"), with what it is, what can have it (tags: character, place, thing), where it turns from,
// and its positions (a mouth open and closed: a layer each). The drawing board offers a part only when it's here with
// the drawing's kind among its tags; movements move these parts.
const ASP = { sel: "", draft: null };
const ASP_PIVOTS = [["top", "Its top (an arm at the shoulder)"], ["bottom", "Its bottom (a head at the neck)"], ["centre", "Its middle"], ["left", "Its left end"], ["right", "Its right end"]];
