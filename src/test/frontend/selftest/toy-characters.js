// Page checks: the toy style of the blocky character maker (2026-12-26): smooth, rounded people with drawn faces, 3D hair, hats and clothes.
import { wait } from "./helpers.js";

export default async function (check) {
  const here = () => typeof tyFigure !== "undefined";   // (the character maker may not be installed)
  const character = (toy = {}, more = {}) => { const l = TY_LOOKS[0]; return { name: "x", type: "toy", look: l.id, colors: bkColors("toy", l), hairStyle: l.hairStyle, slim: false, mode: "paint", outer: true, eyeRow: 4, mouthRow: 6, decals: [], ...more, toy: { ...l.toy, ...toy } }; };
  const read = (glb) => { const n = new DataView(glb).getUint32(12, true); return JSON.parse(new TextDecoder().decode(new Uint8Array(glb, 20, n))); };

  await check("toy characters: every hair, hat, face and thing on the back builds a sound body: real numbers, every corner carried by one or two bones", () => {
    if (!here()) return true;
    const bad = [], tries = [...TY_HAIR.map(([id]) => [{ hat: "none" }, { hairStyle: id }]), ...TY_HAIR.map(([id]) => [{ hat: "cap" }, { hairStyle: id }]), ...TY_HATS.map(([id]) => [{ hat: id }, {}]), ...TY_BACKS.map(([id]) => [{ back: id }, { slim: true }])];
    for (const [toy, more] of tries) {
      const { M, bones } = tyFigure(character(toy, more)), n = M.pos.length / 3, name = JSON.stringify([toy, more]);
      if (![M.pos, M.nor, M.uv, M.wgt].every((a) => a.every(Number.isFinite))) bad.push(name + ": not a number");
      if (n > 65535 || M.idx.some((i) => i >= n)) bad.push(name + ": " + n + " corners");
      for (let i = 0; i < n; i++) if (Math.abs(M.wgt[i * 4] + M.wgt[i * 4 + 1] - 1) > 1e-6 || M.jnt[i * 4] >= bones.length || M.jnt[i * 4 + 1] >= bones.length) { bad.push(name + ": a corner without its bones"); break; }
      if (M.uv.some((v) => v < 0 || v > 1)) bad.push(name + ": off the picture");
    }
    for (const [id] of TY_FACES) for (const s of tyFace(id)) for (const at of [s, ...Object.values(s.to)]) if (at.top.length !== at.bot.length || at.top.length !== s.top.length || ![...at.top, ...at.bot].flat().every(Number.isFinite)) bad.push("face " + id);
    return !bad.length || bad.slice(0, 5).join("; ");
  });

  await check("toy characters: the skeleton has the pixel person's names and heights (the same movements work), and the face has every face shape", async () => {
    if (!here()) return true;
    const pixel = bkModel({ type: "person" }).bones, toy = tyFigure(character()).bones, bad = [];
    for (const [name, parent, at] of pixel) { const b = toy.find((x) => x[0] === name); if (!b || b[1] !== parent || Math.abs(b[2][1] - at[1]) > 0.01) bad.push(name); }
    const g = read(await bkGlbOf(character())), face = g.meshes.find((m) => m.extras?.targetNames);
    if (face?.extras.targetNames.join() !== "mouthOpen,blink,smile,angry,surprised,worried" || !face.primitives.every((p) => p.targets.length === 6) || face.weights.some(Boolean)) bad.push("face shapes");
    if (read(await bkGlbOf(character({ face: "none" }))).meshes.length !== 1) bad.push("no face still has one");
    return !bad.length || bad.join();
  });

  await check("toy characters: a clothing picture lands on the right places, clear parts show skin, and it is kept for ✎ Edit", async () => {
    if (!here()) return true;
    const cv = document.createElement("canvas"); [cv.width, cv.height] = TY_WEAR_SIZE; const g = cv.getContext("2d"), put = ([x, y, w, h], c) => { g.fillStyle = c; g.fillRect(x, y, w, h); };
    put(TY_WEAR.body.front, "#ff0000"); put(TY_WEAR.legR.right, "#00ff00"); put(TY_WEAR.legL.left, "#0000ff");   // (a shirt's arms are where trousers have the legs)
    const st = character({ wear: { shirt: cv.toDataURL() } }), skin = (await tySkinOf(st)).getContext("2d"), at = (part, face) => { const [x, y, w, h] = tyRects(part)[face]; return bkCss([...skin.getImageData((x + w / 2) * 16, (y + h / 2) * 16, 1, 1).data]); };
    const got = [at("body", "front"), at("armR", "right"), at("armL", "left"), at("body", "back")], want = ["rgb(255,0,0)", "rgb(0,255,0)", "rgb(0,0,255)", bkCss(bkHex(st.colors.skin))];
    const back = bkRead(await bkGlbOf(st))?.spec, kept = tyKept(back?.toy, TY_LOOKS[0]);
    return (got.join() === want.join() && kept.wear.shirt === st.toy.wear.shirt && kept.hat === st.toy.hat) || JSON.stringify({ got, want });
  });

  await check("toy characters: the maker has two styles along the top; each keeps what was chosen, and every part has a picture for each choice", async () => {
    if (!here()) return true;
    const bad = [], q = (s) => document.querySelector("#modal-body " + s), all = (s) => [...document.querySelectorAll("#modal-body " + s)], m = document.querySelector("#modal");
    try {
      ADDONS["blocky-characters"].build(); for (let i = 0; i < 50 && !q("[data-bkstyle]"); i++) await wait(50);
      if (all("[data-bkstyle]").map((x) => x.dataset.bkstyle).join() !== "pixel,toy" || !q("[data-bkstyle=pixel].on")) bad.push("the styles");
      q("[data-bktab=look]").click(); q("[data-look=knight]").click();
      q("[data-bkstyle=toy]").click(); if (!q("[data-ty=look].on") || all("[data-ty=look]").length !== TY_LOOKS.length) bad.push("toy looks");
      q("[data-bktab=hair]").click(); q("[data-ty=hat][data-v=crown]").click();
      for (const t of ["face", "hair", "clothes"]) { q(`[data-bktab=${t}]`).click(); if (!all("[data-ty] img").length || all("[data-ty] img").some((i) => !i.src.startsWith("data:image/png"))) bad.push(t + " has no pictures"); }
      q("[data-bkstyle=pixel]").click(); if (!q("[data-look=knight].on")) bad.push("the pixel look was lost");
      q("[data-bkstyle=toy]").click(); q("[data-bktab=hair]").click(); if (!q("[data-ty=hat][data-v=crown].on")) bad.push("the toy hat was lost");
    } finally { if (m.open) { MODAL.dirty = false; m.close(); await wait(80); } }
    return !bad.length || bad.join("; ");
  });
}
