function varFrames(D, pts) {   // [[t, opacity, fade-to-next?]] → keyframes, held between points unless fading
  const pct = (t) => (Math.max(0, Math.min(D, t)) / D * 100).toFixed(2);
  return pts.map(([t, o, lin]) => `${pct(t)}%{opacity:${o};animation-timing-function:${lin ? "linear" : "step-end"}}`).join("");
}
function sceneSwitch(ctx, name, sw, make) {
  const D = ctx.D, list = (sw || []).map((w) => ({ ...w, t: ctx.at(w.when, w.offset) })).filter((w) => w.t != null && w.t < D).sort((a, b) => a.t - b.t);
  list.forEach((w) => { if (w.ev) ctx.EV[`variant:${w.ev}`] = w.t; });
  if (!list.length) return { base: "", extra: "", flash: "" };
  const seg = (a, b, wIn, wOut, k) => {   // shown from a to b, fading in and out as its changes say
    const fi = Math.min(varFade(wIn), Math.max(0, b - a)), fo = varFade(wOut), pts = [];
    if (a <= 0) pts.push([0, 1]); else { pts.push([0, 0]); if (fi) pts.push([a, 0, true], [a + fi, 1]); else pts.push([a, 1]); }
    if (b < D) { if (fo) pts.push([b, 1, true], [Math.min(D, b + fo), 0]); else pts.push([b, 0]); }
    pts.push([D, b < D ? 0 : 1]);
    return ctx.A(`${name}v${k}`, varFrames(D, pts), D, 0, { easing: "step-end" });
  };
  const flash = list.map((w, k) => {
    if (w.style !== "flash") return "";
    const d = Math.max(0.1, Math.min(5, Number(w.duration) || 0.4));
    return `<div class="vflash" style="position:absolute;inset:-15%;pointer-events:none;z-index:5;background:radial-gradient(closest-side, rgba(255,255,255,.95), rgba(255,255,255,.4) 60%, rgba(255,255,255,0));animation:${ctx.A(`${name}fl${k}`, varFrames(D, [[0, 0], [Math.max(0, w.t - d / 3), 0, true], [w.t, 1, true], [Math.min(D, w.t + d * 2 / 3), 0], [D, 0]]), D, 0, { easing: "step-end" })}"></div>`;
  }).join("");
  return { base: seg(0, list[0].t, null, list[0], 0), extra: list.map((w, k) => make(w.u, k + 1, seg(w.t, list[k + 1]?.t ?? D, w, list[k + 1], k + 1))).join(""), flash };
}
// (2026-12-03) The place's variants over the scene: [{v, from, to}] (null when it has none)
function placeSegs(ctx, pv) {
  if (!pv) return null;
  const D = ctx.D, sw = (pv.sw || []).map((w) => ({ v: w.to, t: ctx.at(w.when, w.offset), fade: varFade(w) })).filter((w) => w.t != null && w.t < D).sort((a, b) => a.t - b.t);
  const out = [];
  let v = pv.base, from = 0, fade = 0;
  sw.forEach((w) => { if (w.t > from) out.push({ v, from, to: w.t, fade }); v = w.v; from = w.t; fade = w.fade; });
  out.push({ v, from, to: D, fade });
  return out;
}
// a background element tied to a variant of the place: shown only while the place shows it ("" = always; "none" = never)
function elementShown(ctx, name, vid, op) {
  const segs = ctx.placeSegs;
  if (!vid) return "";
  vid = ctx.content?.placeVar?.names?.[String(vid).toLowerCase()] || vid;   // by its id, or its name (a video document)
  if (!segs) return "opacity:0;";   // the place has no variants (or isn't shown): it never shows that one
  const on = segs.filter((s) => s.v === vid);
  if (!on.length) return "opacity:0;";
  if (on.length === segs.length) return "";
  const D = ctx.D, pts = [];   // in and out with the place's changes (fading when they fade)
  segs.forEach((s, k) => {
    const o = s.v === vid ? op : 0, before = k ? (segs[k - 1].v === vid ? op : 0) : o;
    if (!k) pts.push([0, o]);
    else if (s.fade && o !== before) pts.push([s.from, before, true], [Math.min(D, s.from + s.fade), o]);
    else pts.push([s.from, o]);
  });
  pts.push([D, segs.at(-1).v === vid ? op : 0]);
  return `animation:${ctx.A(name, varFrames(D, pts), D, 0, { easing: "step-end" })};`;
}
// a switched-to drawing: its SVG (its parts move as the first's, by their classes) when it's been read, else a picture
function switchDrawing(ctx, u, prefix, align) {
  const sv = svgChar(u);
  const rig = typeof sv === "object" && sv?.svg ? rigSvg(sv.svg, prefix, align) : null;
  return { rig, url: typeof sv === "object" ? sv.url : u };
}
// (2026-12-29) The parts to move over the whole scene: the first drawing's, and those only a drawing it changes to has (a
// variant may have fewer parts, so the arm hidden at first moves once it shows). A face the first drawing has keeps its own way.
function partsOverScene(parts, sw) {
  const out = [...parts], face = (p) => /^(mouth|eye|brow)/.exec(p)?.[1], had = new Set(parts.map(face).filter(Boolean));
  (sw || []).forEach((w) => { const sv = svgChar(w.u); if (sv?.svg) for (const [, p] of sv.svg.matchAll(/\sid=["']ps-([\w-]+)["']/g)) if (!out.includes(p) && !had.has(face(p))) out.push(p); });
  return out;
}
function sceneCharacters(ctx) {
  const chars = ctx.xs.map((x, i) => ctx.content.chars?.[i] ? [x, ctx.content.chars[i], i] : null).filter(Boolean);
  return chars.map(([x, pic, i]) => sceneCharacter(ctx, x, pic, i)).join("");
}
function sceneCharacter(ctx, x, pic, i) {
  const { id, A, anims, castC, content, LY, size, val: valOuter, num: numOuter, ch: chBase } = ctx;
  const rig = typeof pic === "object" && pic?.svg ? rigSvg(pic.svg, `${id}c${i}`) : null, url = typeof pic === "object" ? pic?.url : pic;
  const mv = movesOf(pic), on = (a) => mv.moves?.[a]?.on !== false, sp = (a) => Number(mv.moves?.[a]?.speed) || 1, am = (a) => mv.moves?.[a]?.amount ?? 1;   // ✎ Edit → Movements
  const ptags = tagsOfPic(pic), ovr = (a) => mv.moves?.[a]?.steps || wayFor((S.movements || []).find((m) => m.action === a), ptags)?.steps || null;   // its own way of an action, or its kind's
  const cr = content.carry?.[i] || null;   // going on from the scene before: already there, its loops mid-cycle
  const cc0 = castC[i] || {}, timed = castTimed(ctx, cr && cc0.enter?.when ? { ...cc0, enter: undefined } : cc0), cc = timed.o, ch = blockOf(cc.block) || chBase;   // this character's place in the cast: its own move block
  const val = (k, key) => { if (k !== "character") return valOuter(k, key); if (cc.settings?.[key] != null) return cc.settings[key]; const cb = blockOf(cc.block); return cb ? (cb.settings || []).find((x) => x.key === key)?.default : valOuter(k, key); };   // its own settings
  const num = (k, key, d) => { if (k !== "character") return numOuter(k, key, d); const v = Number(val(k, key)); return Number.isFinite(v) && val(k, key) !== "" && val(k, key) != null ? v : d; };
  const walk = !cr && ch.motion === "walk-in", side = walk ? (val("character", "from") === "right" ? 1 : -1) : 0;
  const delay = timed.enterAt ?? num("character", "delay", 0) + (Number(cc.delay) || i * 0.25), enter = walk ? num("character", "walk", 1.8) : num("character", "enter", 0.7);
  const from = ch.motion === "slide-left" || (walk && side < 0) ? "translateX(-180%)" : ch.motion === "slide-right" || (walk && side > 0) ? "translateX(180%)" : "";
  // when its loops start (2026-12-01): carried on, already under way; no way in (already standing there), at once;
  // else once it's in
  const T = cr ? -cr.t : cc.enter?.style === "none" ? 0 : delay + enter;
  (ctx.loopStart ||= {})[i] = T;
  const moving = partsOverScene(rig?.parts || [], content.switchChars?.[i]);   // (a photo that changes to a drawing moves then)
  if (rig || (moving.length && !URL_MODEL[url])) sceneCharRig(ctx, { i, x, rig: { parts: moving }, mv, on, sp, am, ovr, ptags, cc, ch, num, walk, delay, enter, T, cr });
  const outer = ch.motion === "fade" || (ch.motion === "wave" || ch.motion === "talk") ? A(`c${i}`, "from{opacity:0}to{opacity:1}", ch.motion === "fade" ? enter : 0.5, delay)
    : ch.motion === "pop" ? A(`c${i}`, "0%{transform:translateX(-50%) scale(0)}70%{transform:translateX(-50%) scale(1.1)}100%{transform:translateX(-50%) scale(1)}", enter, delay)
    : from ? A(`c${i}`, `from{transform:translateX(-50%) ${from}}to{transform:translateX(-50%)}`, enter, delay, { easing: walk ? "linear" : "cubic-bezier(.2,.8,.3,1)" }) : "";
  const walkBob = walk ? A(`wb${i}`, "0%,100%{translate:0 0}50%{translate:0 -1.5%}", 0.25, delay, { iter: Math.max(1, Math.round(enter / 0.25)), fill: "none" }) : "";
  const bob = num("character", "bob", 0);
  const inner = [bob ? A(`b${i}`, `0%,100%{translate:0 0}50%{translate:0 -${bob}%}`, 1.6, delay + enter, { iter: "infinite", fill: "none" }) : "",
    ch.motion === "breathe" ? A(`r${i}`, `0%,100%{scale:1}50%{scale:${1 + num("character", "amount", 2) / 100}}`, 2.4, 0, { iter: "infinite", fill: "none" }) : ""];
  const cm = content.morphs?.chars?.[i], flipped = facesMirror(content.layers?.[`characters.${i}`]?.faces ?? cc.faces ?? "", content.charDrawn?.[i] || "") !== !!cm?.flip, cf = morphFilter(cm);   // its own morph: flip (the second faces the first unless flipped; a Custom layout turns none round itself, 2026-12-02), filters
  const ly = LY[`characters.${i}`] || {}, zc = ctx.zOf(`characters.${i}`, 30 + i);   // (listed in the Layers tab even while hidden)
  if (ly.hide) return "";
  if (Number.isFinite(ly.x)) x = ly.x;
  const cs = Number.isFinite(ly.size) ? ly.size : Number(cc.size) || size, up = Number.isFinite(ly.y) ? ly.y : Number(cc.lift), lift = up ? `bottom:${(3 + up).toFixed(1)}%;` : "";
  const [r0, r1] = ctx.turn(`characters.${i}`, "50% 92%");
  ctx.phaseEvents(`characters.${i}`, cc, delay, enter);
  const cm2 = ctx.castMotion(cr ? { ...cc, enter: { ...(cc.enter || {}), style: "none" } } : cc, `c${i}`, delay, (y) => `bottom:${(3 + Number(y)).toFixed(1)}%`), outerA = cm2.skip || cr ? "" : outer;   // its own way in (none when carried on), way out and path
  const look = `${flipped ? "transform:scaleX(-1);" : ""}${cf ? `filter:${cf};` : ""}`;
  const sw = sceneSwitch(ctx, `c${i}`, content.switchChars?.[i], (u, k, an) => {   // its other variants, at their moments
    const d = switchDrawing(ctx, u, `${id}c${i}v${k}`);
    return d.rig ? `<div class="rig" style="position:absolute;inset:0;${look}${anims([...inner, walkBob, an])}">${d.rig.html}</div>` : `<img src="${esc(d.url)}" alt="" style="position:absolute;inset:0;${look}${anims([...inner, walkBob, an])}">`;
  });
  // (2026-12-09) a coin turn's side and back views, over the picture, each shown only in its quarters of the turn
  const coinViews = (ctx.coins?.[i] || []).map((cv, k) => { const u = content.viewChars?.[i]?.[cv.view]; if (!u) return ""; const d = switchDrawing(ctx, u, `${id}c${i}w${k}`);
    return `<div class="coinv" style="position:absolute;inset:0;${look}${anims([...inner, walkBob])}">${d.rig ? `<div class="rig" style="position:absolute;inset:0">${d.rig.html.replace("<svg", `<svg style="animation:${cv.anims.filter(Boolean).join(",")}"`)}</div>` : `<img src="${esc(d.url)}" alt="" style="position:absolute;inset:0;width:100%;height:100%;object-fit:contain;animation:${cv.anims.filter(Boolean).join(",")}">`}</div>`; }).join("");
  if (rig) return `<div class="c c${i}" style="left:${x}%;height:${cs}%;${lift}${zc}${anims([outerA, ctx.CU("character", "ch"), ...cm2.list])}">${r0}<div class="rig" style="${look}${anims([...inner, walkBob, sw.base])}">${rig.html}</div>${coinViews}${sw.extra}${sw.flash}${r1}</div>`;
  // (2026-12-03) a 3D model (the 3D player add-on): its poster is the picture; the player draws the model over it, moved by the
  // character's own movements and talking with the words
  const p3 = (() => {
    const model = url && (URL_MODEL[url] || (S.images || []).find((o) => o.model && "/" + o.url === url)?.model), pl = model && addOn("3d-player");
    if (!pl) return "";
    const lipsync = (content.layers?.[`characters.${i}`]?.lipsync ?? castC[i]?.lipsync) !== false;   // (2026-12-12, owner: lip sync is on unless turned off)
    // (carried on from the scene before: each goes on from its own time, a new one eases in now, as on a drawn character)
    const cast = [...(cc.moves || []).map((m) => ({ movement: m, ...(!cr ? {} : cr.mt?.[m] != null ? { from: -cr.mt[m] } : { from: 0, fresh: true }) })), ...phaseMoves(cc, delay, enter, ctx.D, ctx, `characters.${i}`)];   // the template's or scene's movements for it: all along, in its ways in and out, along its path, its actions
    const plan = pl.scene(model, { mv: cast.length ? { ...mv, custom: [...(mv.custom || []), ...cast] } : mv, tags: ptags, said: ctx.said || [], speaks: charTalks(content.layers?.[`characters.${i}`]?.talks, castC[i]?.talks), lipsync, motion: ch.motion, x, i, start: T, delay, enter, walk, pose: cc.pose, look: ctx.LY[`characters.${i}`] });
    plan.sounds.forEach(([sfx, at]) => ctx.hear(sfx, at));   // its movements' sounds, timed as a drawn character's
    return plan.attrs;
  })();
  return `<div class="c c${i}" style="left:${x}%;height:${cs}%;${lift}${zc}${anims([outerA, ctx.CU("character", "ch"), ...cm2.list])}">${r0}<img src="${esc(url)}" alt="" style="${look}${anims([...inner, walkBob, sw.base])}"${p3}>${sw.extra}${sw.flash}${r1}</div>`;
}
// A rigged character's parts: blinks, talks, nods, waves, walks, idle loops and moves of its own (into ctx.partCss)
function sceneCharRig(ctx, c) {
  const { id, S_, A, anims, kf, partCss, said, D, hear } = ctx, { i, x, rig, mv, on, sp, am, ovr, ptags, cc, ch, num, walk, delay, enter, T = delay + enter, cr = null } = c;
  const PA = {}, P = (part, list) => { if (rig?.parts.includes(part) || part === "whole") (PA[part] ||= []).push(...list); };   // a part's moves, written once at the end ("whole": the whole picture)
  P.views = ctx.content.viewChars?.[i] || null;   // (2026-12-09) its side and back variants, for a coin turn; P.coin: the views a turn shows
  
  { const pz = poseEntry(cc?.pose || mv.pose, "rigged-2d"); if (pz) ownMoves({ custom: [pz] }, rig.parts, `c${i}z`, 0, said, P, A, ptags); }   // (2026-12-09) its pose (the scene's character's, else the picture's): first, so its movements play over it
  const every = num("character", "blink", 3.6) / sp("blink"), snd = (a) => mv.moves?.[a]?.sfx;   // an action's sounds (🔊 in its Movements)
  if (on("blink") && !ovr("blink") && ["eyes", "eye-l", "eye-r"].some((p) => rig.parts.includes(p))) hear(snd("blink"), { start: 0.8 + i * 0.7, cycle: every });
  if (on("blink") && !ovr("blink")) {
    P("eyes", [A(`bl${i}`, "0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", every, 0.8 + i * 0.7, { easing: "linear", iter: "infinite", fill: "none" })]);
    ["eye-l", "eye-r", ...rig.parts.filter((p) => /^eyes-/.test(p) && !["eyes-happy", "eyes-closed"].includes(p))].forEach((e) => P(e, [A(`bl${i}`, "0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", every, 0.8 + i * 0.7, { easing: "linear", iter: "infinite", fill: "none" })]));   // eyes shown wide or narrowed blink too
  }
  // who talks (2026-12-15, owner): only a character the scene names the speaker (talks: true, its layer or cast). A narrator's
  // voice alone makes nobody talk; a character not named never moves its mouth.
  const talks = said.length && charTalks(ctx.content.layers?.[`characters.${i}`]?.talks, ctx.castC[i]?.talks);
  if (talks && on("talk") && !ovr("talk")) {   // the mouth opens and closes with the sounds; the head nods a little while speaking
    const flap = 0.22 / sp("talk"), op = [], cl = [];
    if (rig.parts.includes("mouth-open") || hasLipLayers(rig.parts)) hear(snd("talk"), { times: said.map((w) => w.start), end: said.at(-1).end });
    // (2026-12-11, owner) lip sync: a drawing with the mouth's lip-sync layers shows the shape of each sound. (2026-12-12,
    // owner) It's on unless its cast or this scene turns it off, and a drawing without lip-sync layers shows the shapes with
    // its own open and rest mouth (lipFallbackAnims). Off (2026-12-15), the open and closed mouth follow the sounds (open for
    // a vowel or most consonants, closed for M, B, P and in pauses); a word with no sounds worked out flaps evenly as before.
    // A drawing with lip-sync layers but no mouth-open flaps them evenly, so its mouth still moves
    const lsOn = (ctx.content.layers?.[`characters.${i}`]?.lipsync ?? ctx.castC[i]?.lipsync) !== false, lips = hasLipLayers(rig.parts);
    const rest = posLayers(rig.parts, "mouth").rest, two = rig.parts.filter((p) => !/^mouth-[a-hx]$/.test(p));   // two: the drawing without its lip-sync layers
    const cues = lips ? (lsOn ? lipCues(said) : null) || (!rig.parts.includes("mouth-open") ? lipCues(said, true) : null) : null;
    const stand = !cues && !lips && lsOn ? lipCues(said) : null, standIn = stand ? Object.entries(lipFallbackAnims(stand, rig.parts, rest, D, kf, `${id}c${i}`)) : [];
    const flapCues = !cues && !standIn.length && rest && rig.parts.includes("mouth-open") ? lipCues(said) : null;
    if (cues) Object.entries(lipSyncAnims(cues, rig.parts, rest, D, kf, `${id}c${i}`)).forEach(([l, a]) => P(l, [a]));
    else if (standIn.length) standIn.forEach(([l, a]) => P(l, [a]));
    else if (flapCues) Object.entries(lipSyncAnims(flapCues, two, rest, D, kf, `${id}c${i}`)).forEach(([l, a]) => P(l, [a]));
    else kf.push(`@keyframes ${id}-mo{0%,55%{opacity:1}56%,100%{opacity:0}}`, `@keyframes ${id}-mc{0%,55%{opacity:0}56%,100%{opacity:1}}`);
    if (!cues && !standIn.length && !flapCues) said.forEach((w) => { const e = mouthEnd(w); if (!(e > w.start)) return; const n = Math.max(1, Math.round((e - w.start) / flap)), d = (e - w.start) / n;
      op.push(`${id}-mo ${d.toFixed(3)}s linear ${w.start.toFixed(3)}s ${n} none`); cl.push(`${id}-mc ${d.toFixed(3)}s linear ${w.start.toFixed(3)}s ${n} none`); });
    if (!cues && !standIn.length && !flapCues) { P("mouth-open", op); P("mouth-closed", cl); }   // (in the part's list, so a mouth a movement shows comes after, and wins)
  }
  if (talks && on("nod") && !ovr("nod")) {
    const nod = num("character", "nod", 3) * am("nod"), t0 = said[0].start, t1 = said.at(-1).end, nd = 1.4 / sp("nod");
    if (nod && rig.parts.includes("head")) hear(snd("nod"), { start: t0, cycle: nd, iter: Math.max(1, Math.floor((t1 - t0) / nd)) });
    if (nod) P("head", [A(`nd${i}`, `0%,100%{transform:rotate(0)}25%{transform:rotate(${nod.toFixed(2)}deg)}75%{transform:rotate(-${nod.toFixed(2)}deg)}`, nd, t0, { iter: Math.max(1, Math.floor((t1 - t0) / nd)), fill: "none" })]);
  }
  if (ch.motion === "wave" && on("wave") && !ovr("wave")) {   // the arm on the outside of the picture waves, then comes down
    const arm = mv.moves?.wave?.part && rig.parts.includes(mv.moves.wave.part) ? mv.moves.wave.part : (x > 50) !== (i === 1) ? "arm-r" : "arm-l", s = (arm === "arm-l" ? 1 : -1) * Math.min(1.15, am("wave")), d0 = delay + enter;   // the second character is drawn mirrored
    if (rig.parts.includes(arm)) hear(snd("wave"), { start: d0, cycle: num("character", "wave_for", 2.2) / sp("wave"), iter: 1 });
    P(arm, [A(`wv${i}`, `0%,100%{transform:rotate(0)}18%{transform:rotate(${s * 150}deg)}32%{transform:rotate(${s * 122}deg)}46%{transform:rotate(${s * 155}deg)}60%{transform:rotate(${s * 122}deg)}74%{transform:rotate(${s * 150}deg)}88%{transform:rotate(${s * 40}deg)}`, num("character", "wave_for", 2.2) / sp("wave"), d0)]);
  }
  if (walk && on("walk") && !ovr("walk")) {   // legs and arms swing while it comes in, then it stands
    const step = 0.5 / sp("walk"), n = Math.max(1, Math.round(enter / step)), deg = 22 * am("walk");
    if (["leg-l", "leg-r"].some((p) => rig.parts.includes(p))) hear(snd("walk"), { start: delay, cycle: step, iter: n });
    const swing = (part, sign) => P(part, [A(`wk${part}${i}`, `0%,100%{transform:rotate(${(sign * deg).toFixed(1)}deg)}50%{transform:rotate(${(-sign * deg).toFixed(1)}deg)}`, step, delay, { iter: n, fill: "none" }),
      ...blendAnims(A, `wk${part}${i}`, { at: delay, d: step, iter: n, first: { turn: sign * deg }, last: { turn: sign * deg } })]);   // into the first stride, and out of the last
    swing("leg-l", 1); swing("leg-r", -1); swing("arm-l", -0.7); swing("arm-r", 0.7);
  }
  [["blink", "always", true], ["talk", "talking", talks], ["nod", "talking", talks], ["wave", "always", ch.motion === "wave"], ["walk", "always", walk], ["idle", "always", true]].forEach(([a, when, ok]) => {
    if (ok && on(a) && ovr(a)) ownMoves({ custom: [{ steps: ovr(a), when, ...(mv.moves?.[a]?.speed ? { speed: mv.moves[a].speed } : {}), ...(mv.moves?.[a]?.amount != null ? { amount: mv.moves[a].amount } : {}), ...(snd(a) ? { sfx: snd(a) } : {}) }] }, rig.parts, `c${i}a${a}`, T, said, P, A, [], hear);
  });
  let idleCycle = 0;
  if (on("idle") && !ovr("idle")) Object.entries(THING_PARTS).forEach(([part, [frames, dur, easing]]) => {   // its own parts' loops (a tail wags…), beyond the ones above
    if (["eyes", "eye-l", "eye-r", "head", "leg-l", "leg-r"].includes(part) || PA[part]) return;
    if (rig.parts.includes(part) && !idleCycle) idleCycle = dur / sp("idle");
    P(part, [A(`ip${part}${i}`, frames, dur / sp("idle"), T, { iter: "infinite", fill: "none", easing: easing || "ease-in-out", neg: true }), ...idleBlend(A, `ip${part}${i}`, part, T, dur / sp("idle"))]);
  });
  if (idleCycle) hear(snd("idle"), { start: Math.max(0, T), cycle: idleCycle });
  ownMoves(mv, rig.parts, `c${i}`, T, said, P, A, ptags, hear);
  // the template's (or scene's) movements for this character; carried on: each one the scene before gave it goes on from
  // its own time, a new one starts now
  if (!cr && (cc.moves || []).length) ownMoves({ custom: cc.moves.map((m) => ({ movement: m })) }, rig.parts, `c${i}k`, T, said, P, A, ptags);
  if (cr) (cc.moves || []).forEach((m, k) => ownMoves({ custom: [{ movement: m, fresh: cr.mt?.[m] == null }] }, rig.parts, `c${i}k${k}`, cr.mt?.[m] != null ? -cr.mt[m] : 0, said, P, A, ptags));
  const ph = phaseMoves(cc, delay, enter, D, ctx, `characters.${i}`);   // … and while it comes in, goes out or moves across, and its actions
  if (ph.length) ownMoves({ custom: ph }, rig.parts, `c${i}p`, Math.max(0, T), said, P, A, ptags);   // moves of its own
  partTimes(ctx, cc, `c${i}`).forEach(([part, a]) => P(part, [a]));   // parts that go or come at a moment (a thing dropped, armour taken off)
  Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .c${i} ${partSel(part)}{${anims(list)}}`));
  hideParts(ctx, `.c${i}`, cc.hide);
  if (P.coin?.length) (ctx.coins ||= {})[i] = P.coin;
}
const partSel = (part) => part === "whole" ? ".rig>svg" : `.p-${part}`;   // a part's CSS selector (whole: the picture itself)
// (2026-12-01) a cast member's hidden parts (its Visibility tab): gone whatever its movements do (a part with positions,
// like mouth, hides each of them; a part's own parts go with it)
const hideParts = (ctx, scope, hide) => { const xs = (hide || []).filter((p) => /^[a-z][a-z0-9-]*$/.test(p)); if (!xs.length) return;
  ctx.partCss.push(`${ctx.S_} ${scope} :is(${xs.map((p) => `.p-${p},[class^="p-${p}-"],[class*=" p-${p}-"]`).join(",")}){display:none!important}`); };
