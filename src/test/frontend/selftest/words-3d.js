// Page checks: 3D words (2026-12-26): the five fonts give solid letters that stand on the ground, any script works, and what was chosen is kept in the file.
export default async function (check) {
  if (!ADDONS["3d-words"]) return;   // (the maker isn't here)
  const fonts = await ADDONS["3d-words"].fonts(), box = (glb) => { const a = poRead(glb).json.accessors.filter((x) => x.min); return [0, 1, 2].map((k) => [Math.min(...a.map((x) => x.min[k])), Math.max(...a.map((x) => x.max[k]))]); };

  await check("3D words: every font makes solid letters as high as asked, on the ground, in the middle, in Latin and in Hindi", async () => {
    const bad = []; if (fonts.map((f) => f.id).join() !== "blocks,bubble,carved,neon,title") bad.push(fonts.map((f) => f.id).join());
    for (const f of fonts) for (const text of ["HE", "रोटी", "é1!\nB"]) { const v = heldValues(f.params, { text, size: 2, board: "none" }), glb = await w3Build(f.id, v), [x, y, z] = box(glb), high = y[1] - y[0], words = poRead(glb).json.extras.words;
      if (Math.abs(y[0]) > 0.01 || Math.abs(x[0] + x[1]) > 0.02 || z[1] - z[0] < 0.05 || (text === "HE" && Math.abs(high - 2) > 0.35) || words.font !== f.id || words.values.text !== text) bad.push([f.id, text, x, y, z]); }
    return !bad.length || JSON.stringify(bad).slice(0, 400);
  });
  await check("3D words and flat text: no letter is cut at the edge, also where Hindi and Latin letters share a line", async () => {
    const bad = []; for (const [id, css] of Object.entries(W3_LETTERS)) for (const t of ["ताज़ी Bread", "Bread ताज़ी", "안녕 Hi"]) { const { ink, W, H } = w3Ink([t], css, 8), side = (k) => { for (let y = 0; y < H; y++) if (ink[y * W + k]) return true; return false; }, left = [...Array(W).keys()].find((x) => side(x)), right = W - 1 - [...Array(W).keys()].reverse().find((x) => side(x)); if (side(0) || side(W - 1) || Math.abs(left - right) > 20) bad.push([id, t, left, right]); }
    for (const font of Object.keys(PO_FONTS)) { const cv = poWordsDraw({ text: "ताज़ी Bread", font }), box = poInkBox(cv); if (box[0] < 1 || box[2] > cv.width - 1 || box[0] > 12 || cv.width - box[2] > 12) bad.push([font, box, cv.width]); }
    return !bad.length || JSON.stringify(bad).slice(0, 400);
  });
  await check("a colour box is wide enough to see and press, also beside words, and the notes' hidden one stays inside its button", async () => {
    const d = document.createElement("div"); d.innerHTML = `<div class="po-item"><label class="check">Colour <input type="color"></label><input type="color"></div><div class="rich-bar"><label class="rich-color">A<input type="color"></label></div>`; document.body.append(d);
    try { const [a, b, c] = [...d.querySelectorAll("input")].map((e) => e.getBoundingClientRect()), l = d.querySelector(".rich-color").getBoundingClientRect(); return (a.width >= 40 && b.width >= 40 && a.height >= 28 && c.bottom <= l.bottom + 1) || JSON.stringify([a, b, c, l]); } finally { d.remove(); }
  });
  await check("3D words: a letter's hole stays a hole, no corner is broken, and faces look outward", async () => {
    const loops = w3Edges(w3Ink(["O"], W3_LETTERS.title)).map((l) => w3Simple(l, 0.3)), [o] = w3Letters(loops), glb = await w3Build("title", heldValues(fonts.at(-1).params, { text: "O" })), { json, bin } = poRead(glb), of = (i) => { const a = json.accessors[i], v = json.bufferViews[a.bufferView]; return new Float32Array(bin.slice(v.byteOffset, v.byteOffset + v.byteLength).buffer); };
    let wrong = 0, all = 0, broken = 0; for (const p of json.meshes[0].primitives) { const q = of(p.attributes.POSITION), n = of(p.attributes.NORMAL); if ([...q, ...n].some((x) => !Number.isFinite(x))) broken++; for (let i = 0; i < q.length; i += 9) { const u = [0, 1, 2].map((k) => q[i + 3 + k] - q[i + k]), w = [0, 1, 2].map((k) => q[i + 6 + k] - q[i + k]), c = [u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]]; const size = Math.hypot(...c); all += size; if (c[0] * n[i] + c[1] * n[i + 1] + c[2] * n[i + 2] < -1e-7) wrong += size;   // (by size: every font has a few slivers at its corners, too small to see)
      } }
    return (loops.length === 2 && o.holes.length === 1 && !broken && wrong / all < 0.01) || JSON.stringify({ loops: loops.length, holes: o?.holes.length, broken, wrong, all });
  });
  await check("3D words: nothing to write is said, and a land's own thing can stand above the ground", async () => {
    const no = await w3Build("title", heldValues(fonts[0].params, { text: "  " })).then(() => "made", (e) => e.message), a = wdModelOf({ image: "x", up: 6 }), b = wdModelOf({ image: "x" }), c = wdModelOf({ image: "x", up: 99 });
    return (/Write the words/.test(no) && a.up === 6 && !("up" in b) && c.up === 20) || JSON.stringify([no, a, b, c]);
  });
}
