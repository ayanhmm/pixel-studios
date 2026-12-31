// Everything needed to draw a scene: its template's blocks (with this scene's own changes), its pictures and words, and
// its length. Null when it has no template. missing: what it would show but has no picture for.
// ---- Morphs: how one of a scene's own pictures looks, applied while the scene is drawn (nothing is copied, and it
// works with zoom and pan): brighten or darken, soften (blur), colour (saturation), contrast, black & white, a tint
// in a colour, dark edges (vignette, the place only), flip, and the focus point (which part of the place stays in the
// frame). Kept in the scene's images as morphs {"place" | "characters.<n>" | "things.<n>": {…}}.
const MORPH_FIELDS = {   // key: [min, max, default, label, place only]
  brightness: [-80, 80, 0, "Brighten / darken"], blur: [0, 20, 0, "Soften"], saturation: [-100, 100, 0, "Colour"], contrast: [-60, 60, 0, "Contrast"],
  grayscale: [0, 100, 0, "Black & white"], tint_amount: [0, 100, 0, "Tint"], vignette: [0, 100, 0, "Dark edges", true], focus_x: [0, 100, 50, "Focus across", true], focus_y: [0, 100, 50, "Focus up / down", true] };
const MORPH_PRESETS = { none: ["None", {}], readable: ["Readable background", { brightness: -35, blur: 3 }], calm: ["Calm", { saturation: -40, contrast: -10, brightness: -8 }],
  pop: ["Pop", { saturation: 35, contrast: 18 }], tinted: ["Tinted", { tint: DEFAULT_TINT, tint_amount: 35, grayscale: 30 }], bw: ["Black & white", { grayscale: 100, contrast: 10 }] };
const morphOn = (m) => !!m && Object.entries(m).some(([k, v]) => k === "flip" ? v === true : MORPH_FIELDS[k] ? Number(v) !== MORPH_FIELDS[k][2] : false);
const hueOf = (hex) => { const n = parseInt(String(hex || DEFAULT_TINT).slice(1), 16), r = (n >> 16) / 255, g = ((n >> 8) & 255) / 255, b = (n & 255) / 255, mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
  if (!d) return 0; const h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; return Math.round(h * 60 + 360) % 360; };
