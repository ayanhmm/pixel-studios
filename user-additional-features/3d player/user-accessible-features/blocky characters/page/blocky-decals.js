// Blocky characters: pictures on the body (2026-12-25, owner: "add 2D pictures to the clothes of the blocky characters, maybe clothes or maybe
// anywhere on their body, so that we can have custom characters"). A picture (a logo, a face, a pattern, a drawing from Library → Images or a
// file) is put on one face of one part of the body: the chest, the back, a sleeve, a trouser leg, the face, a hat… It is painted into the skin
// picture (so the 3D player, the scenes and the renders need nothing new), at 256×256 so a picture stays clear. What is kept in the character
// (extras.blocky.decals) is each picture shrunk to 96 px, its place and its size, so ✎ Edit opens it again. Plain script. Names start with bk.

const BK_DECAL_MAX = 8, BK_DECAL_PX = 96, BK_DECAL_SKIN = 256;

/** Where a picture can go on a body of this kind: [{id: "body.front", label, base: [x, y, w, h], over: [x, y, w, h] | null}] (skin units; over = the outer layer, a person's only). */
function bkSpots(spec) {
  const type = spec.type || "person", out = [];
  const add = (part, face, label, o0, o1, w, h, d) => { out.push({ id: `${part}.${face}`, label, base: bkRects(o0[0], o0[1], w, h, d)[face], over: o1 ? bkRects(o1[0], o1[1], w, h, d)[face] : null }); };
  if (type === "person") {
    const P = bkParts(!!spec.slim), side = (part, who, outer) => [["front", `${who}, front`], ["back", `${who}, back`], [outer, `${who}, outside`], [outer === "right" ? "left" : "right", `${who}, inside`]];
    const faces = { head: [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]],
      body: [["front", "Chest"], ["back", "Back"], ["right", "Right side of the body"], ["left", "Left side of the body"]],
      armR: side("armR", "Right arm", "right"), armL: side("armL", "Left arm", "left"), legR: side("legR", "Right leg", "right"), legL: side("legL", "Left leg", "left") };
    for (const [part, list] of Object.entries(faces)) { const [o0, o1, w, h, d] = P[part]; for (const [face, label] of list) add(part, face, label, o0, o1, w, h, d); }
  } else if (type === "animal") {
    const U = BK_ANIMAL_UV;
    for (const [face, label] of [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]]) add("head", face, label, U.head, null, U.head[2], U.head[3], U.head[4]);
    add("snout", "front", "Nose", U.snout, null, U.snout[2], U.snout[3], U.snout[4]);
    for (const [face, label] of [["right", "Right side"], ["left", "Left side"], ["top", "Back (top)"], ["back", "Rear"]]) add("body", face, label, U.body, null, U.body[2], U.body[3], U.body[4]);
    add("leg", "front", "Legs (all four)", U.leg, null, U.leg[2], U.leg[3], U.leg[4]);
  } else {
    const U = BK_STALKER_UV;
    for (const [face, label] of [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]]) add("head", face, label, U.head, null, U.head[2], U.head[3], U.head[4]);
    for (const [face, label] of [["front", "Front"], ["back", "Back"], ["right", "Right side"], ["left", "Left side"]]) add("body", face, label, U.body, null, U.body[2], U.body[3], U.body[4]);
  }
  return out;
}
const bkSpotOk = (spec, id) => bkSpots(spec).some((s) => s.id === id);
/** A starting place for a new picture: the chest of a person, the side of an animal, the front of a stalker. */
const bkSpotFirst = (spec) => (spec.type === "animal" ? "body.right" : "body.front");

