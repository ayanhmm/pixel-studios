// ------------------------------------------------------------ A scene as HTML and CSS (what a renderer is given)
// One self-contained piece of HTML that fills its frame (position:absolute; inset:0), with every movement as a CSS
// animation timed from 0 s. Nothing runs scripts, so any renderer can draw frame N the same way every time. The ▶
// previews show this same piece, so a preview is what gets rendered. content: {place, chars: [picture], text,
// narration, words?: [{word, start, end}]} (pictures as addresses; the studio puts them inside when it renders).
// opts: {duration (s), preview (show the sound label)}. Returns {html, duration}.
function sceneDoc(slots, settings = {}, content = {}, opts = {}) {
  if (!opts._ev && castHasMoments(settings)) {   // (2026-12-24) a member timed on a moment (timing.js): drawn until every moment stands still (one may follow another)
    let ev = {};
    for (let k = 0; k < 5; k++) { const now = sceneDoc(slots, settings, content, { ...opts, _ev: ev }).events; if (JSON.stringify(now) === JSON.stringify(ev)) break; ev = now; }
    return sceneDoc(slots, settings, content, { ...opts, _ev: ev });
  }
  // cast actions pinned to moments of members drawn later (or to other actions): drawn once to learn every moment, then again
  if (!opts._ev && ([...(settings.cast?.characters || []), ...(settings.cast?.things?.items || [])].some((o) => (o?.actions || []).length) || JSON.stringify(settings).includes('"variant:') || (content.voiceMore || []).some((x) => x.start && x.start !== "after"))) {   // (or something follows a variant change, 2026-12-03)
    const first = sceneDoc(slots, settings, content, { ...opts, _ev: {} });
    return sceneDoc(slots, settings, content, { ...opts, _ev: first.events });
  }
  const ctx = sceneCtx(slots, settings, content, opts);
  // the parts in the order they are drawn: their @keyframes go into the CSS in this order
  const back = sceneBackground(ctx), charHtml = sceneCharacters(ctx), things = sceneThings(ctx), addHtml = sceneAddOnLayers(ctx), textHtml = sceneBigText(ctx), capHtml = (ctx.frame.off = true, sceneCaptions(ctx)), wmHtml = (ctx.frame.off = false, sceneWatermark(ctx));
  const cam = sceneCamera(ctx), tr = sceneTransition(ctx), sndHtml = sceneSound(ctx);
  // (2026-12-27) a video style's look over the pictures, below the words: {css, cam, over, root}. Before the CSS is
  // written, since the look's own @keyframes go in with the rest.
  const look = sceneAddOnLook(ctx), css = sceneCss(ctx, back.bgm.css);
  const html = sceneHtml(ctx, css + look.css, back, { charHtml, ...things, addHtml, textHtml, capHtml, wmHtml, ...cam, ...tr, sndHtml, look });
  return { html, duration: ctx.D, events: ctx.EV, voices: ctx.voices, loopStart: ctx.loopStart || {}, camMiss: ctx.camMiss || null, moveSfx: ctx.moveSfx.sort((a, b) => a.at - b.at), camEnd: ctx.camEnd || 0, textShown: ctx.textShown || 0, textWords: ctx.textWords || 0, order: ctx.order.sort((a, b) => a.z - b.z), hold: Math.max(0.1, Math.min(tr.tat, ...ctx.exitsAt) - 0.05) };   // hold: the last moment all are in, before anyone leaves and before the transition out   // order: its pictures back to front (the Layers tab)
}
// (2026-12-13, the owner: smart overlays) what add-ons draw in a scene (ADDONS[id].sceneLayer(ctx) → HTML), above its
// things and below its text; one may add moments of its own to ctx.EV (a quiz's answer shown). One going wrong draws
// nothing, so the scene is as it was; without add-ons (or outside the page) it is "".
function sceneAddOnLayers(ctx) {
  const all = typeof ADDONS === "object" && ADDONS ? Object.entries(ADDONS) : [];
  return all.map(([id, a]) => { try { return a?.sceneLayer?.(ctx) || ""; } catch (e) { console.warn(`Add-on ${id}:`, e); return ""; } }).join("");
}
// what every add-on answers (one going wrong answers nothing; outside the page, or with no add-ons, an empty list)
const sceneAddOnsAsk = (fn) => (typeof ADDONS === "object" && ADDONS ? Object.entries(ADDONS) : []).map(([id, a]) => { try { return fn(a); } catch (e) { console.warn(`Add-on ${id}:`, e); return null; } });
// (2026-12-27, video styles) sceneFrames(settings) → pictures a second the scene's movements jump in (10 or 15; 0 or
// nothing = smooth), the first add-on that asks wins; sceneLook(ctx) → a look (SCENE_NO_LOOK's parts), all joined.
// (2026-12-28) content goes with it, so a look made for 3D scenes can stay smooth on a scene without one.
function sceneAddOnFrames(settings, content = {}) { const f = sceneAddOnsAsk((a) => a.sceneFrames?.(settings, content)).find((x) => FRAME_RATES.includes(x)); return f || 0; }
// (2026-12-28, 3D video styles) scene3dLook(settings, content) → a look's plain settings for whatever draws a 3D scene behind
// the scene (small names; numbers, words of up to 40 letters, on/off); the first add-on that answers wins. The add-on
// that answers and the one that draws never use each other's code: this plain object is all that passes between them.
// No add-on, no 3D scene, or nothing plain: null, and the 3D scene is drawn as before.
function sceneAddOn3dLook(settings, content = {}) {
  if (!content?.stage3d) return null;
  for (const x of sceneAddOnsAsk((a) => a.scene3dLook?.(settings, content))) { const p = scenePlainLook(x); if (p) return p; }
  return null;
}
function scenePlainLook(x) {
  if (!x || typeof x !== "object" || Array.isArray(x)) return null;
  const out = {};
  for (const [k, v] of Object.entries(x).slice(0, 30)) {
    if (!/^[a-z][a-z0-9_]{0,23}$/.test(k)) continue;
    if (typeof v === "boolean" || (typeof v === "number" && Number.isFinite(v)) || (typeof v === "string" && v.length <= 40)) out[k] = v;
  }
  return Object.keys(out).length ? out : null;
}
function sceneAddOnLook(ctx) {
  const all = sceneAddOnsAsk((a) => a.sceneLook?.(ctx)).filter((x) => x && typeof x === "object");
  if (!all.length) return SCENE_NO_LOOK;
  const j = (k) => all.map((x) => typeof x[k] === "string" ? x[k] : "").join(k === "root" ? " " : "").trim();
  return { css: j("css"), cam: j("cam"), over: j("over"), root: j("root"), camAnims: all.flatMap((x) => Array.isArray(x.camAnims) ? x.camAnims.filter((a) => typeof a === "string") : []) };
}
// What every part of a scene shares: its length, its id (its @keyframes are named after it, so two scenes on one page
// never mix), its blocks and their settings, where the characters stand, the words and when each is said, its moments
// (EV, for the SFX), the Layers tab (LY) and the lists the parts add to (kf: @keyframes, partCss, exitsAt, order).
// Where n characters stand across the scene (%) when the cast doesn't say: one in the middle (left for "one-left"), two
// either side of the layout's gap, three at 20/50/80, more spread evenly. The cast panel's sliders start here too.
function castXs(n, layoutMotion, gap = 30) {
  return n === 1 ? [layoutMotion === "one-left" ? 28 : 50] : n === 2 ? [50 - gap / 2 - 10, 50 + gap / 2 + 10] : n === 3 ? [20, 50, 80] : Array.from({ length: n }, (_, i) => 8 + 84 * i / (n - 1));
}
function sceneCtx(slots, settings, content, opts) {
  const D = Math.max(1, Number(opts.duration) || PREVIEW_SECS), id = "ps" + Math.random().toString(36).slice(2, 9), S_ = `#${id}`;
  const B = (k) => blockOf(slots[k]) || (k === "things" && blockOf("things-corners")) || { motion: "none", settings: [] };   // a template from before the Things slot: small in the corners
  const val = (k, key) => { const s = (B(k).settings || []).find((x) => x.key === key); return settings[k]?.[key] ?? s?.default; };
  const num = (k, key, d) => { const v = Number(val(k, key)); return Number.isFinite(v) && val(k, key) !== "" && val(k, key) != null ? v : d; };
  const layout = B("layout"), bg = B("background"), ch = B("character"), castC = Array.isArray(settings.cast?.characters) ? settings.cast.characters : [], th = B("things"), bt = B("big_text"), cap = B("captions"), cam = B("camera"), tr = B("transition"), snd = B("sound");
  const n = Math.max(Array.isArray(settings.cast?.characters) ? castC.length : layout.needs?.characters ?? 0, content.moreChars ? (content.chars || []).length : 0), fontCss = (k) => { const f = fontOf(val(k, "font")); return `font-family:'${f.css}';font-weight:${f.weight}`; };
  const textAt = layout.motion === "one-left" ? "right" : val("layout", "text_at") || "top";
  const xs0 = castXs(n, layout.motion, num("layout", "gap", 30));
  const xs = xs0.map((x, i) => Number.isFinite(castC[i]?.x) ? castC[i].x : x);   // the cast's own places
  const size = num("layout", "size", 55) * (n > 3 ? Math.max(0.4, Math.sqrt(3 / n)) : 1);   // more than 3: a little smaller each
  const kf = [];   // @keyframes, named after this scene so two scenes on one page never mix
  // (2026-12-27, video styles) a look may ask for movement in whole frames (sceneAddOnFrames: 10 or 15 a second); the
  // captions are drawn with it off (frame.off), so words stay smooth. No frame rate: every animation as before.
  const frame = { fps: sceneAddOnFrames(settings, content), off: false };
  const A = (name, frames, dur, delay = 0, o = {}) => {
    const nm = `${id}-${name}`;
    if (frame.fps && !frame.off && !o.smooth) {
      const st = frameSteps({ frames, dur, delay, fps: frame.fps, neg: !!o.neg });
      kf.push(`@keyframes ${nm}{${st.frames}}`);
      return `${nm} ${st.dur.toFixed(3)}s ${st.easing} ${st.delay.toFixed(3)}s ${o.iter || 1} ${o.fill || "both"}${o.dir ? " " + o.dir : ""}`;
    }
    kf.push(`@keyframes ${nm}{${frames}}`); return `${nm} ${Math.max(0.01, dur).toFixed(3)}s ${o.easing || "ease-in-out"} ${(o.neg ? delay : Math.max(0, delay)).toFixed(3)}s ${o.iter || 1} ${o.fill || "both"}${o.dir ? " " + o.dir : ""}`;
  };
  const anims = animCss;   // (blend.js: which are added to the others)
  // the words, and when each is said: from a timing model (content.words), else spread evenly over the scene
  const said = content.words?.length ? content.words.map((w) => ({ ...w })) : (() => {
    const vEnd = (content.voiceMore || []).length && content.voiceEnd > 1 ? content.voiceEnd : 0;   // with pieces after it: over the first voice only
    const ws = String(content.narration || "").split(/\s+/).filter(Boolean), s0 = Math.min(0.4, D / 4), s1 = vEnd ? Math.max(s0 + 0.5, vEnd - 0.1) : Math.max(s0 + 0.5, D - 0.6), dt = (s1 - s0) / Math.max(1, ws.length);
    return ws.map((w, i) => ({ word: w, start: s0 + i * dt, end: s0 + (i + 1) * dt }));
  })();
  // (2026-12-08, owner) the scene's voice pieces after the first: each starts after the one before (plus its gap) or at a
  // moment of the scene (plus seconds; known from the first drawing); its words (timed when it was added, or spread over
  // it) join the others, so the captions and the talking mouth follow it. A piece with no text moves the mouth only.
  const voices = [], own = said.slice();   // its moments (a word…) are the first voice's words, as the menus list them
  if ((content.voiceMore || []).length) {
    let end = Number(content.voiceEnd) || (said.length ? said.at(-1).end : 0);
    content.voiceMore.forEach((x) => {
      const off = Number(x.offset) || 0, dur = Math.max(0.1, Number(x.duration) || 0);
      const t0 = !x.start || x.start === "after" ? null : x.start === "start" ? 0 : x.start === "end" ? D : opts._ev?.[x.start];
      const at = Math.max(0, Number.isFinite(t0) ? t0 + off : end + Math.max(0, off));
      const ws = x.words?.length ? x.words.map((w) => ({ ...w, start: w.start + at, end: w.end + at }))
        : x.text ? (() => { const t = String(x.text).split(/\s+/).filter(Boolean), dt = dur / Math.max(1, t.length); return t.map((w, i) => ({ word: w, start: at + i * dt, end: at + (i + 1) * dt })); })()
        : [{ word: "", start: at, end: at + dur, mute: true }];
      said.push(...ws);
      voices.push({ audio: x.audio, at: Math.round(at * 100) / 100 });
      end = at + dur;
    });
  }
  const EV = { start: 0, end: D };   // the scene's moments, in seconds (its SFX are pinned to them)
  if (own.length) { EV["word:first"] = own[0].start; EV["word:last"] = own.at(-1).start; own.forEach((w, n) => { EV[`word:${n}`] = w.start; }); }
  if (content.timeMarks && typeof timeMarkEvents === "function") Object.assign(EV, timeMarkEvents(content.timeMarks));   // (2026-12-30) the scene's named marks (time-marks.js), moments like words
  // a scene's Layers tab: each picture's own place, size, turn, see-through and order (front/back), or hidden
  const LY = {}, lyOf = (o) => Object.fromEntries(["turn", "tilt", "rotate", "opacity", "z"].filter((k) => Number.isFinite(o?.[k])).map((k) => [k, o[k]]));
  castC.forEach((cc, i) => { if (Object.keys(lyOf(cc)).length) LY[`characters.${i}`] = lyOf(cc); });
  (settings.cast?.things?.items || []).forEach((it, i) => { if (Object.keys(lyOf(it)).length) LY[`things.${i}`] = lyOf(it); });
  Object.entries(settings.cast?.layers || {}).forEach(([k, v]) => { if (TPL_LAYERS.includes(k) && v && Object.keys(v).length) LY[k] = { ...v }; });   // a template's text and captions in the order
  Object.entries(content.layers || {}).forEach(([k, v]) => { LY[k] = { ...(LY[k] || {}), ...v }; });   // the scene's own win
  sceneAddOnsAsk((a) => a.layersOf?.(settings)).forEach((x) => Object.entries(x || {}).forEach(([k, v]) => { LY[k] = { ...v, ...(LY[k] || {}) }; }));   // (2026-12-27) an add-on's own layers (smart overlays): their order, or hidden
  const anyZ = Object.values(LY).some((l) => Number.isFinite(l?.z));
  const ctx = { settings, content, opts, D, id, S_, B, val, num, layout, bg, ch, castC, th, bt, cap, cam, tr, snd, n, fontCss, textAt, xs, size, kf, A, frame, anims, said, voices, EV, LY, anyZ,
    order: [], partCss: [],
    exitsAt: [] };   // when cast members start going out (the Layers' still is held before them)
  ctx.castMotion = (...a) => sceneCastMotion(ctx, ...a);
  ctx.CU = (k, name) => sceneCustom(ctx, k, name);
  ctx.moveSfx = [];   // the sounds of pictures' movements ({audio, at, volume?}), timed as each movement is drawn
  ctx.hear = (sfx, o) => sceneMoveSfx(ctx, sfx, o);
  // a moment (an SFX's when) + offset, in seconds, or null: from this drawing, or the first drawing of this scene (a
  // cast member's action can follow a moment of one drawn after it)
  ctx.at = (when, off) => { const t = EV[when] ?? opts._ev?.[when]; return Number.isFinite(t) ? Math.max(0, t + (Number(off) || 0)) : null; };
  ctx.phaseEvents = (key, o, delay, blockEnter) => scenePhaseEvents(ctx, key, o, delay, blockEnter);
  ctx.zOf = (key, dflt) => { const z = Number.isFinite(LY[key]?.z) ? LY[key].z : dflt; ctx.order.push({ key, z }); return anyZ ? `z-index:${Math.round(z * 10)};` : ""; };
  ctx.turn = (key, origin) => { const l = LY[key] || {}, r = Number(l.rotate) || 0, o = Number.isFinite(l.opacity) ? l.opacity : 100;
    return r || o < 100 ? [`<div class="ro" style="position:absolute;inset:0;transform-origin:${origin};${r ? `rotate:${r}deg;` : ""}${o < 100 ? `opacity:${(o / 100).toFixed(2)};` : ""}">`, "</div>"] : ["", ""]; };
  return ctx;
}
// A cast member's own way in, way out and path across the frame (the template's Cast): animations of their own
// properties (translate, scale, rotate, opacity; left with bottom or top for the path), so they add to the block's.
function sceneCastMotion(ctx, o, name, delay, yProp, thing = false) {
  const { A, D, exitsAt } = ctx, out = [];
  // a thing sits centred on its spot by translate (-50% -50%): its ways in and out move from there, not from 0 0
  const T = (frames) => thing ? frames.replace(/translate:(-?[\d.]+)%? (-?[\d.]+)%?/g, (_, a, b) => `translate:${Number(a) - 50}% ${Number(b) - 50}%`) : frames;
  let skip = false;
  if (o.enter?.style && o.enter.style !== "block") { skip = true; if (CAST_ENTER[o.enter.style]) out.push(A(`en${name}`, T(CAST_ENTER[o.enter.style]), Number(o.enter.duration) || 0.7, delay, { easing: EASES[o.enter.ease] || (o.enter.style === "bounce" ? "linear" : "cubic-bezier(.2,.8,.3,1)") })); }
  if (o.exit?.style && CAST_EXIT[o.exit.style]) { const du = Number(o.exit.duration) || 0.6, at = Number(o.exit.at) || 0;
    const arrived = skip && o.enter.style !== "none" ? delay + (Number(o.enter.duration) || 0.7) : 0, from = Math.max(0, D - at - du, Math.min(arrived, D - 0.2));   // (never before it has come in: in a short scene it jumped)
    exitsAt.push(from); out.push(A(`ex${name}`, T(CAST_EXIT[o.exit.style]), du, from, { easing: EASES[o.exit.ease] || "ease-in", fill: "forwards" })); }
  const pts = o.path?.points || [];
  if (pts.length >= 2) {
    const n = pts.length - 1, mode = o.path.mode || "once", du = Number(o.path.duration) || 4, st = o.path.start ?? delay;
    const waits = st > delay + 1;   // (a long wait: seen standing first, then it glides over; else it's on the first point from the start)
    if (waits) out.push(A(`pg${name}`, `to{left:${pts[0].x}%;${yProp(pts[0].y)}}`, 0.3, st - 0.3, { easing: "ease-in-out", fill: "none" }));
    // over and over: one more stretch glides from the last point back to the first (none when they're the same spot)
    const back = mode === "loop" && (pts[n].x !== pts[0].x || pts[n].y !== pts[0].y) ? Math.min(1.5, Math.max(0.4, du / n)) : 0;
    const cycle = du + back, route = back ? [...pts, pts[0]] : pts, until = (k) => k <= n ? k / n * du / cycle * 100 : 100;
    // (2026-12-12) curve "smooth": one curve through its points, at an even pace, from an add-on (the motion effects'
    // motion paths); turn: it turns along the curve. Without that add-on: straight stretches, as before.
    const curve = o.path.curve === "smooth" ? Object.values(ADDONS).find((a) => a.castPath)?.castPath(o.path, route, until, { yUp: !thing, face: !!o.path.face }) : null;
    const timing = { iter: mode === "once" ? 1 : "infinite", fill: mode === "once" ? (waits ? "forwards" : "both") : waits ? "none" : "backwards", dir: mode === "pingpong" ? "alternate" : "" };
    out.push(A(`pa${name}`, curve ? curve.map((p) => `${p.at.toFixed(2)}%{left:${p.x.toFixed(2)}%;${yProp(p.y)}}`).join("") : route.map((p, k) => `${until(k).toFixed(1)}%{left:${p.x}%;${yProp(p.y)}}`).join(""), cycle, st, { easing: curve ? "linear" : EASES[o.path.ease] || "ease-in-out", ...timing }));
    // turned along the curve: added to any turn it has already (its way in, a thing's sway or spin), not instead of it.
    // Back and forth: one time round there and back, turned round for the way back (when it faces the way it goes,
    // its mirroring does that and the tilt is the same both ways).
    if (curve && o.path.turn) {
      const back = mode === "pingpong" && !o.path.face, key = (at, a) => `${at.toFixed(2)}%{rotate:${a.toFixed(1)}deg}`;
      const frames = back ? curve.map((p) => key(p.at / 2, p.angle)).join("") + curve.slice().reverse().map((p) => key(Math.max(50.01, 50 + (100 - p.at) / 2), p.angle + 180)).join("") : curve.map((p) => key(p.at, p.angle)).join("");
      out.push(A(`pt${name}_add`, frames, back ? cycle * 2 : cycle, st, { easing: "linear", ...timing, ...(back ? { dir: "" } : {}) }));
    }
    if (o.path.face) {   // it faces the way it goes: mirrored on each stretch that goes left (keyframe times match the path's)
      let s0 = 1;
      const dirs = route.slice(1).map((p, k) => (s0 = p.x < route[k].x ? -1 : p.x > route[k].x ? 1 : s0));
      const seg = (from, to, sc) => `${from.toFixed(2)}%{scale:${sc} 1}${Math.max(from, to - 0.01).toFixed(2)}%{scale:${sc} 1}`;
      const frames = mode === "pingpong" ? dirs.map((sc, k) => seg(50 * k / n, 50 * (k + 1) / n, sc)).join("") + dirs.map((sc, k) => seg(50 + 50 * (n - k - 1) / n, 50 + 50 * (n - k) / n, -sc)).reverse().join("")
        : dirs.map((sc, k) => seg(until(k), until(k + 1), sc)).join("");
      out.push(A(`fa${name}`, frames, mode === "pingpong" ? du * 2 : cycle, st, { easing: "linear", iter: mode === "once" ? 1 : "infinite", fill: mode === "once" ? "forwards" : "none" }));
    }
  }
  return { list: out, skip };
}
function sceneCustom(ctx, k, name) {   // a block's movement of its own (a block you made): its keyframes on its layer
  const { B, D, A } = ctx, c = B(k).custom;
  if (!c?.keyframes) return "";
  const dur = Number(c.duration) || 1, at = c.at === "end" || (k === "transition" && c.at !== "start") ? Math.max(0, D - dur) : Number(c.delay) || 0;
  return A(`cu${name}`, c.keyframes, dur, at, { easing: c.easing || "ease-in-out", iter: c.loop ? "infinite" : 1, fill: c.loop ? "none" : "both" });
}
// A movement's sounds (✎ Edit → Movements → 🔊 Sounds: [{audio, when: start | each | end, every?, offset?, volume?}]),
// timed from how the movement is drawn: it starts at o.start and repeats every o.cycle s, o.iter times (or all through
// the scene); or at given moments (o.times: talking, on each word). At most MOVE_SFX_SCENE in a scene (each one is mixed
// into the video on its own).
const MOVE_SFX_MAX = 4, MOVE_SFX_SCENE = 36, MOVE_SFX_WHEN = [["start", "When it starts"], ["each", "Each time it repeats"], ["end", "When it ends"]];
function sceneMoveSfx(ctx, sfx, o) {
  const { D } = ctx;
  if (!(sfx || []).length) return;
  const cycle = Math.max(0.05, Number(o.cycle) || 1), n = o.times ? o.times.length : Number.isFinite(o.iter) ? o.iter : Math.ceil((D - o.start) / cycle);
  const reps = o.times || Array.from({ length: Math.max(0, Math.min(200, n)) }, (_, k) => o.start + k * cycle);
  const end = o.end ?? (o.times ? null : Number.isFinite(o.iter) ? o.start + o.iter * cycle : null);
  sfx.forEach((x) => {
    if (!x?.audio || !reps.length) return;
    const every = Math.min(20, Math.max(1, Math.round(Number(x.every) || 1))), off = Number(x.offset) || 0;
    const at = x.when === "each" ? reps.filter((_, k) => k % every === 0) : x.when === "end" ? (end != null ? [end] : []) : [reps[0]];
    at.forEach((t) => { const a = Math.round((t + off) * 100) / 100; if (a >= 0 && a <= D && ctx.moveSfx.length < MOVE_SFX_SCENE) ctx.moveSfx.push({ audio: x.audio, at: a, ...(x.volume != null ? { volume: x.volume } : {}) }); });
  });
}
function scenePhaseEvents(ctx, key, o, delay, blockEnter) {   // a cast member's moments: comes in, is in, goes out, moves across
  const { EV, D } = ctx;
  EV[`enter:${key}`] = delay;
  EV[`in:${key}`] = delay + (o.enter?.style && o.enter.style !== "block" ? (o.enter.style === "none" ? 0 : Number(o.enter.duration) || 0.7) : blockEnter);
  if (o.exit?.style) EV[`exit:${key}`] = Math.max(0, D - (Number(o.exit.at) || 0) - (Number(o.exit.duration) || 0.6));
  if ((o.path?.points || []).length >= 2) { const st = o.path.start ?? delay; EV[`path:${key}`] = st; if ((o.path.mode || "once") === "once") EV[`pathend:${key}`] = st + (Number(o.path.duration) || 4); }
}