// Its CSS filter. tintAsFilter: the tint made with filters (a character or thing: it keeps its outline); the place has
// a coloured layer on top instead (morphLayers).
function morphFilter(m, tintAsFilter = true) {
  if (!morphOn(m)) return "";
  const f = [], v = (k) => Number(m[k]) || 0;
  if (v("brightness")) f.push(`brightness(${(1 + v("brightness") / 100).toFixed(2)})`);
  if (v("contrast")) f.push(`contrast(${(1 + v("contrast") / 100).toFixed(2)})`);
  if (v("saturation")) f.push(`saturate(${Math.max(0, 1 + v("saturation") / 100).toFixed(2)})`);
  if (v("grayscale")) f.push(`grayscale(${v("grayscale")}%)`);
  if (tintAsFilter && v("tint_amount")) { const a = v("tint_amount") / 100; f.push(`sepia(${a.toFixed(2)}) saturate(${(1 + a).toFixed(2)}) hue-rotate(${hueOf(m.tint) - 38}deg)`); }
  if (v("blur")) f.push(`blur(${(v("blur") / 6).toFixed(2)}cqh)`);
  return f.join(" ");
}
// The place's tint and dark edges, as layers over it.
function morphLayers(m) {
  if (!morphOn(m)) return "";
  const a = Number(m.tint_amount) || 0, vg = Number(m.vignette) || 0;
  return (a ? `<div class="mo" style="background:${esc(m.tint || DEFAULT_TINT)};opacity:${(a / 100).toFixed(2)};mix-blend-mode:color"></div>` : "")
    + (vg ? `<div class="mo" style="background:radial-gradient(ellipse at center, transparent ${Math.round(70 - vg * 0.35)}%, rgba(0,0,0,${(0.25 + vg / 140).toFixed(2)}) 100%)"></div>` : "");
}
// A few words for what a morph does, for its badge (or its preset's name).
function morphBadge(m) {
  if (!morphOn(m)) return "";
  if (m.preset && MORPH_PRESETS[m.preset] && m.preset !== "none") return MORPH_PRESETS[m.preset][0].toLowerCase();
  const v = (k) => Number(m[k]) || 0, w = [];
  if (v("brightness") < 0) w.push("darkened"); if (v("brightness") > 0) w.push("brightened"); if (v("blur")) w.push("soft");
  if (v("grayscale") >= 80) w.push("black & white"); else if (v("saturation") < 0) w.push("calmer"); else if (v("saturation") > 0) w.push("vivid");
  if (v("contrast")) w.push(v("contrast") > 0 ? "more contrast" : "less contrast"); if (v("tint_amount")) w.push("tinted"); if (v("vignette")) w.push("dark edges");
  if (m.flip) w.push("flipped"); if (m.focus_x != null && (v("focus_x") !== 50 || v("focus_y") !== 50) && (m.focus_y != null || m.focus_x != null)) w.push("focus moved");
  return w.slice(0, 3).join(" · ");
}
// The scenes around one (left-out ones skipped), and where a background kept from the scene before comes from.
const sceneAt = (r, c, step) => { const l = r.clips || []; let i = l.findIndex((x) => x.id === c.id) + step; while (i >= 0 && i < l.length && l[i].edit?.skip) i += step; return i >= 0 && i < l.length ? l[i] : null; };
function bgClipOf(r, c) {   // BG → Same as the scene before: its picture or video, look and motion (followed back through a chain)
  let x = c, n = 0;
  while (x?.bg?.same && n++ < 60) x = sceneAt(r, x, -1);
  return x;
}
/** (2026-12-26) The words of the other scenes one background plays through, on that background's own clock (0 = where it began): {before, after}, or null when it is only
 *  this scene's. A 3D scene that carries on finds its word cues and moves its mouths by them, so it stands at the cut where it stood just before it. */
function bgRunWords(r, c, bc) {
  const before = [], after = [], take = (x, at, list) => (x.voice?.words || []).forEach((w) => list.push({ ...w, start: w.start + 0.15 + at, end: w.end + 0.15 + at }));
  let at = 0, x = bc, n = 0;
  for (; x && x.id !== c.id && n < 60; x = sceneAt(r, x, 1), n++) { take(x, at, before); at += sceneSecs(x); }
  if (!x) return null;
  for (at += sceneSecs(c), x = sceneAt(r, c, 1); x?.bg?.same && n < 60; x = sceneAt(r, x, 1), n++) { take(x, at, after); at += sceneSecs(x); }
  return before.length || after.length ? { before, after } : null;
}
// (2026-12-30) The named marks (time-marks.js) of the scenes a kept background runs through, in its own seconds (from the first of them, bc),
// merged by name: a 3D scene behind them is timed by them as by bgRunWords' words. {name: {label, times}}, or null when none has any.
function bgRunMarks(r, c, bc) {
  const out = {}; let at = 0, x = bc, n = 0;
  const take = (y, t) => { for (const [name, m] of Object.entries(y.time_marks || {})) { const ts = Array.isArray(m?.times) ? m.times.map(Number).filter(Number.isFinite) : []; if (!ts.length) continue; const o = (out[name] ||= { label: m.label || name, times: [] }); ts.forEach((v) => { if (o.times.length < 400) o.times.push(Math.round((v + t) * 1000) / 1000); }); } };
  for (; x && x.id !== c.id && n < 60; x = sceneAt(r, x, 1), n++) { take(x, at); at += sceneSecs(x); }
  if (!x) return null;
  for (take(c, at), at += sceneSecs(c), x = sceneAt(r, c, 1); x?.bg?.same && n < 60; x = sceneAt(r, x, 1), n++) { take(x, at); at += sceneSecs(x); }
  return Object.keys(out).length ? out : null;
}
const sceneSecs = (c) => { const words = String(c.narration || c.caption_text || "").split(/\s+/).filter(Boolean).length;
  const more = (c.voice_more || []).reduce((t, x) => t + Math.max(0, Number(x.offset) || 0) + (Number(x.duration) || 0), 0);   // (2026-12-08) its voice pieces after the first
  return Number(c.length) || (c.voice?.duration || more ? Math.round(((c.voice?.duration ? c.voice.duration + 0.15 : 0) + more + 0.65) * 10) / 10 : words ? Math.min(60, Math.max(3, Math.round((words / 2.5 + 1.2) * 10) / 10)) : 5); };