/** A picture (an <img> that is loaded) shrunk so its longer side is at most BK_DECAL_PX; → {src (png data address), w, h}. */
function bkDecalFromImage(img) {
  const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
  if (!(w > 0 && h > 0)) throw new Error("That picture has no size.");
  const k = Math.min(1, BK_DECAL_PX / Math.max(w, h)), cv = document.createElement("canvas");
  cv.width = Math.max(1, Math.round(w * k)); cv.height = Math.max(1, Math.round(h * k));
  const g = cv.getContext("2d"); g.imageSmoothingQuality = "high"; g.drawImage(img, 0, 0, cv.width, cv.height);
  return { src: cv.toDataURL("image/png"), w: cv.width, h: cv.height };
}
/** A file or an address → a decal's picture (rejects with a plain sentence). */
async function bkDecalLoad(source) {
  const img = new Image(); let url = "";
  try {
    if (typeof source === "string") img.src = source; else { url = URL.createObjectURL(source); img.src = url; }
    try { await img.decode(); } catch { throw new Error("That file isn't a picture the studio can read (use a PNG, JPG, GIF, WebP or SVG)."); }
    return bkDecalFromImage(img);
  } finally { if (url) URL.revokeObjectURL(url); }
}

/** The skin with the pictures painted on: the skin made 256 px wide (or wider if it already is), then each picture drawn inside its face.
 *  spec.decals: [{spot, src, w, h, size (%, of the face), x, y (% of the face, from its middle), stretch, flip, raised (on the outer layer, over the clothes)}]. */
async function bkApplyDecals(cv, spec) {
  const list = (spec.decals || []).slice(0, BK_DECAL_MAX);
  if (!list.length) return cv;
  const W = Math.max(cv.width, BK_DECAL_SKIN), k = W / 64, out = document.createElement("canvas");
  out.width = out.height = W;
  const g = out.getContext("2d");
  g.imageSmoothingEnabled = false; g.drawImage(cv, 0, 0, W, W);
  const spots = new Map(bkSpots(spec).map((s) => [s.id, s]));
  for (const d of list) {
    const s = spots.get(d.spot); if (!s) continue;
    const img = new Image(); img.src = d.src;
    try { await img.decode(); } catch { continue; }
    const r = d.raised !== false && s.over && spec.outer !== false ? s.over : s.base, [fx, fy, fw, fh] = r.map((v) => v * k);
    const size = Math.max(0.05, Math.min(2, (Number(d.size) || 80) / 100)), iw = img.naturalWidth || img.width, ih = img.naturalHeight || img.height;
    const dw = d.stretch ? fw * size : iw * Math.min(fw / iw, fh / ih) * size, dh = d.stretch ? fh * size : ih * Math.min(fw / iw, fh / ih) * size;
    const cx = fx + fw / 2 + ((Number(d.x) || 0) / 100) * fw, cy = fy + fh / 2 + ((Number(d.y) || 0) / 100) * fh;
    g.save(); g.beginPath(); g.rect(fx, fy, fw, fh); g.clip();
    g.imageSmoothingEnabled = true; g.imageSmoothingQuality = "high";
    g.translate(cx, cy); if (d.flip) g.scale(-1, 1);
    g.drawImage(img, -dw / 2, -dh / 2, dw, dh);
    g.restore();
  }
  return out;
}

