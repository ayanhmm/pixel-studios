// How tall a piece of text really is (% of the frame's height), set in the scene's own font at its own size, in a 9:16
// frame: {h, lines: [{x0, x1, y0, y1}]} in % of the frame, from the text's top-left; null away from a page (then a rough
// guess is used)
function measureSceneText(txt, look, widthPct, lh, align = "center") {
  const FW = 360, FH = 640;
  if (typeof document === "undefined" || !txt) return null;
  const el = document.createElement("div"), sp = document.createElement("span");
  el.style.cssText = `position:fixed;left:-9999px;top:0;visibility:hidden;width:${FW * widthPct / 100}px;line-height:${lh};text-align:${align};${look}`;
  el.style.fontSize = (FH * look.size / 100) + "px";
  sp.textContent = txt; el.append(sp); document.body.append(el);
  const r0 = el.getBoundingClientRect(), lines = [];
  [...sp.getClientRects()].forEach((q) => {   // one box per line (a line can come as pieces: join those on the same line)
    const l = { x0: (q.left - r0.left) / FW * 100, x1: (q.right - r0.left) / FW * 100, y0: (q.top - r0.top) / FH * 100, y1: (q.bottom - r0.top) / FH * 100 };
    const same = lines.find((m) => Math.abs(m.y0 - l.y0) < 0.5);
    if (same) { same.x0 = Math.min(same.x0, l.x0); same.x1 = Math.max(same.x1, l.x1); } else lines.push(l);
  });
  el.remove();
  return { h: r0.height / FH * 100, lines };
}
function spreadRect(x0, y0, x1, y1) { return { x0, y0, x1, y1 }; }
function spreadHit(p, q) { return p.x0 < q.x1 && q.x0 < p.x1 && p.y0 < q.y1 && q.y0 < p.y1; }
// Spread evenly: what the things must keep clear of: the big text, the subtitles (wide: bands across the whole frame,
// which split it) and the characters. p: the scene's blocks and words (see sceneThings).
function spreadBlocked(p) {
  const { bt, cap, content, num, val, fontCss, textAt, said, xs, n, size } = p, rect = spreadRect;
  const tall = (txt, look, widthPct, lh) => measureSceneText(txt, look, widthPct, lh)?.h ?? null;
  const blocked = [], wide = [];   // wide: bands across the whole frame (the big text, the subtitles), which split it
  if (bt.motion !== "none" && content.text) {   // the big text, measured
    const sz = num("big_text", "size", 6), look = Object.assign(`${fontCss("big_text")};`, { size: sz });
    const w = textAt === "right" ? 44 : bt.motion === "lower-third" ? 84 : 88, m = measureSceneText(content.text, look, w, 1.1);
    const h = (m?.h ?? sz * 1.1 * Math.ceil(String(content.text).length / Math.max(6, 90 / sz))) + 2;
    if (textAt === "right") blocked.push(rect(50, 28, 98, 32 + h));
    else if (bt.motion === "lower-third") wide.push([74 - h, 78]);
    else {
      const top = textAt === "middle" ? 42 : textAt === "bottom" ? 74 - h + 2 : 8;
      // each line on its own: a wide one splits the frame; a short one (an emoji on its own line) only blocks its box
      if (m?.lines.length) m.lines.forEach((l) => {
        const x0 = 6 + l.x0 - 1.5, x1 = 6 + l.x1 + 1.5, y0 = top + l.y0 - 1.5, y1 = top + l.y1 + 1.5;
        if (x1 - x0 > 55) wide.push([y0, y1]); else blocked.push(rect(x0, y0, x1, y1));
      });
      else wide.push([top - 2, top + h]);
    }
  }
  if (cap.motion !== "none" && content.subtitles !== false && said.length) {   // the subtitles, measured at their tallest group of words
    const sz = num("captions", "size", 4), look = Object.assign(`${fontCss("captions")};`, { size: sz });
    let h = 0;
    for (const g of captionGroups(said, cap.motion)) h = Math.max(h, tall(g.map((x) => x.word).join(" "), look, 88, 1.25) ?? sz * 1.25 * 2);   // the same groups the scene draws (2026-12-29)
    h += 2;
    const at = cap.motion === "karaoke" ? "bottom" : cap.motion === "subtitles" ? "subs" : val("captions", "position") || "bottom";
    wide.push(at === "top" ? [5, 9 + h] : at === "middle" ? [44, 48 + h] : at === "subs" ? [92 - h, 96] : [91 - h, 95]);
  }
  wide.forEach(([y0, y1]) => blocked.push(rect(0, y0, 100, y1)));
  xs.slice(0, n).forEach((cx) => { const w = size / 2 * 16 / 9; blocked.push(rect(cx - w / 2 - 1, 97 - size - 2, cx + w / 2 + 1, 100)); });   // each character, head to feet
  return { blocked, wide };
}
// The free bands between the wide ones (a tall one is split, so pictures share the top, middle and bottom), each
// [y0, y1, region y0, region y1], and which band each of nPics pictures goes to: the main one to the roomiest band; then
// each to the band with the fewest pictures for its room.
function spreadBands(wide, blocked, nPics, M) {
  let bands = [[M, 100 - M]];
  wide.forEach(([y0, y1]) => { bands = bands.flatMap(([a, b]) => y1 <= a || y0 >= b ? [[a, b]] : [[a, Math.max(a, y0)], [Math.min(b, y1), b]]); });
  bands = bands.filter(([a, b]) => b - a >= 10).flatMap(([a, b]) => { const k = Math.max(1, Math.round((b - a) / 34)); return [...Array(k)].map((_, j) => [a + (b - a) * j / k, a + (b - a) * (j + 1) / k, a, b]); });
  if (!bands.length) bands = [[M, 100 - M, M, 100 - M]];
  const free = (z) => { let k = 0; for (let x = M + 2; x < 100 - M; x += 4) for (let y = z[0] + 2; y < z[1]; y += 4) if (!blocked.some((q) => spreadHit(spreadRect(x - 2, y - 2, x + 2, y + 2), q))) k++; return k; };
  const room = bands.map(free);
  const count = bands.map(() => 0), bandOf = [];
  for (let i = 0; i < nPics; i++) {
    let best = 0;
    if (i === 0) room.forEach((r, j) => { if (r > room[best]) best = j; });
    else { best = -1; bands.forEach((_, j) => { if (room[j] < 20) return; if (best < 0 || count[j] < count[best] || (count[j] === count[best] && room[j] > room[best])) best = j; }); if (best < 0) best = bandOf[0]; }   // the band with the fewest pictures (a roomy one first), so they share out evenly
    bandOf.push(best); count[best]++;
  }
  return { bands, bandOf };
}
// each band's pictures at even spots along its middle line (the main one at the spot nearest the centre): x of each
function spreadTargets(bands, bandOf, nPics) {
  const txOf = [];
  bands.forEach((_, j) => {
    const mine = [...Array(nPics).keys()].filter((i) => bandOf[i] === j), pos = mine.map((_, q) => (q + 1) / (mine.length + 1) * 100);
    if (mine[0] === 0) { mine.shift(); txOf[0] = 50; pos.splice(0, pos.length, ...(mine.length <= 4 ? [22, 78, 10, 90].slice(0, mine.length) : mine.map((_, q) => { const k = (q >> 1) + 1, sp = 40 / (Math.ceil(mine.length / 2) + 1); return q % 2 ? 50 + k * sp : 50 - k * sp; }))); }   // the main one in the middle, the others either side
    mine.forEach((i, q) => { txOf[i] = pos[q]; });
  });
  return txOf;
}
// Spread evenly: the frame's free areas (clear of the big text, the characters, the subtitles and a safe margin) shared
// over the top, middle and bottom; each picture goes as near as it can to its even spot and shrinks until it fits.
// Returns each picture's {x, y, w}, or null for one left out.
function spreadPlaces(p) {
  const { thPics, many, tw, ts, H, ownSize, num, val } = p;
  const pad = 2, M = 4, rect = spreadRect, hit = spreadHit;
  const { blocked, wide } = spreadBlocked(p);
  const { bands, bandOf } = spreadBands(wide, blocked, thPics.length, M);
  const region = (z) => [z[2], z[3]];   // the whole free space a band is part of
  const placed = [];
  const tryPlace = (u, i, z, wFrom, wTo, tx, ty) => {   // as near its spot as it can, from size wFrom down to wTo
    const [dw, dh] = thingDrawn(u), amt = num("things", "amount", 4) / 4;
    const mv = val("things", "move") === "auto" ? ["sway", "float", "breathe"][i % 3] : val("things", "move") || "still", turns = ["sway", "wiggle", "tilt", "spin"].includes(mv);
    for (let w = wFrom; w >= wTo - 0.01; w = w > wTo ? Math.max(wTo, w * 0.92) : -1) {
      const roomFor = pad + w * Math.max(dw, H * dh) * (turns ? 0.06 : 0.03) * amt;   // its own movement needs room too (a turn of a few degrees, a 3% swell)
      const hw = w * dw / 2 + roomFor, hh = w * H * dh / 2 + roomFor + (mv === "float" ? w * H * 0.03 * amt : 0);
      let best = null;
      for (let x = M + hw; x <= 100 - M - hw; x += 1.5) for (let y = Math.max(z[0], M) + hh; y <= Math.min(z[1], 100 - M) - hh; y += 1.5) {
        if (y - hh < M || y + hh > 100 - M) continue;
        const r = rect(x - hw, y - hh, x + hw, y + hh);
        if (blocked.some((q) => hit(r, q)) || placed.some((q) => hit(r, q))) continue;
        const dist = Math.hypot(x - tx, (y - ty) * 1.6);
        if (!best || dist < best.dist) best = { x, y, r, dist };
      }
      if (best) { placed.push(best.r); return { x: best.x, y: best.y, w }; }
    }
    return null;
  };
  const txOf = spreadTargets(bands, bandOf, thPics.length);
  // placed in turn; if one finds no room, all again with the others a little smaller (never under the floor), and the
  // try that places the most is kept
  const attempt = (shrink) => {
    placed.length = 0;
    let mainW = tw;
    return thPics.map((u, i) => {
      const sc = ownSize(i), j = bandOf[i], z = bands[j];
      // even spots along the band's middle line; the main one in its middle
      const tx = txOf[i], ty = (z[0] + z[1]) / 2;
      if (i === 0) { const got = tryPlace(u, 0, region(z), tw * sc, Math.max(16, tw * 0.6) * sc, tx, ty) || tryPlace(u, 0, [M, 100 - M], tw * sc, 12, 50, 50); if (got) mainW = got.w / sc; return got && { ...got, w: got.w / sc }; }
      const floor = (many ? Math.max(10, ts * 0.4) : Math.max(16, ts * 0.6)) * sc, want = Math.max(floor, Math.min(ts, mainW * 0.8) * sc * shrink);   // never tiny; never as big as the main one
      let got = tryPlace(u, i, region(z), want, floor, tx, ty);
      for (let q = 0; !got && q < bands.length; q++) if (q !== j) got = tryPlace(u, i, region(bands[q]), want, floor, 50, (bands[q][0] + bands[q][1]) / 2);   // another band
      return got && { ...got, w: got.w / sc };   // no room anywhere at a fair size: left out (the last resort)
    });
  };
  let best = null;
  for (const shrink of many ? [1, 0.88, 0.76, 0.64, 0.52] : [1, 0.88, 0.76]) {
    const got = attempt(shrink), n0 = got.filter(Boolean).length;
    if (!best || n0 > best.filter(Boolean).length) best = got;
    if (n0 === thPics.length) break;
  }
  return best;
}
// The Layers' entries that aren't pictures: the big text and the captions (their order, or hidden)
const TEXT_LAYERS = ["text", "captions"], TEXT_LAYER_NAME = { text: "🔤 Title text", captions: "💬 Captions", watermark: "💧 Watermark" };
const TPL_LAYERS = [...TEXT_LAYERS, "watermark"];   // a template's cast also places the video's watermarks (2026-12-04)
// A template's watermark layer: the video's watermarks drawn inside the scene, where and how deep the layer says (so they
// can sit behind a character), instead of being stamped on top at Build. Without the watermarks add-on nothing is drawn.
function sceneWatermark(ctx) {
  const { content, opts, LY, anyZ } = ctx, w = watermarks(), l = LY.watermark || {};
  const marks = w && (content.marks ?? (opts.preview && LY.watermark ? w.sample(l) : null));
  if (!marks?.length) return "";
  const z = content.markLayer ? ctx.zOf("watermark", 102) : anyZ ? `z-index:${Math.round((Number.isFinite(l.z) ? l.z : 102) * 10)};` : "";   // (listed in the template's Layers)
  return l.hide ? "" : `<div class="wm" style="position:absolute;inset:0;pointer-events:none;${z}">${w.html(marks)}</div>`;
}
// (2026-12-02) moved in Layers: its centre at x % across and y % down (else where its block puts it)
const textPos = (l) => { const x = Number.isFinite(l?.x) ? l.x : null, y = Number.isFinite(l?.y) ? l.y : null;
  if (x == null && y == null) return "";
  return `${x != null ? `left:${(x - 44).toFixed(2)}%;right:auto;width:88%;` : ""}${y != null ? `top:${y.toFixed(2)}%;bottom:auto;translate:0 -50%;` : ""}`; };
