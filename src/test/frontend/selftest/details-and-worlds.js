// Page checks: the Details section at the bottom of every maker, and the lands of the World maker (2026-12-26).
import { wait } from "./helpers.js";
export default async function (check) {
  await check("Details section: name, tags, description and buttons are drawn once, and read back", () => {
    const box = document.createElement("div");
    box.innerHTML = detailsBoard({ name: "A <b>lamp</b>", tags: "light, home", about: "It glows.", buttons: "<button class=\"x-save\">Save</button>" });
    const d = detailsOf(box), only = document.createElement("div"); only.innerHTML = detailsBoard({ name: "" });
    return (d.name === "A <b>lamp</b>" && d.tags.join() === "light,home" && d.about === "It glows." && box.querySelectorAll(".dt-board .x-save").length === 1 && !box.querySelector("b")
      && !only.querySelector(".dt-about") && !only.querySelector(".tag-in")) || JSON.stringify(d);
  });

  await check("sky colours are real colours at every time of day and in every weather", () => {
    if (typeof wdWeatherOf === "undefined") return true;   // (the 3D player isn't here)
    const bad = [];
    for (const [k, t] of Object.entries(WD_TIMES)) for (const weather of Object.keys(WD_WEATHER)) for (const part of ["top", "bottom", "fog"]) {
      const c = wdWeatherOf(t, weather)[part]; if (!/^#[0-9a-f]{6}$/i.test(c)) bad.push(`${k}, ${weather}: ${part} ${c}`);
    }
    return !bad.length || bad.slice(0, 4).join("; ");
  });

  await check("a smooth 3D world's description opens it again as the same kind of world", async () => {
    if (!WD_KITS_HERE()) return true;
    const spec = { ...WD_KITS["basic-world"].defaults, kit: "basic-world", seed: 9, weather: "snow" }, back = await wdRecipeOf({ id: "none", description: wdDescribe(spec, "A check.") });
    return (back?.kit === "basic-world" && back.seed === 9 && back.weather === "snow") || JSON.stringify(back);
  });

  await check("the camera flight tab plays each flight, and stops when another tab is opened", async () => {
    if (!WD_KITS_HERE()) return true;
    await ADDONS["basic-world"].build({ tab: "flight", spec: { kit: "basic-world", seed: 9, size: 32 } }); await wait(300);
    const root = document.querySelector("#modal-body"), n = root.querySelectorAll(".wd-flight").length, flying = () => !!root.querySelector(".wd-fhost canvas");
    root.querySelector(".wd-fplay").click();
    for (let i = 0; i < 80 && !flying(); i++) await wait(50);
    const on = flying(); root.querySelector('[role="tab"]').click(); await wait(100);
    const off = !flying(); MODAL.dirty = false; document.querySelector("#modal").close();
    return (n === Object.keys(WD_FLIGHTS).length && on && off) || `${n} ${on} ${off}`;
  });

  await check("the cover and watermark desks: settings at the side, the picture beside them, one Details card below", async () => {
    const bad = [];
    for (const [id, tab] of [["cover-maker", "Cover desk"], ["watermarks", "Watermark desk"]]) {
      if (!workshopTool(id) || wsMissing(workshopTool(id))) continue;
      await openWorkshopTool(id, tab);
      const main = document.querySelector("#main");
      for (let i = 0; i < 60 && !main.querySelector(".mk-sided"); i++) await wait(50);
      if (main.querySelectorAll(".mk-side").length !== 1 || !main.querySelector(".mk-pane:not([hidden])") || !main.querySelector("canvas, .wm-canvas") || main.querySelectorAll(".dt-board").length !== 1 || main.querySelector(".mk-sided .dt-board")) bad.push(id);
    }
    return !bad.length || bad.join();
  });

  await check("a slider writes its number beside it, by hand and when it is set", () => {
    const box = document.createElement("div"); box.innerHTML = rangeBox("x-r", 0, 10, 4, { unit: " s", label: "Length" }); document.body.append(box);
    const el = box.querySelector(".x-r"), out = box.querySelector("output"), first = out.value;
    el.value = 7; el.dispatchEvent(new Event("input", { bubbles: true })); const second = out.value; setRange(el, 2.5); box.remove();
    return (first === "4 s" && second === "7 s" && out.value === "2.5 s" && el.getAttribute("aria-label") === "Length") || [first, second, out.value].join();
  });

  await check("sections are shaded in every theme, and Auto's light colours are the light theme's", () => {
    const rules = [...document.styleSheets].filter((x) => /themes-and-basics/.test(x.href || "")).flatMap((x) => [...x.cssRules]);
    const vars = (st) => Object.fromEntries([...st].filter((k) => k.startsWith("--")).map((k) => [k, st.getPropertyValue(k).trim()]));
    const light = rules.find((x) => x.selectorText === ':root[data-theme="light"]'), auto = rules.find((x) => x.media && /prefers-color-scheme: light/.test(x.media.mediaText)), dark = rules.find((x) => x.selectorText === ":root");
    if (!light || !auto || !dark) return "a theme's rule wasn't found";
    const a = vars(light.style), b = vars(auto.cssRules[0].style), d = vars(dark.style), off = [...new Set([...Object.keys(a), ...Object.keys(b)])].filter((k) => a[k] !== b[k]);
    const none = ["--sec-1", "--sec-2", "--sec-3", "--sec-shadow", "--sec-table"].filter((k) => !a[k] || !d[k]);
    return (!off.length && !none.length) || `different: ${off.join()}; missing: ${none.join()}`;
  });

  await check("the library shows a 3D picture's preview picture, and its poster when it has none", () => {
    if (!addOn("3d-player")?.previewField) return true;
    const x = { id: "img-check", name: "Check", url: "user-data/a.png", model: "m.glb" };
    const own = addOn("3d-player").previewField({ ...x, preview_url: "user-data/b.png" }), none = addOn("3d-player").previewField(x);
    return (own.includes("user-data/b.png") && none.includes("user-data/a.png")) || own.slice(0, 200);
  });
}
const WD_KITS_HERE = () => typeof WD_KITS !== "undefined" && !!WD_KITS["basic-world"];