// ---- the builder's part: the list of pictures and the buttons ----------------------------------------------------------------
const bkSlider = (i, f, label, min, max, v, tip) => `<label class="bk-dsl" data-tip="${esc(tip)}">${label} <input type="range" class="bk-dr" data-i="${i}" data-f="${f}" min="${min}" max="${max}" value="${Math.round(v)}"></label>`;
/** The "Pictures on the body" part of the builder (HTML). st: the builder's state. */
function bkDecalsHtml(st) {
  const spots = bkSpots(st), person = st.type === "person", mine = (S.images || []).filter((x) => x.url && !x.model && !x.hidden).slice(0, 48);
  const row = (d, i) => `<div class="bk-decal" data-i="${i}"><img class="bk-dthumb" alt="" src="${esc(d.src)}">
      <div class="bk-dbody"><div class="row" style="gap:8px;flex-wrap:wrap"><select class="bk-dspot" data-i="${i}" aria-label="Where on the body">${spots.map((s) => `<option value="${esc(s.id)}" ${s.id === d.spot ? "selected" : ""}>${esc(s.label)}</option>`).join("")}</select>
        <button type="button" class="ghost small bk-ddel" data-i="${i}" aria-label="Remove this picture" data-tip="Take this picture off">✕</button></div>
        <div class="bk-dsliders">${bkSlider(i, "size", "Size", 10, 200, d.size ?? 80, "How big, as a share of the place it is on (100 = all of it)")}${bkSlider(i, "x", "Left ↔ right", -60, 60, d.x ?? 0, "Move it sideways")}${bkSlider(i, "y", "Up ↕ down", -60, 60, d.y ?? 0, "Move it up or down")}</div>
        <div class="row" style="gap:12px;flex-wrap:wrap"><label class="check" style="margin:0" data-tip="Fill the whole place, even if that squashes the picture"><input type="checkbox" class="bk-dc" data-i="${i}" data-f="stretch" ${d.stretch ? "checked" : ""}> Fill it</label>
          <label class="check" style="margin:0"><input type="checkbox" class="bk-dc" data-i="${i}" data-f="flip" ${d.flip ? "checked" : ""}> Flip</label>
          ${person && st.outer ? `<label class="check" style="margin:0" data-tip="On the outer layer, over the clothes (a badge, a logo). Off: painted into the clothes"><input type="checkbox" class="bk-dc" data-i="${i}" data-f="raised" ${d.raised !== false ? "checked" : ""}> Over the clothes</label>` : ""}</div></div></div>`;
  return `<h4>Pictures on the body</h4><div class="muted" style="font-size:var(--size-small)">Put a picture of your own on the clothes or anywhere on the body: a logo on the chest, a pattern on the trousers, a badge, a face on the hat. It is painted into the skin. Use only pictures you made or are allowed to use.</div>
    <div class="bk-decals">${(st.decals || []).map(row).join("") || `<div class="muted" style="margin:6px 0">No pictures yet.</div>`}</div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="ghost small bk-dpick" ${(st.decals || []).length >= BK_DECAL_MAX ? "disabled" : ""}>⬆ Add a picture from a file</button><input type="file" class="bk-dfile" accept="image/*" hidden>
      <span class="muted" style="font-size:var(--size-small)">${(st.decals || []).length} of ${BK_DECAL_MAX}</span></div>
    ${mine.length ? `<details class="bk-dlib"><summary>Or one of your pictures in Library → Images</summary><div class="bk-dgrid">${mine.map((x) => `<button type="button" class="bk-dgo" data-id="${esc(x.id)}" data-tip="${esc(x.name)}" ${(st.decals || []).length >= BK_DECAL_MAX ? "disabled" : ""}><img alt="${esc(x.name)}" loading="lazy" src="/${esc(x.url)}"></button>`).join("")}</div></details>` : ""}`;
}
/** Wire it up. again(): draw the builder's part again (after an add or a remove); changed(): the body needs making again. */
function bkDecalsWire(r, st, again, changed) {
  const add = async (source, name) => {
    if ((st.decals ||= []).length >= BK_DECAL_MAX) { toast(`Up to ${BK_DECAL_MAX} pictures on one character.`); return; }
    try { const p = await bkDecalLoad(source); st.decals.push({ spot: bkSpotFirst(st), ...p, size: 70, x: 0, y: 0, stretch: false, flip: false, raised: st.type === "person" && st.outer, ...(name ? { name } : {}) }); again(); changed(); }
    catch (e) { showError(String(e.message || e)); }
  };
  $(".bk-dpick", r) && ($(".bk-dpick", r).onclick = () => $(".bk-dfile", r).click());
  $(".bk-dfile", r) && ($(".bk-dfile", r).onchange = (e) => { const f = e.target.files[0]; e.target.value = ""; if (f) add(f, f.name.replace(/\.[^.]*$/, "")); });
  $$(".bk-dgo", r).forEach((b) => b.onclick = () => { const im = (S.images || []).find((x) => x.id === b.dataset.id); if (im) add(`/${im.url}`, im.name); });
  $$(".bk-ddel", r).forEach((b) => b.onclick = () => { st.decals.splice(+b.dataset.i, 1); again(); changed(); });
  $$(".bk-dspot", r).forEach((s) => s.onchange = () => { st.decals[+s.dataset.i].spot = s.value; changed(); });
  $$(".bk-dr", r).forEach((s) => s.oninput = () => { st.decals[+s.dataset.i][s.dataset.f] = +s.value; changed(); });
  $$(".bk-dc", r).forEach((c) => c.onchange = () => { st.decals[+c.dataset.i][c.dataset.f] = c.checked; changed(); });
}
