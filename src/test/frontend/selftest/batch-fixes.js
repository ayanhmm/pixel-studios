// Page checks: the fixes of 2026-12-12 (several tags in a filter, the error box that caught clicks, lip sync on by
// default with stand-in mouths, Edit on a 3D character).
import { wait, stand } from "./helpers.js";

export default async function (check) {
  await check("a tag filter keeps several tags and shows what has all of them (2026-12-12)", async () => {
    const key = "selftest-tags", items = [{ id: 1, t: ["a", "b"] }, { id: 2, t: ["a"] }, { id: 3, t: ["b", "c"] }], host = document.createElement("div");
    const had = TAGF[key];
    document.body.appendChild(host);
    const draw = () => { const f = tagFilter(key, items, (x) => x.t); host.innerHTML = f.html; wireTagFilter(key, draw); return f; };
    try {
      TAGF[key] = [];
      draw();
      host.querySelector('[data-tftag="a"]').click();
      host.querySelector('[data-tftag="b"]').click();
      let f = tagFilter(key, items, (x) => x.t);
      if (JSON.stringify(TAGF[key]) !== '["a","b"]') return `picked ${JSON.stringify(TAGF[key])}`;
      if (f.list.map((x) => x.id).join() !== "1") return `showed ${f.list.map((x) => x.id)}`;
      if (!host.querySelector(".im-filter").open) return "it folded after a tag";
      host.querySelector('[data-tftag="a"]').click();   // again: takes it off
      f = tagFilter(key, items, (x) => x.t);
      if (f.list.map((x) => x.id).join() !== "1,3") return `after taking a off: ${f.list.map((x) => x.id)}`;
      host.querySelector('[data-tftag=""]').click();   // All
      return (TAGF[key].length === 0 && userTag(["x", "svg", "y"], ["svg"]) === "x, y") || `All left ${JSON.stringify(TAGF[key])}`;
    } finally { host.remove(); TAGF[key] = had; delete TAGF_OPEN[key]; }
  });

  await check("a closed error box catches no clicks, and a new error during its fade stays (2026-12-12)", async () => {
    // it fades over 0.2 s (transition on opacity), then hides; waits for the fade itself, with a ceiling if none runs
    const faded = (box) => new Promise((res) => { const done = () => { box.removeEventListener("transitionend", done); setTimeout(res, 60); }; box.addEventListener("transitionend", done); setTimeout(done, 1500); });
    errorBox("selftest: a stand-in error");
    let box = $("#errbox");
    $(".eb-x", box).click();
    await faded(box);
    const cs = getComputedStyle(box), r = box.getBoundingClientRect();
    const under = r.width ? document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2) : null;
    if (!((cs.display === "none" || cs.pointerEvents === "none") && !box.contains(under))) return `display ${cs.display}, pointer-events ${cs.pointerEvents}, under the pointer: ${under?.id || under?.className}`;
    errorBox("selftest: the first");
    box = $("#errbox");
    $(".eb-x", box).click();
    await wait(80);   // still fading
    errorBox("selftest: the second");
    await wait(300);   // past the first close's 200 ms
    const open = box.matches(":popover-open") || getComputedStyle(box).display !== "none", shown = box.classList.contains("show") && box.textContent.includes("the second");
    clearTimeout(errorBox.t);
    $(".eb-x", box).click();
    await faded(box);
    return (open && shown) || `the second error: ${open ? "open" : "hidden"}, ${shown ? "showing" : "not showing"}`;
  });

  await check("a drawing without lip-sync mouths gets stand-in shapes (2026-12-12)", () => {
    const kf = [], cues = [{ t: 0, shape: "X" }, { t: 0.2, shape: "D" }, { t: 0.5, shape: "F" }, { t: 0.8, shape: "A" }];
    const a = lipFallbackAnims(cues, ["mouth-open", "mouth-closed"], "mouth-closed", 1, kf, "st");
    const b = lipFallbackAnims(cues, ["mouth-closed"], "mouth-closed", 1, [], "st2");
    const none = lipFallbackAnims([], ["mouth-open"], "mouth-closed", 1, [], "st3");
    const kb = [];
    lipFallbackAnims(cues, ["mouth-closed"], "mouth-closed", 1, kb, "st4");
    const tallest = Math.max(...[...kb.join("").matchAll(/scale\([\d.]+,([\d.]+)\)/g)].map((m) => Number(m[1])));
    return (a["mouth-open"] && a["mouth-closed"] && kf.join("").includes("scale(1.08,1)") && kf.join("").includes("scale(0.6,0.62)") && b["mouth-closed"] && !Object.keys(none).length && tallest <= 1.5)
      || JSON.stringify({ a, b, none, kf });
  });

  await check("a drawing's own transform on its mouth stays while the mouth moves (2026-12-12)", () => {
    const code = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><g id="ps-mouth-open" transform="translate(40 60)"><ellipse cx="5" cy="3" rx="5" ry="3"/></g><rect id="ps-mouth-closed" x="0" y="0" width="10" height="2" transform="translate(40 70)"/></svg>`;
    const r = rigSvg(code, "stm"), host = document.createElement("div");
    if (!r) return "not drawn";
    host.style.cssText = "position:fixed;left:0;top:0;width:200px;height:200px";
    host.innerHTML = r.html;
    document.body.appendChild(host);
    try {
      const at = (el) => { const b = el.getBoundingClientRect(); return [b.left + b.width / 2, b.top + b.height / 2].map((v) => Math.round(v)); };
      const out = [];
      for (const part of ["mouth-open", "mouth-closed"]) {
        const el = host.querySelector(`.p-${part}`);
        if (!el || el.hasAttribute("transform")) { out.push(`${part}: ${el ? "still has its own transform" : "missing"}`); continue; }
        const before = at(el);
        el.style.transform = "scale(1,1)";   // what a lip-sync frame sets
        const after = at(el);
        if (before.join() !== after.join()) out.push(`${part} moved from ${before} to ${after}`);
      }
      return !out.length || out.join("; ");
    } finally { host.remove(); }
  });

  await check("lip sync is on in a template's cast and a scene's Pictures unless set off (2026-12-12)", () => {
    const st = { cast: { characters: [{}, { lipsync: false }] }, slots: {}, settings: {} }, out = [];
    for (const [k, want] of [["c0", ""], ["c1", "no"]]) {
      const host = document.createElement("div");
      host.innerHTML = castPanel(st, false, { characters: 2 }, { ctab: k });
      const sel = host.querySelector(".cc-lipsync");
      if (!sel || sel.value !== want || sel.selectedOptions[0]?.textContent !== (want ? "Off" : "On")) out.push(`cast ${k}: ${sel ? `${sel.value} (${sel.selectedOptions[0]?.textContent})` : "no Lip sync"}`);
    }
    for (const [lv, want] of [[undefined, ""], [false, "no"], [true, "yes"]]) {
      const c = { id: "selftest-lipsync", images: { characters: [], layers: lv === undefined ? {} : { "characters.0": { lipsync: lv } } } };
      const host = document.createElement("div");
      host.innerHTML = scenePictures({ clips: [c] }, c);
      const sel = host.querySelector(".sp-lipsync");
      if (!sel || sel.value !== want) out.push(`scene with lipsync ${lv}: ${sel ? sel.value : "no Lip sync"}`);
    }
    return !out.length || out.join("; ");
  });

  await check("a 3D character built in the maker has Edit in its ✎ Edit window, which opens its maker (2026-12-12)", async () => {
    const x = { id: "selftest-3d", name: "Selftest 3D", kind: "picture", url: "logo.svg", model: "media/models/selftest.glb", character_spec: { sliders: { age: 30 } }, tags: [] };
    const built = [], back = stand(["needAddOn"], [() => ({ editModel: (image) => built.push({ image }) })]);
    S.images = [...(S.images || []), x];
    try {
      mediaEdit("images", x.id);
      await wait(30);
      const b = $("#modal-body .me-maker");
      if (!b) return "no Edit button";
      // changes not saved in Details: asked first, and "no" keeps the pop-up open with them
      MODAL.dirty = true;
      const asked = [], undo = stand(["confirm"], [(q) => { asked.push(q); return false; }]);
      try { b.click(); } finally { undo(); }
      await wait(30);
      if (asked.length !== 1 || built.length || !$("#modal").open) return `with unsaved changes: asked ${asked.length}, built ${built.length}, ${$("#modal").open ? "open" : "closed"}`;
      MODAL.dirty = false;
      b.click();
      await wait(30);
      return (built.length === 1 && built[0].image?.id === x.id && !$("#modal").open) || `opened ${JSON.stringify(built)}`;
    } finally { back(); MODAL.dirty = false; S.images = S.images.filter((o) => o.id !== x.id); if ($("#modal").open) $("#modal").close(); }
  });

  await check("every variant has an Edit button that opens its own workshop: a drawing, a photo, a 3D thing (2026-12-27)", async () => {
    const svg = { id: "selftest-v1", name: "Drawing", kind: "svg", file: "media/images/library/a.svg", url: "logo.svg", variants: [{ id: "v-a", name: "Night", file: "media/images/library/b.svg", url: "logo.svg" }], tags: [] };
    const photo = { id: "selftest-v2", name: "Photo", kind: "picture", file: "media/images/library/a.jpg", url: "a.jpg", variants: [{ id: "v-b", name: "Cut", file: "media/images/library/b.png", url: "b.png" }], tags: [] };
    const prop = { id: "selftest-v3", name: "Crate", kind: "picture", file: "media/images/library/c.png", url: "c.png", model: "media/images/models/c.glb", variants: [{ id: "v-c", name: "Broken", file: "media/images/library/d.png", url: "d.png", model: "media/images/models/d.glb" }], tags: [] };
    const went = [], back = stand(["needAddOn"], [(id) => ({ editModel: (x, v) => went.push([id, x.id, v?.id || ""]), drawBoard: (mode, o) => went.push([id, o.edit.id, o.variant?.id || ""]) })]), out = [];
    try {
      for (const x of [svg, photo, prop]) {
        const box = document.createElement("div"); box.innerHTML = variantsPanel(x);
        const cards = $$(".vr-card[data-v]", box), without = cards.filter((c) => !$(".vr-edit", c)).length;
        if (cards.length !== 2 || without) out.push(`“${x.name}”: ${without} of ${cards.length} without Edit`);
        if (x !== photo) for (const v of variantsOf(x)) await makerOf(x, v).open();
      }
      if (JSON.stringify(went) !== JSON.stringify([["drawing-desk", "selftest-v1", ""], ["drawing-desk", "selftest-v1", "v-a"], ["3d-player", "selftest-v3", ""], ["3d-player", "selftest-v3", "v-c"]])) out.push(`opened ${JSON.stringify(went)}`);
    } finally { back(); }
    return !out.length || out.join("; ");
  });
}