// big text
// (2026-12-12) what installed add-ons do to a piece of text (the motion effects: letters one by one, a line drawn
// on, a shape behind, a path to fly in along): each one's sceneText(ctx, part, info) → {inner?, words?, wrap?, anims?,
// blockMotion?}. With none, or none that does anything, the text is drawn as before.
function sceneTextFx(ctx, part, info) {
  const out = { anims: [], wrap: (h) => h };
  for (const a of Object.values(ADDONS)) {
    if (!a.sceneText) continue;
    const r = a.sceneText(ctx, part, info);
    if (!r) continue;
    if (r.inner != null) out.inner = r.inner;
    if (r.words) out.words = r.words;
    if (r.blockMotion === false) out.blockMotion = false;
    if (r.wrap) { const w0 = out.wrap; out.wrap = (h) => r.wrap(w0(h)); }
    out.anims.push(...(r.anims || []).filter(Boolean));
  }
  return out;
}
function sceneBigText(ctx) {
  const { content, bt, val, num, fontCss, A, anims, kf, id, EV, textAt } = ctx;
  const text = content.text || "";
  let textHtml = "";
  if (bt.motion !== "none" && text) {
    const zt = ctx.zOf("text", 100) + textPos(ctx.LY.text);   // its place in the Layers' order (listed even while hidden), and where it sits
    if (ctx.LY.text?.hide) return "";
    const d = num("big_text", "delay", 0.3), look = `${fontCss("big_text")};color:${val("big_text", "colour")};font-size:${num("big_text", "size", 6)}cqh;`;
    EV.text = d;
    ctx.textWords = text.trim().split(/\s+/u).length;   // (2027-01-02) read at the Dragging scene alert's pace, from when it is all in:
    ctx.textShown = bt.motion === "lower-third" ? 1 : bt.motion === "punch" ? 0.8 : d + 0.8;   // (the typewriter's below)
    if (bt.motion === "lower-third") {
      const fx = sceneTextFx(ctx, "big_text", { text, start: 0.6, motion: bt.motion, lower: true });
      textHtml = `<div class="t lower" style="${look}${zt}background:${val("big_text", "bar")};${anims([A("t", "from{transform:translateX(-110%)}to{transform:none}", 0.6, 0.4, { easing: "cubic-bezier(.2,.8,.3,1)" }), ...fx.anims])}">${fx.wrap(fx.inner ?? esc(text))}</div>`;
    } else {
      const a = bt.motion === "fade" ? A("t", "from{opacity:0;transform:translateY(10%)}to{opacity:1;transform:none}", 0.8, d)
        : bt.motion === "punch" ? A("t", "0%{transform:scale(2.4);opacity:0}60%{transform:scale(.92);opacity:1}100%{transform:scale(1);opacity:1}", 0.6, 0.2) : "";
      // typewriter: letter by letter (whole letters, so a Hindi letter keeps its vowel signs), so text over several
      // lines comes in line by line instead of being cut at one edge
      let inner = esc(text);
      if (bt.motion === "type") {
        const letters = typeof Intl !== "undefined" && Intl.Segmenter ? [...new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(text)].map((x) => x.segment) : Array.from(text);
        const step = 1 / num("big_text", "speed", 18);
        kf.push(`@keyframes ${id}-ty{from{opacity:0}to{opacity:1}}`);
        ctx.textShown = 0.3 + letters.length * step;   // (2027-01-02) the last letter is in
        inner = letters.map((ch, i) => /\s/.test(ch) ? esc(ch) : `<i style="animation:${id}-ty .01s linear ${(0.3 + i * step).toFixed(3)}s both">${esc(ch)}</i>`).join("");
      }
      const fx = sceneTextFx(ctx, "big_text", { text, start: bt.motion === "punch" ? 0.2 : bt.motion === "type" ? 0.3 : d, motion: bt.motion });
      if (fx.inner != null) inner = fx.inner;   // (an add-on's letters, instead of the typewriter's)
      textHtml = `<div class="t at-${textAt}" style="${look}${zt}${bt.motion === "punch" ? `-webkit-text-stroke:0.06em ${val("big_text", "outline")};paint-order:stroke fill;` : "text-shadow:0 0.06em 0.2em rgba(0,0,0,.55);"}${anims([fx.blockMotion === false ? "" : a, ctx.CU("big_text", "bt"), ...fx.anims])}"><span>${fx.wrap(inner)}</span></div>`;
    }
  }
  return textHtml;
}
// (2026-12-29) The subtitles' groups of words, broken where a speaker would pause rather than every 6 words (5 for
// karaoke), which cut phrases in half. Used by both the drawing (sceneCaptions) and the measuring (spreadBlocked), so the
// room kept for them is the room they take. Breaks cost less after a sentence's end (. ! ? … and the danda ।), then after
// , ; : and dashes, then at a clear gap in the word timings, then before a joining word; a word left alone costs a lot
// unless it is a sentence of its own, and uneven groups cost a little, so with no punctuation the groups come out even.
// The words and their timings are never changed: only where the groups break.
const CAPTION_MAX = { karaoke: 5 }, CAPTION_JOINS = new Set(["and", "but", "because", "that", "which", "who", "so", "or", "then", "when", "while", "if", "though", "although", "until", "unless", "since", "where", "as", "और", "लेकिन", "पर", "क्योंकि", "कि", "तो", "या", "जो", "जब", "तब", "अगर", "मगर", "इसलिए"]);
function captionEnd(w) {   // 3: a sentence ends after it, 2: a comma or the like, 0: nothing
  const t = String(w || "").replace(/["'”’»)\]]+$/u, "");
  return /[.!?…।॥]$/u.test(t) ? 3 : /[,;:–—-]$/u.test(t) ? 2 : 0;
}
function captionGroups(said, motion) {
  const per = CAPTION_MAX[motion] || 6, n = said.length;
  if (n <= per) return n ? [said.slice()] : [];
  const gaps = said.slice(1).map((w, i) => Math.max(0, (Number(w.start) || 0) - (Number(said[i].end) || 0))), sorted = [...gaps].sort((a, b) => a - b), median = sorted[sorted.length >> 1] || 0;
  const breakCost = (i) => {   // breaking after word i (the last word of a group)
    const e = captionEnd(said[i].word);
    if (e === 3) return 0;
    if (e === 2) return 2;
    if (gaps[i] >= 0.25 && gaps[i] > 2 * median + 0.05) return 3;
    if (CAPTION_JOINS.has(String(said[i + 1]?.word || "").toLowerCase().replace(/^[^\p{L}\p{M}]+/u, ""))) return 5;
    return 8;
  };
  const alone = (i) => captionEnd(said[i].word) === 3 && (i === 0 || captionEnd(said[i - 1].word) === 3);   // one word that is a sentence of its own
  const groupCost = (a, b) => {   // words a..b-1 as one group
    const size = b - a; let c = (per - size) * (per - size) * 0.35;
    if (size === 1 && !alone(a)) c += 20;
    for (let k = a; k < b - 1; k++) if (captionEnd(said[k].word) === 3) c += 12;   // a sentence ending inside the group
    return c + (b < n ? breakCost(b - 1) : 0);
  };
  const best = new Array(n + 1).fill(Infinity), from = new Array(n + 1).fill(0); best[0] = 0;
  for (let b = 1; b <= n; b++) for (let a = Math.max(0, b - per); a < b; a++) { const c = best[a] + groupCost(a, b); if (c < best[b]) { best[b] = c; from[b] = a; } }
  const out = []; for (let b = n; b > 0; b = from[b]) out.unshift(said.slice(from[b], b));
  return out;
}
// captions of the scene's own (2026-12-27: content.captionText), not its narration: spread evenly over the scene
function spreadWords(text, D) {
  const ws = String(text).split(/\s+/).filter(Boolean), s0 = Math.min(0.4, D / 4), dt = (Math.max(s0 + 0.5, D - 0.6) - s0) / Math.max(1, ws.length);
  return ws.map((w, i) => ({ word: w, start: s0 + i * dt, end: s0 + (i + 1) * dt }));
}
// captions: the narration in short groups of words, each shown while it's said (spread evenly over the scene
// until word timings from a timing model are given in content.words)
function sceneCaptions(ctx) {
  const { content, cap, val, num, fontCss, A, anims, D } = ctx, said = content.captionText ? spreadWords(content.captionText, D) : ctx.said.filter((w) => !w.mute);
  let capHtml = "";
  // Setup → Subtitles off: no subtitles drawn (the words are still timed, so a talking character's mouth follows them)
  if (cap.motion !== "none" && content.subtitles !== false && said.length) {
    const zc = ctx.zOf("captions", 101) + textPos(ctx.LY.captions);
    if (ctx.LY.captions?.hide) return "";
    const groups = captionGroups(said, cap.motion);
    const look = `${fontCss("captions")};color:${val("captions", "colour")};font-size:${num("captions", "size", 4)}cqh;`;
    const at = cap.motion === "karaoke" ? "kara" : cap.motion === "subtitles" ? "subs" : `at-${val("captions", "position") || "bottom"}`;
    capHtml = `<div class="cap ${at}" style="${look}${zc}">${groups.map((g, gi) => {
      const st = g[0].start, en = gi + 1 < groups.length ? groups[gi + 1][0].start : D;
      const show = A(`g${gi}`, "0%,100%{opacity:1}", en - st, st, { easing: "linear", fill: "none" });
      const fx = sceneTextFx(ctx, "captions", { words: g, start: st, end: en, mode: cap.motion, index: gi }), word = (w, wi) => fx.words?.[wi] ?? esc(w.word);   // (an add-on's letters)
      const inner = cap.motion === "words" ? g.map((w, wi) => `<span style="${anims([A(`w${gi}-${wi}`, `0%,100%{color:${val("captions", "highlight") || val("captions", "colour")}}`, w.end - w.start, w.start, { easing: "linear", fill: "none" })])}">${word(w, wi)}</span>`).join(" ")
        : cap.motion === "karaoke" ? `<span class="k" style="--fill:${val("captions", "fill")};${anims([A(`k${gi}`, "from{background-size:0% 100%}to{background-size:100% 100%}", g.at(-1).end - st, st, { easing: "linear" })])}">${g.map(word).join(" ")}</span>`
        : g.map(word).join(" ");
      return `<div class="g" style="${anims([show, ...fx.anims])}">${fx.wrap(inner)}</div>`;
    }).join("")}</div>`;
  }
  return capHtml;
}
// camera (on the whole picture)
// (2026-12-01) a moving camera can start at a moment of the scene, like a sound or an action: settings.camera.when
// (start, word:7, action:characters.0.0…) plus offset seconds; it follows the real voice. Without when, its seconds
// (delay; push, pull and pan at 0). A moment that isn't in the scene: its seconds, and ctx.camMiss says so.
const CAM_WHEN = ["push", "pull", "pan", "face", "shake"];
function sceneCamera(ctx) {
  const { cam, val, num, A, xs, size } = ctx;
  const camAnims = [ctx.CU("camera", "cam")].filter(Boolean);
  let camOrigin = "";
  if (camAnims.length) ctx.camEnd = ctx.D;   // (2027-01-02) a camera of its own: its end isn't known here, so it counts as moving to the end (Dragging scene)
  const startAt0 = (secs) => { const w = val("camera", "when"); if (!w || !CAM_WHEN.includes(cam.motion)) return secs;
    const t = ctx.at(w, num("camera", "offset", 0)); if (t != null) return t;
    ctx.camMiss = { when: w, used: secs }; return secs; };
  const startAt = (secs) => { const t = startAt0(secs), d = { push: 5, pull: 5, pan: 5, face: 1.2, shake: 0.6 }[cam.motion]; if (d) ctx.camEnd = Math.max(ctx.camEnd || 0, t + num("camera", "duration", d)); return t; };   // when its move ends
  if (cam.motion === "push" || cam.motion === "pull") { const a = 1 + num("camera", "amount", 8) / 100; camAnims.push(A("cam", `from{transform:scale(${cam.motion === "push" ? 1 : a})}to{transform:scale(${cam.motion === "push" ? a : 1})}`, num("camera", "duration", 5), startAt(0))); }
  if (cam.motion === "pan") { const d = (val("camera", "direction") === "right" ? 1 : -1) * num("camera", "distance", 8); camAnims.push(A("cam", `from{transform:scale(1.15) translateX(0)}to{transform:scale(1.15) translateX(${d}%)}`, num("camera", "duration", 5), startAt(0))); }
  if (cam.motion === "face") { camOrigin = `transform-origin:${xs[0] ?? 50}% ${100 - size * 0.78}%;`; camAnims.push(A("cam", `from{transform:scale(1)}to{transform:scale(${1 + num("camera", "amount", 30) / 100})}`, num("camera", "duration", 1.2), startAt(num("camera", "delay", 1)))); }
  if (cam.motion === "shake") { const s = num("camera", "strength", 2); camAnims.push(A("cam", [0, 1, -1, 1, -1, 0].map((k, i) => `${i * 20}%{transform:translate(${k * s}%, ${(i % 2 ? -1 : 1) * k * s / 2}%)}`).join(""), num("camera", "duration", 0.6), startAt(num("camera", "delay", 0.6)), { easing: "linear", fill: "none" })); }
  return { camAnims, camOrigin };
}
// the transition out (on the whole picture): tat is when it starts
function sceneTransition(ctx) {
  const { tr, val, num, A, D } = ctx;
  const td = Math.min(num("transition", "duration", 0.5), D / 2), tat = D - td, trAnims = [], outAnims = [];   // outAnims: the picture and its title leave together
  if (tr.custom) outAnims.push(ctx.CU("transition", "tr"));
  if (tr.motion === "fade") outAnims.push(A("out", "from{opacity:1}to{opacity:0}", td, tat, { fill: "forwards" }));
  if (tr.motion === "whip") outAnims.push(A("out", `from{translate:0 0;filter:blur(0)}to{translate:${val("transition", "direction") === "right" ? "" : "-"}120% 0;filter:blur(6px)}`, td, tat, { easing: "ease-in", fill: "forwards" }));
  if (tr.motion === "black") trAnims.push(A("tr", "from{background:#000;opacity:0}to{background:#000;opacity:1}", td, tat, { fill: "forwards" }));
  if (tr.motion === "flash") { const c = val("transition", "colour"); trAnims.push(A("tr", `0%{background:${c};opacity:0}50%{background:${c};opacity:1}100%{background:${c};opacity:0}`, td, tat, { fill: "forwards" })); }
  return { tat, trAnims, outAnims };
}
// the sound's label (previews only)
function sceneSound(ctx) {
  const { opts, snd, val } = ctx;
  return !opts.preview ? "" : snd.motion === "music" ? `<div class="snd">♪ ${ctx.settings.music_off ? `${esc(snd.name)}: silent, the video has its own music` : audioOf(val("sound", "track")) ? `${esc(audioOf(val("sound", "track")).name)} · ${val("sound", "volume")}%` : `${esc(snd.name)}: no track, silent`}</div>` : snd.id ? `<div class="snd">♪ ${esc(snd.name)}</div>` : "";
}