// A character's loops carried on across a cut (2026-12-01): when the scene before has the same card, a character's
// looping moves (its picture's own, and the cast movements both scenes give it) go on from where they were at the cut,
// so a fight stance doesn't snap straight or stand still for a second. Each character chooses (its scene's Images →
// Across cuts, kept as images.layers["characters.<n>"].carry): "place" (the default: only when the scene keeps the
// place, BG "same"), "any" (any cut) or "never". → per character slot {t: seconds its picture's own loops have played,
// mt: {movement id: seconds that cast movement has played}} or null. Each movement keeps its own time: one a later
// scene added has played only since then (a fight stance from scene 3 on, under an elbow sway from scene 2).
const CARRY = [["place", "Goes on if the place does (default)"], ["any", "Goes on at any cut"], ["never", "Starts fresh here"]];
function carryInto(r, c, memo = new Map()) {
  if (memo.has(c.id)) return memo.get(c.id);
  const own = c.images || {}, out = [];
  memo.set(c.id, out);   // (a loop in the scenes can't recurse for ever)
  const p = sceneAt(r, c, -1);
  (own.characters || []).forEach((card, i) => {
    const mode = own.layers?.[`characters.${i}`]?.carry || "place", j = p ? (p.images?.characters || []).indexOf(card) : -1;
    if (!card || mode === "never" || j < 0 || (mode === "place" && !c.bg?.same)) return void (out[i] = null);
    const before = carryInto(r, p, memo)[j], pp = sceneParts(r, p, null, { noCarry: true });
    if (!pp) return void (out[i] = null);
    const start = before ? -before.t : loopStartOf(pp, j), r3 = (v) => Math.round(Math.max(0, v) * 1000) / 1000;   // when its loops started in the scene before
    const mt = {};
    (pp.settings.cast?.characters?.[j]?.moves || []).forEach((m) => { mt[m] = r3(before?.mt?.[m] != null ? before.mt[m] + pp.duration : pp.duration - (before ? 0 : start)); });   // one new there started at its cut
    out[i] = { t: r3(pp.duration - start), mt };
  });
  return out;
}
// Background elements going on across a cut (2026-12-01): an element of this scene whose picture card and kind (drift,
// fly, twinkle…) the scene before also had carries on from where it was (clouds keep drifting, birds keep flying, lights
// keep their phase), with the same spread. Each element chooses (its "carry" in BG → Elements → Across cuts): "place"
// (the default: only when the scene keeps the place, BG "same"), "any" or "never". → per element {t: seconds it has
// run, seed: its index in the scene it started in (its "random" spread)} or null.
function elCarryInto(r, c, memo = new Map()) {
  if (memo.has(c.id)) return memo.get(c.id);
  const out = []; memo.set(c.id, out);
  const me = sceneParts(r, c, null, { noCarry: true }), p = sceneAt(r, c, -1), pp = p ? sceneParts(r, p, null, { noCarry: true }) : null;
  if (!me) return out;
  const pe = pp?.settings.elements || [], used = new Set();
  (me.settings.elements || []).forEach((e, i) => {
    const mode = e.carry || "place";
    if (!pp || !e.image || mode === "never" || (mode === "place" && !c.bg?.same)) return void (out[i] = null);
    const j = pe.findIndex((x, k) => !used.has(k) && x.element === e.element && x.image === e.image);
    if (j < 0) return void (out[i] = null);
    used.add(j);
    const before = elCarryInto(r, p, memo)[j];
    out[i] = { t: Math.round(((before?.t || 0) + pp.duration) * 1000) / 1000, seed: before ? before.seed : j };
  });
  return out;
}
const loopStartOf = (pp, j) => { try { return sceneDoc(pp.slots, pp.settings, pp.content, { duration: pp.duration }).loopStart?.[j] ?? 0; } catch { return 0; } };
// (2026-12-01) A scene's own background element shows only when it's one of the video's or its project's ready ones
// (Components → BG Elements) or one of its template's: the same action and picture.
const elementOk = (r, t, e) => [...(reelProject(r)?.elements || []), ...(r.elements || []), ...(t?.elements || [])].some((x) => x.element === e.element && (x.image || "") === (e.image || ""));
function sceneParts(r, c, settingsNow = null, opts = {}) {
  const t = tplOf(c.template_effective);
  if (!t) return null;
  const ov = c.overrides || {};
  const slots = { ...t.slots, ...ov };
  const settings = { ...(settingsNow || { ...Object.fromEntries(TPL_SLOTS.map((k) => [k, { ...(ov[k] ? {} : t.settings?.[k] || {}), ...(c.template_settings?.[k] || {}) }])), ...(c.cast || t.cast ? { cast: castWithLayers(c.cast, t.cast) } : {}), ...((c.sfx ?? t.sfx)?.length ? { sfx: c.sfx ?? t.sfx } : {}), ...((c.elements ?? t.elements)?.length ? { elements: c.elements ? c.elements.filter((e) => elementOk(r, t, e)) : t.elements } : {}) }), ...sceneAddOnSettings(r, c) };   // (2026-12-13) and what add-ons add (smart overlays)
  const all = [...(reelProject(r)?.images || []), ...(r.images || [])];
  const refs = (c.image_refs || []).map((id) => all.find((x) => x.id === id)).filter(Boolean);
  const bc = c.bg?.same ? bgClipOf(r, c) || c : c, bown = bc.images || {}, bbg = bc.bg?.same ? {} : bc.bg || {};   // where its background comes from
  const own = c.images || {}, img = (id) => picOf(r, id);
  // a card (or an older Catalog id) as the variant the scene picks (2026-12-03); its Movements and tags by its address
  const reg = (x) => { if (x?.url && x.moves) URL_MOVES[x.url] = x.moves; if (x?.url && x.tags) URL_TAGS[x.url] = x.tags; if (x?.url && x.model) URL_MODEL[x.url] = x.model; return x?.url || ""; };
  const varSel = (key) => (key === "place" ? bown : own).variants?.[key] || null;
  const useOf = (id, key) => varSel(key)?.use || carriedVariant(r, c, id);   // its own pick, else as the scene before ended it (2026-12-03)
  const imgUrl = (id, key) => reg(slotPicOf(r, id, key ? useOf(id, key) : ""));
  const switchList = (id, key) => {   // its own changes and the whole scene's (by name: only a picture with that variant changes)
    const im = img(id)?.image;
    return [...(varSel(key)?.switch || []).map((w, k) => ({ ...w, ev: `${key}.${k}` })),
      ...(own.variants?.all?.switch || []).map((w, k) => ({ ...w, to: variantByName(im, w.to)?.id, ev: `all.${k}` })).filter((w) => w.to)];
  };
  const switchesOf = (id, key) => switchList(id, key).map((w) => ({ u: reg(slotPicOf(r, id, w.to)), when: w.when, offset: w.offset, style: w.style, duration: w.duration, ev: w.ev })).filter((w) => w.u);
  const viewsOf = (id) => { const im = img(id)?.image, vs = variantsOf(im).slice(1), by = (re) => vs.find((v) => re.test(v.name || ""));   // (2026-12-09) its “side…” and “back…” variants
    const sd = by(/^side\b|\bside view\b|\bside$/i), bk = by(/^back\b|\bback view\b|\bback$/i), o = {};
    if (sd) o.side = reg(slotPicOf(r, id, sd.id)); if (bk) o.back = reg(slotPicOf(r, id, bk.id));
    return o.side || o.back ? o : null; };
  const gen = (id) => !!img(id)?.card?.gen;   // a card generated at Compile (first): not missing
  const places = bown.place && img(bown.place) ? [{ name: img(bown.place)?.name || "its place", url: imgUrl(bown.place, "place"), gen: gen(bown.place) }] : bown.place ? [] : bc !== c ? [] : refs.filter((x) => x.kind === "place").map((x) => ({ name: x.name, url: storyPic(x) }));
  const drawnOf = (id) => img(id)?.image?.drawn_facing || "";   // which way its picture is drawn looking (2026-12-03)
  const people = (own.characters || []).length ? own.characters.map((id, k) => img(id) ? { name: img(id).name || "a character", url: imgUrl(id, `characters.${k}`), gen: gen(id), sw: switchesOf(id, `characters.${k}`), drawn: drawnOf(id), views: viewsOf(id) } : { name: "", url: "", hidden: true })   // (not the video's or project's: not shown)
    : refs.filter((x) => x.kind === "character").map((x) => ({ name: x.name, url: storyPic(x) }));
  const ownThings = (own.things || []).map((id, k) => ({ u: imgUrl(id, `things.${k}`), m: own.morphs?.[`things.${k}`], sw: switchesOf(id, `things.${k}`), drawn: drawnOf(id) })).filter((x) => x.u);
  const things = ownThings.length ? ownThings.map((x) => x.u) : refs.filter((x) => x.kind === "thing").map(storyPic).filter(Boolean).slice(0, 3);
  const stage3d = bown.place && !bbg.video && addOn("3d-player")?.backdrop ? slotPicOf(r, bown.place, useOf(bown.place, "place"))?.scene3d : null;   // (2026-12-26) its picture is a 3D scene: it plays behind the scene
  const bgv = vidRefOf(r, bbg.video)?.video, bgVideo = bgv ? { url: vidUrl(bgv) + (bbg.start ? `#t=${+Number(bbg.start).toFixed(2)}` : "") } : null;   // its BG tab: a video, or motion over the picture
  const morphs = { place: bown.place || bgVideo ? bown.morphs?.place : null, chars: (own.characters || []).length ? own.characters.map((_, k) => own.morphs?.[`characters.${k}`] || null) : [], things: ownThings.map((x) => x.m || null) };
  const duration = sceneSecs(c);
  // (2026-12-03) the moments a picture changes to another variant, lined up with chars / things as drawn
  const chosenPeople = ((own.characters || []).length ? people.slice(0, Math.max(0, own.characters.length)) : []).filter((x) => x.url);
  const viewChars = chosenPeople.map((x) => x.views || null);   // (2026-12-09) side and back variants, for a coin turn
  const switchChars = chosenPeople.map((x) => x.sw || []), switchThings = ownThings.length ? ownThings.map((x) => x.sw || []) : [];
  const switchPlace = bown.place && img(bown.place) && !bgVideo ? switchesOf(bown.place, "place") : [];
  // (2026-12-03) the place's variants over the scene by id (background elements tied to one show only then)
  const plImg = bown.place ? img(bown.place) : null, plIm = plImg?.image, plSel = varSel("place");
  const placeVar = plIm && (plIm.variants || []).length && !bgVideo ? { base: plSel?.use || carriedVariant(r, c, bown.place) || plImg.card?.variant || plIm.variant_id || "default", sw: switchList(bown.place, "place").map((w) => ({ to: w.to, when: w.when, offset: w.offset, style: w.style, duration: w.duration })), names: Object.fromEntries(variantsOf(plIm).map((v) => [v.name.toLowerCase(), v.id])) } : null;
  const switchUrls = [...switchChars.flat(), ...switchThings.flat()].map((w) => w.u);
  const hasSwitch = switchUrls.length || switchPlace.length;
  let keepBgIn = 0;   // kept from the scene before: its background's movement goes on from where those scenes left it
  if (bc !== c) for (let x = sceneAt(r, c, -1), n = 0; x && n < 60; x = x.id === bc.id ? null : sceneAt(r, x, -1), n++) keepBgIn += sceneSecs(x);
  const bgWords = stage3d ? bgRunWords(r, c, bc) : null;
  const stageMarks = stage3d ? bgRunMarks(r, c, bc) : null;   // (2026-12-30) the marks it is timed by
  const nx = sceneAt(r, c, 1), keepBgOut = !!nx?.bg?.same;   // the next scene keeps this background: the transition leaves it in place
  const carry = opts.noCarry ? [] : carryInto(r, c);   // characters going on from the scene before
  const elCarry = opts.noCarry ? [] : elCarryInto(r, c);   // … and background elements
  const need = !ov.layout && Number.isFinite(t.needs?.characters) ? t.needs.characters : blockOf(slots.layout)?.needs?.characters ?? 0;   // the template's What it needs (the owner may set it)
  const missing = [...(!bgVideo && !(bbg.video && vidRefOf(r, bbg.video)?.card?.gen) && places.length && !places.some((x) => x.url || x.gen) ? [`a picture of ${places[0].name}`] : []), ...people.slice(0, need).filter((x) => !x.url && !x.gen && !x.hidden).map((x) => `a picture of ${x.name}`)];
  // a template that places the watermarks: the video's own are drawn into this scene (Build then doesn't stamp them again)
  const wl = settings.cast?.layers?.watermark, marks = wl && Object.keys(wl).length && watermarks() ? watermarks().scene(brandOf(reelProject(r), r, c), wl, r.format || "vertical") : null;
  return { slots, settings, duration, missing,
    content: { ...(marks ? { marks } : {}), subtitles: r.setup?.subtitles !== false, ...(c.caption_text ? { captionText: c.caption_text } : {}), place: places.map((x) => x.url).find(Boolean) || "", ...(stage3d ? { stage3d } : {}), ...(bgWords ? { bgWords } : {}), ...(stageMarks ? { stageMarks } : {}), ...(bgVideo ? { bgVideo } : { motion: Array.isArray(bbg.motion) || typeof bbg.motion === "string" ? bbg.motion : tplOf(bc.template_effective)?.bg_motion || [] }), ...(keepBgIn ? { keepBgIn } : {}), ...(keepBgOut ? { keepBgOut } : {}), ...(carry.some(Boolean) ? { carry } : {}), ...(elCarry.some(Boolean) ? { elCarry } : {}), chars: ((own.characters || []).length ? people.slice(0, Math.max(need, own.characters.length)) : people.slice(0, need)).map((x) => x.url).filter(Boolean), ...((own.characters || []).length > need ? { moreChars: true } : {}), layers: own.layers || {}, things, morphs, ...(viewChars.some(Boolean) ? { viewChars } : {}), ...(hasSwitch ? { switchChars, switchThings, switchPlace, switchUrls: [...switchUrls, ...switchPlace.map((w) => w.u)] } : {}), ...(placeVar ? { placeVar } : {}), charDrawn: ((own.characters || []).length ? people.slice(0, Math.max(need, own.characters.length)) : people.slice(0, need)).filter((x) => x.url).map((x) => x.drawn || ""), thingDrawn: ownThings.map((x) => x.drawn || ""), ownThings: (own.things || []).length ? things.length : 0, thingSizes: own.thing_sizes || [], text: c.on_screen_text || "", narration: c.narration || "",
      ...(c.voice?.words?.length ? { words: c.voice.words.map((w) => ({ ...w, start: w.start + 0.15, end: w.end + 0.15 })) } : {}),
      ...(c.time_marks && Object.keys(c.time_marks).length ? { timeMarks: c.time_marks } : {}),   // (2026-12-30) its named marks: moments like words (time-marks.js)
      ...((c.voice_more || []).length ? { voiceMore: c.voice_more, voiceEnd: c.voice?.duration ? c.voice.duration + 0.15 : 0 } : {}) } };
}
