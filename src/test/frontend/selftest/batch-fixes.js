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

  await check("a closed error box catches no clicks (2026-12-12)", async () => {
    errorBox("selftest: a stand-in error");
    const box = $("#errbox");
    $(".eb-x", box).click();
    await wait(450);
    const cs = getComputedStyle(box), r = box.getBoundingClientRect();
    const under = r.width ? document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2) : null;
    return (cs.display === "none" || cs.pointerEvents === "none") && !box.contains(under) || `display ${cs.display}, pointer-events ${cs.pointerEvents}, under the pointer: ${under?.id || under?.className}`;
  });

  await check("a drawing without lip-sync mouths gets stand-in shapes (2026-12-12)", () => {
    const kf = [], cues = [{ t: 0, shape: "X" }, { t: 0.2, shape: "D" }, { t: 0.5, shape: "F" }, { t: 0.8, shape: "A" }];
    const a = lipFallbackAnims(cues, ["mouth-open", "mouth-closed"], "mouth-closed", 1, kf, "st");
    const b = lipFallbackAnims(cues, ["mouth-closed"], "mouth-closed", 1, [], "st2");
    const none = lipFallbackAnims([], ["mouth-open"], "mouth-closed", 1, [], "st3");
    return (a["mouth-open"] && a["mouth-closed"] && kf.join("").includes("scale(1.08,1)") && kf.join("").includes("scale(0.6,0.62)") && b["mouth-closed"] && !Object.keys(none).length)
      || JSON.stringify({ a, b, none, kf });
  });

  await check("a 3D character built in the maker has Edit character in ✎ Edit (2026-12-12)", async () => {
    const x = { id: "selftest-3d", name: "Selftest 3D", kind: "picture", url: "logo.svg", model: "media/models/selftest.glb", character_spec: { sliders: { age: 30 } }, tags: [] };
    const built = [], back = stand(["needAddOn"], [() => ({ build: (o) => built.push(o) })]);
    S.images = [...(S.images || []), x];
    try {
      mediaEdit("images", x.id);
      await wait(30);
      const b = $("#modal-body .me-edit3d");
      if (!b) return "no 🧍 Edit character";
      b.click();
      await wait(30);
      return (built.length === 1 && built[0].image?.id === x.id && !$("#modal").open) || `opened ${JSON.stringify(built)}`;
    } finally { back(); S.images = S.images.filter((o) => o.id !== x.id); if ($("#modal").open) $("#modal").close(); }
  });
}
