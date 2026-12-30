// background: a picture of the place (or the block's own picture or colours)
// (2026-12-17, owner) The "Blurred behind" block's blur is what its setting says: px on a frame 1080 px wide (so the same
// share of the width on any frame). It was drawn as blur/3 % of the frame's height, 6.4 times what the setting said on a
// vertical video (8 px showed as 51 px) and 3.6 times on a landscape one. Its default is 8 px and darken 25 %, as the block says.
const BG_BLUR = { blur: 8, dim: 25 };
const bgBlurFilter = (num) => `blur(${+(num("background", "blur", BG_BLUR.blur) / 10.8).toFixed(3)}cqw) brightness(${1 - num("background", "dim", BG_BLUR.dim) / 100})`;
/** (2026-12-26) The words a 3D scene behind this one goes by, on its own clock: this scene's, further on by what it has already played (a background
 *  kept from the scene before), between those of the other scenes it plays through (content.bgWords, editors/morphs.js). */
const runWords = (said, { keepBgIn, bgWords }) => {
  const on = Number(keepBgIn) || 0, own = on ? said.map((w) => ({ ...w, start: w.start + on, end: w.end + on })) : said;
  return bgWords ? [...bgWords.before, ...own, ...bgWords.after] : own;
};
/** (2026-12-26) What is 3D in a drawn scene (root, on the page) as it is t seconds in, as still pictures: for a cover. Without the 3D player its flat pictures stay. */
const still3d = async (root, t) => { await addOn("3d-player")?.still?.(root, t); };
function sceneBackground(ctx) {
  const { content, opts, bg, val, num, A, D, id } = ctx;
  const libPic = imageOf(val("background", "picture"));
  const bgVid = !libPic && bg.motion !== "colour" ? content.bgVideo : null;   // a video behind the scene (its BG tab), with the block's blur and the morph
  const place = libPic ? "/" + libPic.url : content.place || "";
  // (2026-12-01) a place drawn with moving parts (a scene's elements: birds, window lights): drawn as its SVG, so they move
  const placeSvg = !bgVid && bg.motion !== "colour" && place ? svgChar(place) : null;
  const placeRig = typeof placeSvg === "object" && placeSvg?.svg && /id\s*=\s*["']ps-/.test(placeSvg.svg) ? scenePlaceRig(ctx, placeSvg.svg, movesOf(place)) : null;
  const bgLook = bgVid ? (() => {
      const pm = content.morphs?.place, fl = [bg.motion === "blur" ? bgBlurFilter(num) : "", morphFilter(pm, false)].filter(Boolean).join(" ");
      return `background:#000;${fl ? `filter:${fl}` : ""}`;
    })()
    : bg.motion === "colour" ? `background:linear-gradient(160deg, ${val("background", "colour")}, ${val("background", "colour2")})`
    : place ? (() => {   // the place, with its own morph (focus point, filters) on top of the block's blur
      const pm = libPic ? null : content.morphs?.place, fx = pm?.focus_x ?? 50, fy = pm?.focus_y ?? 50;
      const fl = [bg.motion === "blur" ? bgBlurFilter(num) : "", morphFilter(pm, false)].filter(Boolean).join(" ");
      return `${placeRig ? "background:#0b0c0e;" : `background:url('${String(place).replace(/'/g, "%27")}') ${fx}% ${fy}%/cover;`}${fl ? `filter:${fl}` : ""}`;
    })()
    : "background:radial-gradient(120% 80% at 50% 20%, #2a2f45, #0b0c10)";
  const placeMorph = (place || bgVid) && bg.motion !== "colour" && !libPic ? content.morphs?.place : null;
  const bgVidHtml = bgVid ? `<video class="bgv" data-start="0" data-duration="${D}" muted playsinline ${opts.preview ? "autoplay loop" : ""} src="${esc(bgVid.url)}" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:${placeMorph?.focus_x ?? 50}% ${placeMorph?.focus_y ?? 50}%"></video>` : "";
  const over = !bgVid && place && bg.motion !== "colour" && !libPic ? motionList(content.motion ?? ctx.settings.bg_motion) : [];   // the scene's own, else its template's (2026-12-02)   // subtle motion over a picture (several at once), and a parallax drift
  const bgm = bgMotionHtml(over, id, D);
  const pxBg = over.includes("parallax") && !content.stage3d ? A("px", "from{transform:scale(1.12) translate(-2.6%,-1%)}to{transform:scale(1.12) translate(2.6%,1%)}", D, 0, { easing: "ease-in-out" }) : "";
  const pxFg = over.includes("parallax") ? A("pxf", "from{transform:translateX(.8%)}to{transform:translateX(-.8%)}", D, 0, { easing: "ease-in-out" }) : "";
  // (2026-12-28) a video style made for 3D scenes: its plain settings go to what draws the 3D scene (context.js); none, nothing added
  const stageLook = (c) => { const look = sceneAddOn3dLook(c.settings, c.content); return look ? { look } : {}; };
  // (2026-12-26) a 3D scene: it plays over its picture, with its own camera, so the block's zoom, pan or drift stay off it
  const stage = content.stage3d && !bgVid && !libPic && bg.motion !== "colour" ? addOn("3d-player")?.backdrop?.(content.stage3d, { said: runWords(ctx.said, content), from: Number(content.keepBgIn) || 0, ...(content.stageMarks ? { marks: content.stageMarks } : {}), ...stageLook(ctx) }) || "" : "";
  // (2026-12-28) its sounds (steps, things and effects; only a scene whose sounds are on), with the scene's other timed sounds and under the same limit
  if (stage) for (const x of addOn("3d-player")?.sounds?.(content.stage3d, { said: runWords(ctx.said, content), from: Number(content.keepBgIn) || 0, D: ctx.D, ...(content.stageMarks ? { marks: content.stageMarks } : {}) }) || []) if (ctx.moveSfx.length < MOVE_SFX_SCENE) ctx.moveSfx.push(x);
  const goOn = -(Number(content.keepBgIn) || 0);   // the scene before's background goes on from where it was
  const bgAnim = stage ? "" : bg.motion === "zoom" ? A("bg", `from{transform:scale(${num("background", "from", 100) / 100})}to{transform:scale(${num("background", "to", 112) / 100})}`, num("background", "duration", 6), goOn, { neg: true })
    : bg.motion === "pan" ? (() => { const d = (val("background", "direction") === "right" ? 1 : -1) * num("background", "distance", 10); return A("bg", `from{transform:scale(1.25) translateX(${-d / 2}%)}to{transform:scale(1.25) translateX(${d / 2}%)}`, num("background", "duration", 6), goOn, { neg: true }); })() : "";
  const bgCu = ctx.CU("background", "bg");   // its own movement: made here, before the CSS collects the keyframes (made in sceneHtml it had none)
  const swPl = !bgVid && !libPic && place && bg.motion !== "colour" ? sceneSwitch(ctx, "pl", content.switchPlace, (u, k, an) => {   // (2026-12-03) the place's other variants, at their moments
    const pm = content.morphs?.place, sv = svgChar(u);
    if (typeof sv === "object" && sv?.svg && /id\s*=\s*["']ps-/.test(sv.svg)) {   // one with moving parts moves (its own movements, else the picture's)
      const rg = scenePlaceRig(ctx, sv.svg, movesOf(u), `plv${k}`);
      return `<div class="plv${k}" style="position:absolute;inset:0;background:#0b0c0e;animation:${an}">${rg.html}</div>`;
    }
    return `<div class="bgsw" style="position:absolute;inset:0;background:url('${String(u).replace(/'/g, "%27")}') ${pm?.focus_x ?? 50}% ${pm?.focus_y ?? 50}%/cover;animation:${an}"></div>`;
  }) : null;
  const swPlace = swPl ? swPl.extra + swPl.flash.replace("inset:-15%", "inset:0").replace("closest-side", "farthest-side") : "";
  ctx.placeSegs = placeSegs(ctx, content.placeVar);   // which variant the place shows when (for elements tied to one)
  const elHtml = sceneElements(ctx, bg.motion === "blur" ? `filter:${bgBlurFilter(num)};` : "");
  return { bgLook, placeMorph, bgVidHtml: bgVidHtml + (placeRig?.html || "") + stage + swPlace, bgm, pxBg, pxFg, bgAnim, bgCu, elHtml };
}
// A place picture with moving parts, as its SVG (covering the frame) with its movements: its elements' own (always) and
// its scene timeline (each from a time, or after another ends, for some seconds or till the end).
function scenePlaceRig(ctx, svgText, mv, scope = "") {   // scope: a switched-to variant's own box (2026-12-03): its parts move by its own movements
  const { id, S_, A, partCss, said } = ctx;
  const rig = rigSvg(svgText, `${id}pl${scope}`, "xMidYMid slice"), PA = {};
  const P = (part, list) => { if (rig.parts.includes(part) || part === "whole") (PA[part] ||= []).push(...list); };
  const custom = mv?.custom || [], tl = custom.filter((c) => c.element && c.from != null), at = [];
  tl.forEach((c, k) => { const len = c.to != null ? c.to - c.from : null; let st0 = c.from;
    if (c.after != null && c.after < k && at[c.after]) { const p = at[c.after]; st0 = p.len != null ? p.s + p.len : p.s; }
    at[k] = { s: st0, len }; });
  const fixed = custom.map((c) => { const k = tl.indexOf(c); return k < 0 ? c : { ...c, from: at[k].s, to: at[k].len != null ? at[k].s + at[k].len : undefined }; });
  ownMoves({ ...(mv || {}), custom: fixed }, rig.parts, `pl${scope}`, 0, said || [], P, A, []);
  if (scope) {
    partCss.push(`${S_} .bg .${scope}>svg{position:absolute;inset:0;width:100%;height:100%;display:block}`);
    Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .bg .${scope} ${part === "whole" ? ">svg" : `.p-${part}`}{${animCss(list)}}`));
    return { html: rig.html };
  }
  partCss.push(`${S_} .bg>svg{position:absolute;inset:0;width:100%;height:100%;display:block}`);
  Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .bg>svg ${part === "whole" ? "" : `.p-${part}`}{${animCss(list)}}`.replace(">svg {", ">svg{")));   // (its own svg only: a switched-to variant's parts have their own)
  return { html: rig.html };
}
const svgPlace = (u) => (u && /\.svg(\?|$)/i.test(u) ? [u] : []);   // a scene's place, loaded before it's drawn for a build (its parts may move)
// Background elements (2026-12-01): things moving in the background so it feels alive (birds flying across, stars
// twinkling, the sun shining…). Each is a BG elements block (the action: Catalog → Ambient motion) with a
// picture and its settings, from the template's Background → Elements (a scene can have its own). Drawn above the
// background and its motion, under its tint, the characters and things; blurred with a blurred background. Copies are
// spread the same way every time (no randomness), so previews and renders match.
const SAMPLE_EL = (() => {   // a sample picture for each action, for previews when an element has none yet
  const svg = (vb, body) => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="${vb}">${body}</svg>`);
  const bird = svg("0 0 40 20", `<path d="M2 12 Q10 2 20 11 Q30 2 38 12 Q30 7 20 15 Q10 7 2 12Z" fill="#2b2b35"/>`);
  return { fly: bird, drift: svg("0 0 60 30", `<g fill="#fff" opacity=".9"><circle cx="18" cy="18" r="10"/><circle cx="30" cy="12" r="12"/><circle cx="43" cy="18" r="9"/><rect x="16" y="18" width="30" height="9" rx="4"/></g>`),
    twinkle: svg("0 0 20 20", `<path d="M10 0 L12.5 7.5 L20 10 L12.5 12.5 L10 20 L7.5 12.5 L0 10 L7.5 7.5Z" fill="#fff6c8"/>`),
    shine: svg("0 0 40 40", `<g fill="#ffd34d"><circle cx="20" cy="20" r="9"/>${Array.from({ length: 8 }, (_, k) => `<rect x="19" y="2" width="2" height="7" rx="1" transform="rotate(${k * 45} 20 20)"/>`).join("")}</g>`),
    fall: svg("0 0 20 20", `<path d="M10 1 C17 5 17 14 10 19 C3 14 3 5 10 1Z" fill="#d9822b"/><path d="M10 3 L10 18" stroke="#8a4b12" stroke-width="1"/>`),
    rise: svg("0 0 20 20", `<circle cx="10" cy="10" r="8" fill="#bfe6ff" fill-opacity=".35" stroke="#e8f6ff" stroke-width="1.2"/><circle cx="7" cy="7" r="2" fill="#fff" opacity=".8"/>`),
    float: svg("0 0 20 30", `<ellipse cx="10" cy="10" rx="8" ry="9.5" fill="#e74c5b"/><path d="M10 19.5 L10 30" stroke="#555" stroke-width=".8"/>`),
    sway: svg("0 0 30 40", `<rect x="13" y="24" width="4" height="16" fill="#6b4a2b"/><circle cx="15" cy="15" r="12" fill="#3f8f45"/>`),
    spin: svg("0 0 30 30", `<g fill="#e9e3d0" stroke="#6b5a3a" stroke-width=".6">${Array.from({ length: 4 }, (_, k) => `<path d="M15 15 L15 2 L20 4Z" transform="rotate(${k * 90} 15 15)"/>`).join("")}</g><circle cx="15" cy="15" r="2" fill="#6b5a3a"/>`),
    flicker: svg("0 0 20 30", `<path d="M10 1 C16 9 18 16 14 24 C12 28 8 28 6 24 C2 16 5 10 10 1Z" fill="#ff9a2e"/><path d="M10 10 C13 15 13 20 11 24 C10 26 9 26 8 24 C7 20 8 15 10 10Z" fill="#ffe27a"/>`) };
})();
const EL_MOTIONS = ["fly", "drift", "twinkle", "shine", "fall", "rise", "float", "sway", "spin", "flicker"];
function sceneElements(ctx, filter = "") {
  const { settings, opts, id, kf, S_, partCss, A } = ctx, els = Array.isArray(settings.elements) ? settings.elements : [];
  if (!els.length) return "";
  const name = (n, frames) => { const nm = `${id}-${n}`; kf.push(`@keyframes ${nm}{${frames}}`); return nm; };
  const runBase = (nm, dur, delay, easing = "ease-in-out", iter = "infinite") => `${nm} ${Math.max(0.05, dur).toFixed(3)}s ${easing} ${delay.toFixed(3)}s ${iter} none`;
  const rndBase = (n, k, j) => { const v = Math.sin(n * 127.1 + k * 311.7 + j * 74.7) * 43758.5453; return v - Math.floor(v); };   // the same "random" every time
  // (2026-12-03, owner) the same card (action and picture) tied to different variants of the place: one goes on as the
  // other when the place changes variant, so it's spread and timed as the first of them (same spots, same moment)
  const twinOf = els.map((e, n) => e.variant ? els.findIndex((f, m) => m < n && f.variant && f.variant !== e.variant && f.element === e.element && (f.image || "") === (e.image || "")) : -1);
  const out = els.map((e, n) => {
    // going on from the scene before (2026-12-01): everything it does is ct seconds further on, spread as it started
    const tw = twinOf[n] >= 0 ? twinOf[n] : n, ec = ctx.content?.elCarry?.[tw], ct = ec?.t || 0, seed = ec?.seed ?? tw;
    const rnd = (_, k, j) => rndBase(seed, k, j), run = (nm, dur, delay, easing, iter) => runBase(nm, dur, delay - ct, easing, iter);
    const b = blockOf(e.element);
    if (!b || b.kind !== "bg_element" || !EL_MOTIONS.includes(b.motion)) return "";
    const im = imageOf(e.image), url = im ? "/" + im.url : opts.preview ? SAMPLE_EL[b.motion] : "";
    if (!url) return "";   // no picture yet: shown with a sample in previews, left out of real scenes
    const v = (key, d) => { const x = e.settings?.[key] ?? (b.settings || []).find((s) => s.key === key)?.default; const num = Number(x); return x == null || x === "" ? d : typeof d === "number" ? (Number.isFinite(num) ? num : d) : x; };
    const m = b.motion, count = Math.max(1, Math.min(40, Math.round(v("count", 1)))), W = v("size", 10), dur = v("duration", 4), amt = v("amount", 0), op = v("opacity", 100) / 100;
    const x0 = v("x_from", 0), x1 = v("x_to", 100), y0 = v("y_from", 0), y1 = v("y_to", 100), rtl = v("direction", "") === "right to left", acw = v("direction", "") === "anticlockwise";
    const mirror = (v("mirror", "as drawn") === "mirrored") !== ((m === "fly" || m === "drift") && rtl);   // flying left: turned to face the way it goes
    const spread = (k, j, lo, hi) => lo + (hi - lo) * (count === 1 ? 0.5 : Math.min(1, Math.max(0, (k + 0.5) / count + (rnd(n, k, j) - 0.5) * 0.6 / count)));   // evenly, a little off
    const kfs = {};   // this element's keyframes, made once and shared by its copies
    const K = (key, frames) => kfs[key] || (kfs[key] = name(`el${n}${key}`, frames));
    // a rigged picture (2026-12-01): drawn as its SVG, so its parts move: its idle loops and its own Movements (✎ Edit →
    // Movements), and the element's moves (movements from the catalog); each copy a little out of step
    const pic = (im?.rig || []).length && /\.svg(\?|$)/i.test(url) ? svgChar(url) : null;
    const rig = typeof pic === "object" && pic?.svg ? rigSvg(pic.svg, `${id}e${n}`, "xMidYMid meet") : null;
    const PA = {};
    if (rig?.parts.length) {
      const mv = movesOf(im ? "/" + im.url : url), P = (part, list) => { if (rig.parts.includes(part) || part === "whole") (PA[part] ||= []).push(...list); };
      if (mv.moves?.idle?.on !== false) { const k = 1 / (Number(mv.moves?.idle?.speed) || 1); Object.entries(THING_PARTS).forEach(([part, [frames, du, easing]]) => P(part, [A(`e${n}tp${part}`, frames, du * k, -ct, { iter: "infinite", fill: "none", easing: easing || "ease-in-out", neg: true })])); }
      P.noEdges = true;   // (its copies are out of step with each other and already under way: only loops, no way in or out)
      const mine = (e.moves || []).filter((m) => movementOf(m.movement)).map((m) => ({ movement: m.movement, speed: m.speed, amount: m.amount, when: "always" }));
      ownMoves({ ...mv, custom: [...(mv.custom || []), ...mine] }, rig.parts, `e${n}`, -ct, [], P, A, tagsOfPic(im ? "/" + im.url : url));
      partCss.push(`${S_} .bges${n} .bgr svg{width:100%;height:auto;display:block;overflow:visible}`);
    }
    // each copy a little out of step: its loops shifted by part of a cycle, on top of their own delay and phase (a window
    // lit on its own timing stays on it; 2026-12-01: the shift used to replace them, so every part ran together)
    const shifted = (list, by) => list.map((a) => { const t = a.split(" "); return t[4] === "infinite" ? [t[0], t[1], t[2], `${(parseFloat(t[3]) - by * parseFloat(t[1])).toFixed(3)}s`, ...t.slice(4)].join(" ") : a; });
    const copies = Array.from({ length: count }, (_, k) => {
      const r = (j) => rnd(n, k, j), w = count > 1 ? W * (0.8 + 0.4 * r(3)) : W;
      let left = spread(k, 1, x0, x1), top = spread((k * 7 + 3) % count, 2, y0, y1), outer = [], spin = [], img = [], origin = "50% 50%";
      if (m === "fly" || m === "drift") {
        left = 0;
        const d = dur * (m === "fly" ? 0.85 + 0.3 * r(4) : 0.9 + 0.2 * r(4)), from = `${(-W * 1.3 - 2).toFixed(1)}cqw 0`, to = `${(100 + W * 1.3 + 2).toFixed(1)}cqw 0`;
        outer.push(run(K("go", `from{translate:${rtl ? to : from}}to{translate:${rtl ? from : to}}`), d, -(m === "drift" ? ((k + r(5) * 0.5) / count) : r(5)) * d, "linear"));
        if (m === "fly" && amt) img.push(run(K("bob", `0%,100%{translate:0 0}50%{translate:0 ${(-amt).toFixed(2)}cqh}`), 1 + 0.6 * r(6), -r(7) * 2));
      } else if (m === "fall" || m === "rise") {
        top = 0;
        const d = dur * (0.8 + 0.4 * r(4)), a = `0 ${(-W * 1.5 - 5).toFixed(1)}cqh`, z = `0 ${(100 + W * 1.5 + 5).toFixed(1)}cqh`;
        outer.push(run(K("go", `from{translate:${m === "fall" ? a : z}}to{translate:${m === "fall" ? z : a}}`), d, -r(5) * d, "linear"));
        if (amt) img.push(run(K("sw", `0%,100%{translate:${(-amt).toFixed(2)}cqw 0}50%{translate:${amt.toFixed(2)}cqw 0}`), 2 + 1.2 * r(6), -r(7) * 3));
        const sp = m === "fall" ? v("spin", 0) : 0;
        if (sp) spin.push(run(K("tn", `from{rotate:0deg}to{rotate:${(k % 2 ? -sp : sp).toFixed(0)}deg}`), d, -r(5) * d, "linear"));
      } else if (m === "twinkle") {
        const d = dur * (0.7 + 0.6 * r(4));
        img.push(run(K("tw", `0%,100%{opacity:1;scale:1}50%{opacity:${(amt / 100).toFixed(2)};scale:.7}`), d, -r(5) * d));
      } else if (m === "shine") {
        const g = String(v("glow", "#ffd76a")).replace(/[^#0-9a-fA-F]/g, "");
        img.push(run(K("sh", `0%,100%{scale:1;filter:drop-shadow(0 0 1.2cqw ${g})}50%{scale:${(1 + amt / 100).toFixed(3)};filter:drop-shadow(0 0 3.5cqw ${g})}`), dur, -r(5) * dur));
        const sp = v("spin", 0);
        if (sp) spin.push(run(K("tn", "from{rotate:0deg}to{rotate:360deg}"), sp, -r(6) * sp, "linear"));
      } else if (m === "float") {
        const d = dur * (0.8 + 0.4 * r(4));
        img.push(run(K("fl", `0%,100%{translate:0 0;rotate:-2deg}50%{translate:0 ${(-amt).toFixed(2)}cqh;rotate:2deg}`), d, -r(5) * d));
      } else if (m === "sway") {
        const d = dur * (0.85 + 0.3 * r(4));
        origin = "50% 100%";
        img.push(run(K("sw", `0%,100%{rotate:${(-amt).toFixed(1)}deg}50%{rotate:${amt.toFixed(1)}deg}`), d, -r(5) * d));
      } else if (m === "spin") {
        spin.push(run(K("tn", `from{rotate:0deg}to{rotate:${acw ? -360 : 360}deg}`), dur, -r(5) * dur, "linear"));
      } else if (m === "flicker") {
        const a = amt / 100, d = dur * (0.8 + 0.4 * r(4));
        origin = "50% 100%";
        img.push(run(K("fk", `0%,100%{opacity:1;scale:1 1}20%{opacity:${a.toFixed(2)};scale:1.03 .95}45%{opacity:1;scale:.97 1.05}70%{opacity:${((a + 1) / 2).toFixed(2)};scale:1.02 .98}`), d, -r(5) * d, "linear"));
      }
      const an = (l) => l.length ? `animation:${l.join(",")};` : "";
      if (rig?.parts.length) {   // its parts' loops, out of step copy by copy
        Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .bges${n} .bgk${k} ${part === "whole" ? ".bgr>svg" : `.p-${part}`}{${animCss(shifted(list, r(9)))}}`));
        return `<div class="bge bgk${k}" style="position:absolute;left:${left.toFixed(2)}%;top:${top.toFixed(2)}%;width:${w.toFixed(2)}cqw;${an(outer)}"><div style="transform:translate(-50%,-50%)${mirror ? " scaleX(-1)" : ""}"><div style="${an(spin)}"><div class="bgr" style="transform-origin:${origin};${an(img)}">${rig.html}</div></div></div></div>`;
      }
      return `<div class="bge" style="position:absolute;left:${left.toFixed(2)}%;top:${top.toFixed(2)}%;width:${w.toFixed(2)}cqw;${an(outer)}"><div style="transform:translate(-50%,-50%)${mirror ? " scaleX(-1)" : ""}"><div style="${an(spin)}"><img src="${esc(url)}" alt="" style="display:block;width:100%;transform-origin:${origin};${an(img)}"></div></div></div>`;
    });
    return `<div class="bges bges${n}" style="position:absolute;inset:0;opacity:${op};pointer-events:none;${elementShown(ctx, `elv${n}`, e.variant, op)}">${copies.join("")}</div>`;
  }).join("");
  return out ? `<div class="bgel" style="position:absolute;inset:0;overflow:hidden;pointer-events:none;${filter}">${out}</div>` : "";
}
// characters: a picture moves as one piece; a rigged SVG character (parts ps-head, ps-eyes, ps-mouth-open, ps-arm-l…)
// also blinks, talks with the words (the first character speaks), nods, waves and walks
// (2026-12-03) A picture that changes variant at moments: the first drawing's opacity animation (shown until the first
// change), and the other drawings (each shown from its moment to the next), stacked on it. make(u, k, anim) → html.
// (2026-12-03) Each change has a style: cut (at once), fade (the two cross over its duration) or flash (a burst of light
// over the cut); its moment is variant:<key>.<k> (or variant:all.<k>) for sounds, the camera and actions to follow.
const varFade = (w) => w?.style === "fade" ? Math.max(0.1, Math.min(5, Number(w.duration) || 0.8)) : 0;
