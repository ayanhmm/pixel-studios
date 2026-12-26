// Page checks: 2D pictures on 3D things (2026-12-26): pressed onto a model's surface and taken off again without a trace; on a land; the list every maker shares.
import { wait, GLB_AT } from "./helpers.js";
export default async function (check) {
  if (typeof poBake === "undefined") return;   // (the 3D player isn't here)
  const dot = () => { const cv = document.createElement("canvas"); cv.width = 40; cv.height = 20; const g = cv.getContext("2d"); g.fillStyle = "#f00"; g.fillRect(0, 0, 40, 20); return cv.toDataURL("image/png"); };

  await check("a picture's place is held to its range, and it lies on the surface it was put on, as large as asked", async () => {
    const p = poClean({ side: "under", x: 900, y: "x", size: 25, turn: 10 }), { THREE } = await PS3D.lib(await PS3D.fetchSrcs());
    const mesh = new THREE.Mesh(new THREE.BoxGeometry(2, 2, 2)); mesh.updateMatrixWorld(true); const box = new THREE.Box3().setFromObject(mesh), cut = poCut(THREE, [mesh], box, poClean({ side: "front", size: 50 }), 2);
    const pts = cut.parts.flatMap((x) => x.points.map((q) => q.at)), xs = pts.map((q) => q.x), ys = pts.map((q) => q.y), zs = pts.map((q) => q.z), wide = Math.max(...xs) - Math.min(...xs), high = Math.max(...ys) - Math.min(...ys);
    return (!cut.miss && p.side === "front" && p.x === 50 && Math.abs(wide - 1) < 0.02 && Math.abs(high - 0.5) < 0.02 && Math.min(...zs) > 1 && Math.max(...zs) < 1.02) || JSON.stringify({ p, wide, high, z: [Math.min(...zs), Math.max(...zs)] });
  });

  await check("hills in front of a land's own ground don't take a picture meant for its house", async () => {
    const { THREE } = await PS3D.lib(await PS3D.fetchSrcs()), at = (z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(2, 2, 0.2)); m.position.z = z; m.updateMatrixWorld(true); return m; };
    const cut = poCut(THREE, [at(20), at(0)], new THREE.Box3(new THREE.Vector3(-2, -2, -2), new THREE.Vector3(2, 2, 2)), poClean({ side: "front", size: 20 })), z = cut.parts[0]?.points[0].at.z;
    return Math.abs(z - 0.1) < 0.02 || JSON.stringify([cut.miss, z]);
  });

  await check("pictures on a model go into its file, can be read back, are replaced and not added to, and come off without a trace", async () => {
    if (!GLB_AT) return true;   // (no model was given to test with)
    const plain = await fetch("/user-data/" + GLB_AT).then((r) => r.arrayBuffer()), pic = await poPicture(dot()), one = await poBake(plain, [{ ...pic, side: "front", size: 40 }]), two = await poBake(one.glb, [{ ...pic, side: "back", size: 40 }]), none = await poBake(two.glb, []);
    const same = (a, b) => JSON.stringify(poRead(a).json) === JSON.stringify(poRead(b).json) && String(poRead(a).bin) === String(poRead(b).bin), list = poListOf(two.glb);
    return (poListOf(plain).length === 0 && one.glb.byteLength > plain.byteLength && list.length === 1 && list[0].side === "back" && same(poBare(one.glb), poBare(plain)) && same(none.glb, poBare(plain))) || JSON.stringify([plain.byteLength, one.glb.byteLength, two.glb.byteLength, none.glb.byteLength, list.length]);
  });

  await check("a land without pictures is drawn as before; a recipe keeps its pictures, and only when it has some", async () => {
    if (!WD_KITS["blocky-world"]) return true;
    const spec = { kit: "blocky-world", seed: 7, size: 32 }, a = wdModern(spec), b = wdModern({ ...spec, pictures: [] }), c = wdModern({ ...spec, pictures: [{ image: "img-a", side: "front", size: 10 }] });
    return (!("pictures" in a) && !("pictures" in b) && c.pictures?.length === 1 && (await wdRecipeOf({ description: wdDescribe(c, "x") }))?.pictures?.[0].image === "img-a") || JSON.stringify([a.pictures, b.pictures, c.pictures]);
  });

  await check("text on a 3D thing: words are drawn as wide as they are long, kept in the file to be changed again, and survive a land's recipe in any script", async () => {
    const w = { text: "ताज़ी रोटी\nBakery", font: "round", colour: "#ffd166", back: "#5b2a12" }, cv = poWordsDraw(w, 256), long = poWordsDraw({ text: "a much longer line" }, 256), clean = poWordsClean({ text: "<b>x\n1\n2\n3", font: "nope", colour: "red" });
    let kept = w; if (GLB_AT) { const plain = await fetch("/user-data/" + GLB_AT).then((r) => r.arrayBuffer()); kept = poListOf((await poBake(plain, [poClean({ words: w, ...poOpts().words(w), side: "front", size: 40 })])).glb)[0]?.words; }
    const spec = WD_KITS["blocky-world"] && wdModern({ kit: "blocky-world", seed: 7, size: 32, pictures: [{ words: w, side: "front", size: 10 }] }), back = spec ? (await wdRecipeOf({ description: wdDescribe(spec, "x") }))?.pictures?.[0].words : w;
    return (Math.max(cv.width, cv.height) === 256 && long.width / long.height > 4 && poWordsDraw({ text: "  " }) === null && clean.text === "bx\n1\n2" && clean.font === "plain" && clean.colour === "#ffffff" && clean.back === "" && JSON.stringify(kept) === JSON.stringify(w) && JSON.stringify(back) === JSON.stringify(w)) || JSON.stringify({ clean, kept, back, size: [cv.width, cv.height] });
  });

  await check("the list of pictures: a slider moves one, the cross takes it off, and what has nothing under it is said", async () => {
    const box = document.createElement("div"), list = [poClean({ src: dot(), w: 40, h: 20, side: "front", size: 25 }), poClean({ src: dot(), w: 40, h: 20, side: "top", size: 25 })]; let told = 0; const o = poOpts({ missed: [1] });
    const draw2 = () => { box.innerHTML = poListHtml(list, o); poListWire(box, list, o, draw2, () => { told++; }); }; document.body.append(box); draw2();
    try { const gone = box.querySelectorAll(".po-item.miss").length, r = box.querySelector(".po-r"); r.value = 60; r.dispatchEvent(new Event("input", { bubbles: true })); await wait(20); const size = list[0].size; box.querySelector(".po-del").click(); await wait(20);
      return (gone === 1 && size === 60 && list.length === 1 && list[0].side === "top" && told >= 2) || JSON.stringify({ gone, size, left: list.length, told }); } finally { box.remove(); }
  });
}
