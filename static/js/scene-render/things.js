// things: the scene's props and objects, placed by the Things block: small in the corners, one big in the centre
// (behind the characters), beside the character, or a row by the text. Sizes are % of the frame's width.
// Once in, a thing keeps moving (Moves: auto gives each thing a different gentle one), and a thing drawn as an SVG with
// named parts (ps-tail, ps-wing-l, ps-eyes…, see THING_PARTS) moves those parts too: a tail wags, wings flap.
function sceneThings(ctx) {
  const { content, settings, th, num } = ctx;
  // Spread evenly shows up to 10; another Things block shows its 1 to 3, but a scene that picked more of its own
  // than that has them all spread out instead (as best they fit: smaller, and left out only when there's no room)
  const fixedN = Math.max(1, Math.min(3, num("things", "count", th.motion === "row" ? 3 : th.motion === "corners" ? 2 : 1)));
  const ownN = (content.ownThings ?? 0);
  const spread = th.motion === "spread" || (th.motion !== "none" && ownN > fixedN);
  const thMax = Number.isFinite(settings.cast?.things?.count) ? settings.cast.things.count : Number.isFinite(settings.cast?.things?.max) ? settings.cast.things.max : MAX_THINGS;   // the template's things: how many
  const thPics = th.motion === "none" ? [] : (content.things || []).slice(0, thMax).slice(0, spread ? Math.min(MAX_THINGS, Math.max(th.motion === "spread" ? num("things", "count", 5) : 0, ownN, 1)) : fixedN);
  const many = thPics.length > 5;   // more than 5: they may be smaller than usual
  const tw = num("things", "size", 20), ts = num("things", "support", 24), H = 9 / 16;   // a width in cqw is this much of the frame's height (9:16)
  const ownSize = (i) => Math.min(200, Math.max(50, Number(content.thingSizes?.[i]) || 100)) / 100;   // sceneThingBox applies it again
  const pl = { spread, thPics, many, tw, ts, H, ownSize };
  pl.spots = spread ? spreadPlaces({ ...pl, bt: ctx.bt, cap: ctx.cap, content, num, val: ctx.val, fontCss: ctx.fontCss, textAt: ctx.textAt, said: ctx.said.filter((w) => !w.mute), xs: ctx.xs, n: ctx.n, size: ctx.size }) : [];
  const thBoxes = thPics.map((u, i) => {
    const it0 = settings.cast?.things?.items?.[i] || {}, l0 = content.layers?.[`things.${i}`] || {}, ox = Number.isFinite(l0.x) ? l0.x : it0.x, oy = Number.isFinite(l0.y) ? l0.y : it0.y;
    if (Number.isFinite(ox) && Number.isFinite(oy)) return sceneThingBox(ctx, u, i, Number.isFinite(it0.size) ? it0.size : tw, ox, oy, false);   // placed by hand: always drawn, where it was put
    const b0 = sceneThingAt(ctx, pl, u, i);
    if (b0 || !content.showAll) return b0;
    const lo = sceneThingBox(ctx, u, i, Math.min(tw, 14), thPics.length > 1 ? 12 + 76 * i / (thPics.length - 1) : 50, 88, false);   // the Layers view: one with no room shown faded at the bottom, to drag into place
    return { ...lo, html: lo.html.replace('class="th ', 'class="th lo ') };
  });
  return { thingBack: thBoxes.filter((x) => x?.behind).map((x) => x.html).join(""), thingHtml: thBoxes.filter((x) => x && !x.behind).map((x) => x.html).join("") };
}
// Where a thing goes by its Things block (not placed by hand): spread out, the hero with others beside it, beside the
// character, a row by the text, or the corners. null: no room for it.
function sceneThingAt(ctx, pl, u, i) {
  const { th, val, textAt, n, size, xs } = ctx, { thPics, tw, ts, H, ownSize } = pl;
  if (pl.spread) { const p0 = pl.spots[i]; return p0 ? sceneThingBox(ctx, u, i, p0.w, p0.x, p0.y, false) : null; }
  if (th.motion === "hero") {
    const at = val("things", "at") || "auto";
    let hw = tw, hy = at === "top" ? 30 : at === "bottom" ? 64 : at === "middle" ? 50 : textAt === "middle" ? 26 : textAt === "bottom" ? 40 : 52;
    if (at === "auto" && n) {   // with characters: in the gap between the text and their heads, made smaller to fit
      const top = textAt === "top" ? 24 : 6, bottom = 100 - 3 - size + 8;
      hw = Math.max(12, Math.min(tw, (bottom - top) / H)); hy = (top + bottom) / 2;
    }
    if (i === 0) return sceneThingBox(ctx, u, 0, hw, 50, hy, true);
    // the others beside the hero, clear of its drawing (measured), made smaller until they fit beside it; with no
    // room at its sides, under it
    const hd = thingDrawn(thPics[0]), heroHalf = hw * ownSize(0) * hd[0] / 2, sd = thingDrawn(u), side = i === 1 ? -1 : 1, gap = 3;
    let sw = Math.min(ts, hw) * ownSize(i);
    const room = 50 - 2 - heroHalf - gap;   // from the hero's edge to the frame's edge (2% margin)
    if (sw * sd[0] > room) sw = room / sd[0];
    if (sw >= 8) return sceneThingBox(ctx, u, i, sw / ownSize(i), 50 + side * (heroHalf + gap + sw * sd[0] / 2), hy + hw * H * 0.12, false);
    sw = Math.min(ts, hw) * ownSize(i);
    const heroBottom = hy + hw * ownSize(0) * H * hd[1] / 2, y = Math.min(100 - 4 - sw * H * sd[1] / 2, heroBottom + gap + sw * H * sd[1] / 2);
    return sceneThingBox(ctx, u, i, sw / ownSize(i), clampThingX(50 + side * (sw * sd[0] / 2 + gap), sw * sd[0]), y, false);
  }
  if (th.motion === "beside") {
    const open = n === 1 && xs[0] < 50 ? 1 : n === 1 && xs[0] > 50 ? -1 : 1;   // the side away from the character
    const w = i ? ts : tw, side = i ? -open : open, cx = n === 2 ? 50 : (xs[0] ?? 50) + side * 30, cy = n ? 100 - 3 - size * 0.55 : 55;
    return sceneThingBox(ctx, u, i, w, clampThingX(cx + side * w * 0.15, w), n === 2 ? 100 - 3 - size - w * H / 2 + 4 : cy, false);
  }
  if (th.motion === "row") {
    const k = thPics.length, gap = 4, x = 50 + (i - (k - 1) / 2) * (tw + gap);
    const y = textAt === "bottom" ? 52 : textAt === "middle" ? 64 : textAt === "right" ? 70 : 34;
    return sceneThingBox(ctx, u, i, tw, clampThingX(x, tw), y, false);
  }
  const x = i === 1 ? 100 - 5 - tw / 2 : i === 2 ? 100 - 5 - tw / 2 : 5 + tw / 2;   // corners: low left, low right, high right
  return sceneThingBox(ctx, u, i, tw, x, i === 2 ? 30 : 80 - tw * H / 2, false);
}
function clampThingX(x, w) { return Math.min(100 - w / 2 - 2, Math.max(w / 2 + 2, x)); }
// How much of a thing's square box its drawing fills (auto-trim): [width, height] as parts of the box.
function thingDrawn(u) { const f = fitOf(u); if (!f) return [1, 1]; const m = Math.max(f.w * f.ar, f.h); return [f.w * f.ar / m, f.h / m]; }
// One thing drawn at (x, y) w wide, with its own place, size, layers, entrance, move, parts, backing and path.
function sceneThingBox(ctx, u, i, w, x, y, behind) {
  const { settings, content, LY, A, anims, val, num, id, D } = ctx;
  const timed = castTimed(ctx, settings.cast?.things?.items?.[i] || {}), it = timed.o;   // this thing's own place, size, move and entrance (the template's cast)
  if (Number.isFinite(it.x)) x = it.x;
  if (Number.isFinite(it.y)) y = it.y;
  if (Number.isFinite(it.size)) w = it.size;
  w = w * Math.min(200, Math.max(50, Number(content.thingSizes?.[i]) || 100)) / 100 * (Number(settings.cast?.things?.size) || 100) / 100;   // this scene's own size for it, and the template's
  const ly = LY[`things.${i}`] || {}, zt = ctx.zOf(`things.${i}`, behind ? 1 : 60 + i);   // its Layers tab: where it ends up, how big, turned, see-through, in front or behind
  if (ly.hide) return { behind, html: "" };
  if (Number.isFinite(ly.x)) x = ly.x;
  if (Number.isFinite(ly.y)) y = ly.y;
  if (Number.isFinite(ly.size)) w = ly.size;
  const [r0, r1] = ctx.turn(`things.${i}`, "50% 50%");
  const tv = it.settings || {}, enter = tv.enter || val("things", "enter") || "pop", d = timed.enterAt != null ? timed.enterAt : Number.isFinite(it.delay) ? it.delay : num("things", "delay", 0.9) + i * 0.3;
  ctx.phaseEvents(`things.${i}`, it, d, 0.6);   // its moments (for SFX)
  const a = enter === "fade" ? A(`th${i}`, "from{opacity:0}to{opacity:1}", 0.7, d)
    : enter === "slide" ? A(`th${i}`, "from{opacity:0;transform:translateY(35%)}to{opacity:1;transform:none}", 0.7, d, { easing: "cubic-bezier(.2,.8,.3,1)" })
    : A(`th${i}`, "0%{transform:scale(0)}70%{transform:scale(1.12)}100%{transform:scale(1)}", 0.5, d, { easing: "cubic-bezier(.2,.8,.3,1)" });
  const ft = fitOf(u), at = thingFitPlace(ft);
  const f = sceneThingMove(ctx, i, d, it.move, tv), mv = at + thingMoveOrigin(it.move || (val("things", "move") === "auto" ? ["sway", "float", "breathe"][i % 3] : val("things", "move")), ft);
  const rig = typeof u === "object" && u?.svg ? rigSvg(u.svg, `${id}t${i}`, "xMidYMid meet") : null, url = typeof u === "object" ? u?.url : u;
  const moving = partsOverScene(rig?.parts || [], content.switchThings?.[i]);
  if (rig || (moving.length && !URL_MODEL[url])) { const mv0 = movesOf(u), ph = phaseMoves(it, d, 0.7, D, ctx, `things.${i}`); sceneThingParts(ctx, { parts: moving }, i, d, { ...mv0, _pic: u, custom: [...(mv0.custom || []), ...ph], _times: partTimes(ctx, it, `t${i}`) }); hideParts(ctx, `.t${i}`, it.hide); }
  const lt = rig ? "" : lottieOf(url);   // a saved LottieFiles animation: played by lottie-web (its still shows until it starts)
  const plays = tv.plays || val("things", "plays") || "loop";
  const tm = content.morphs?.things?.[i], tf = morphFilter(tm), fl = tf ? `filter:${tf} drop-shadow(0 .4cqh .8cqh rgba(0,0,0,.35));` : "";   // its own morph
  const sw = sceneSwitch(ctx, `t${i}`, content.switchThings?.[i], (u2, k, an) => {   // (2026-12-03) its other variants, at their moments
    const d2 = switchDrawing(ctx, u2, `${id}t${i}v${k}`, "xMidYMid meet");
    return d2.rig ? `<div class="rig${d2.rig.parts.length ? "" : " plain"}" style="position:absolute;inset:0;${mv}${fl}${anims([...f, an])}">${d2.rig.html}</div>` : `<img src="${esc(d2.url)}" alt="" style="position:absolute;inset:0;${mv}${fl}${anims([...f, an])}">`;
  });
  // (2026-12-03) a 3D thing (the 3D player add-on): drawn over its poster, moved by its movements and playing its own animation
  const p3 = (() => {
    const model = !rig && !lt && url && (URL_MODEL[url] || (S.images || []).find((o) => o.model && "/" + o.url === url)?.model), pl = model && addOn("3d-player");
    if (!pl) return "";
    const mv0 = movesOf(u), ph = phaseMoves(it, d, 0.7, D, ctx, `things.${i}`);
    const plan = pl.scene(model, { mv: ph.length ? { ...mv0, custom: [...(mv0.custom || []), ...ph] } : mv0, tags: tagsOfPic(u), said: [], speaks: false, motion: "", x, i, start: d + 0.6, delay: d, enter: 0.6, walk: false, thing: true, look: ctx.LY[`things.${i}`] });
    plan.sounds.forEach(([sfx, at]) => ctx.hear(sfx, at));
    return plan.attrs;
  })();
  const look0 = (rig ? `<div class="rig${rig.parts.length ? "" : " plain"}" style="${mv}${fl}${anims([...f, sw.base])}">${rig.html}</div>`
    : lt ? `<div class="lt" data-lottie="${esc(lt)}" data-plays="${esc(plays)}" data-best="${ft?.best ?? 0.5}"${ft?.seg ? ` data-seg="${ft.seg.join(",")}"` : ""} style="${mv}${fl}${anims([...f, sw.base])}"><img src="${esc(url)}" alt=""></div>` : `<img src="${esc(url)}" alt="" style="${mv}${fl}${anims([...f, sw.base])}"${p3}>`) + sw.extra + sw.flash;
  const look = facesMirror(content.layers?.[`things.${i}`]?.faces ?? it.faces ?? "", content.thingDrawn?.[i] || "") !== !!tm?.flip ? `<div class="fx">${look0}</div>` : look0;   // faces (2026-12-03), and its morph's flip
  // a backing behind it (opt-in): a soft light, or a rounded card, round the drawing itself
  const bk = tv.backing || val("things", "backing") || "none", bc = String(tv.backing_colour || val("things", "backing_colour") || "#ffffff").replace(/[^#0-9a-fA-F]/g, "");   // only a colour (code review 2026-12-02 #2)
  let back = "";
  if (bk !== "none") {
    const m = ft ? Math.max(ft.w * ft.ar, ft.h) : 1, dw = ft ? ft.w * ft.ar / m * 100 : 100, dh = ft ? ft.h / m * 100 : 100;
    const pad = bk === "card" ? 8 : 22, bw = dw + pad * 2, bh = dh + pad * 2;
    back = `<div class="tb" style="left:${(50 - bw / 2).toFixed(1)}%;top:${(50 - bh / 2).toFixed(1)}%;width:${bw.toFixed(1)}%;height:${bh.toFixed(1)}%;${bk === "card"
      ? `background:${bc};opacity:.9;border-radius:12%;box-shadow:0 .6cqh 1.6cqh rgba(0,0,0,.35)` : `background:radial-gradient(closest-side, ${bc}cc, ${bc}55 55%, transparent)`}"></div>`;
  }
  const tm2 = ctx.castMotion(it, `t${i}`, d, (yy) => `top:${Number(yy).toFixed(1)}%`, true);   // its own way in, way out and path
  return { behind, html: `<div class="th t${i}" style="width:${w.toFixed(1)}cqw;left:${x.toFixed(1)}%;top:${y.toFixed(1)}%;${zt}${anims([tm2.skip ? "" : a, ctx.CU("things", "th"), ...tm2.list])}">${r0}${back}${look}${r1}</div>` };
}
function sceneThingMove(ctx, i, d, own = "", tv = {}) {   // a thing's gentle move once it's in (its animations: sway eases in)
  const { A, val, num } = ctx;
  const old = num("things", "bob", 0), m0 = own || val("things", "move") || (old ? "float" : "still"), a = (Number.isFinite(Number(tv.amount)) && tv.amount !== "" && tv.amount != null ? Number(tv.amount) : num("things", "amount", old || 4)) / 4;
  const m = m0 === "auto" ? ["sway", "float", "breathe"][i % 3] : m0, t = d + 0.7, o = { iter: "infinite", fill: "none" }, k = 1 + i * 0.13;   // each thing a little out of step
  if (m === "sway") return [A(`tf${i}`, `0%,100%{rotate:-${(3 * a).toFixed(2)}deg}50%{rotate:${(3 * a).toFixed(2)}deg}`, 2.6 * k, t, o), ...blendAnims(A, `tf${i}`, { at: t, d: 2.6 * k, iter: "infinite", first: { rotate: -3 * a }, last: { rotate: -3 * a } })];
  return [m === "float" ? A(`tf${i}`, `0%,100%{translate:0 0}50%{translate:0 -${(3 * a).toFixed(2)}%}`, 2.2 * k, t, o)
    : m === "wiggle" ? A(`tf${i}`, `0%,36%,100%{rotate:0deg}6%,18%,30%{rotate:${(5 * a).toFixed(2)}deg}12%,24%{rotate:-${(5 * a).toFixed(2)}deg}`, 2.4 * k, t, o)
    : m === "breathe" ? A(`tf${i}`, `0%,100%{scale:1}50%{scale:${(1 + 0.03 * a).toFixed(3)}}`, 2.6 * k, t, o)
    : m === "spin" ? A(`tf${i}`, "from{rotate:0deg}to{rotate:360deg}", 10 / a, t, { ...o, easing: "linear" })
    : m === "tilt" ? A(`tf${i}`, `0%,100%{rotate:0deg}50%{rotate:${(7 * a).toFixed(2)}deg}`, 0.5 * k, t, o)
    : m === "pulse" ? A(`tf${i}`, `0%,40%,100%{scale:1}10%{scale:${(1 + 0.06 * a).toFixed(3)}}20%{scale:1}30%{scale:${(1 + 0.04 * a).toFixed(3)}}`, 1.3 * k, t, o) : ""];
}
function thingMoveOrigin(m, f) {   // around the drawing itself (its foot for sway and wiggle, a back corner for tilt), not the picture's margins
  const ox = (k) => ((f ? f.x + f.w * k : k) * 100).toFixed(1), oy = (k) => ((f ? f.y + f.h * k : k) * 100).toFixed(1);
  return m === "tilt" ? `transform-origin:${ox(0.15)}% ${oy(0.9)}%;` : m === "sway" || m === "wiggle" || m === "auto" ? `transform-origin:${ox(0.5)}% ${oy(0.9)}%;`
    : f ? `transform-origin:${ox(0.5)}% ${oy(0.5)}%;` : "";
}
// Where the picture goes in its square box so its drawing (fit) fills the box, whatever empty margins it has.
function thingFitPlace(f) {
  if (!f) return "";
  const m = Math.max(f.w * f.ar, f.h), W = f.ar / m * 100, H = 100 / m;
  return `position:absolute;width:${W.toFixed(2)}%;height:${H.toFixed(2)}%;left:${(50 - (f.x + f.w / 2) * W).toFixed(2)}%;top:${(50 - (f.y + f.h / 2) * H).toFixed(2)}%;`;
}
function sceneThingParts(ctx, rig, i, d, mv = {}) {   // the named parts of a drawn thing, each with its own small loop (✎ Edit → Movements: idle, moves of its own)
  const { A, anims, said, partCss, S_, hear } = ctx;
  const t = d + 0.6, o = { iter: "infinite", fill: "none" }, k = (1 + i * 0.11) / (Number(mv.moves?.idle?.speed) || 1), PA = {}, P = (part, list) => { if (rig.parts.includes(part) || part === "whole") (PA[part] ||= []).push(...list); };
  if (mv.moves?.idle?.on !== false) Object.entries(THING_PARTS).forEach(([part, [frames, dur, easing]]) => P(part, [A(`tp${part}${i}`, frames, dur * k, t, { ...o, easing: easing || "ease-in-out" }), ...idleBlend(A, `tp${part}${i}`, part, t, dur * k)]));
  const idle = mv.moves?.idle?.on !== false && Object.entries(THING_PARTS).find(([part]) => rig.parts.includes(part));   // its first idle loop times its idle sounds
  if (idle) hear(mv.moves?.idle?.sfx, { start: t, cycle: idle[1][1] * k });
  ownMoves(mv, rig.parts, `t${i}`, t, said, P, A, tagsOfPic(mv._pic), hear);
  (mv._times || []).forEach(([part, a]) => P(part, [a]));
  Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .t${i} ${partSel(part)}{${anims(list)}}`));
}
