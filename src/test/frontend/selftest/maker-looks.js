// Page checks: the makers' windows after 2026-12-26 (owner: Details must not look like part of the editing tools; the voice, music and
// drawing windows laid out anew). Nothing is saved here.
import { wait } from "./helpers.js";

const body = () => document.querySelector("#modal-body");
const shut = async () => { MODAL.dirty = false; document.querySelector("#modal")?.close?.(); await wait(30); };

export default async function (check) {
  const opened = async (open) => { await open(); await wait(150); return body(); };
  await check("each maker's tools are one card, and its Details one other card below", async () => {
    const bad = [];
    for (const [name, open] of [["Sound from text", () => sfxrMaker()], ["a music bed", () => musicBed()], ["movement with sliders", () => svgSkeletonMoveDialog()],
      ["movement from poses", () => svgPoseMoveDialog()], ["movement file", () => svgImportMoveDialog()], ["SVG code", () => svgCodeDialog()], ["Build from skeleton", () => characterBuilder()]]) {
      const root = await opened(open), det = root.querySelectorAll(".dt-board");
      if (root.querySelectorAll(".mk-tools").length !== 1 || det.length !== 1 || root.querySelector(".mk-tools .dt-board") || !det[0].querySelector(".dt-name")) bad.push(name);
      await shut();
    }
    return !bad.length || bad.join(", ");
  });
  await check("Sound from text: a slider writes its number into the text, the text moves the slider", async () => {
    const root = await opened(() => sfxrMaker({ start: { wave_type: 0, p_base_freq: 0.3 } })), text = root.querySelector(".sf-text");
    root.querySelector('.sf-wave[data-w="2"]').click();
    const wave = JSON.parse(text.value).wave_type;
    text.value = '{"wave_type": 3, "p_base_freq": 0.9}'; text.dispatchEvent(new Event("input", { bubbles: true }));
    const on = root.querySelector('.sf-wave[aria-pressed="true"]').dataset.w, at = root.querySelector(".sf-sls input[type=range]").value;
    await shut();
    return (wave === 2 && on === "3" && Number(at) > 0.8) || `${wave} ${on} ${at}`;
  });
  await check("a movement file fills Details with its own name and tags", async () => {
    const root = await opened(() => svgImportMoveDialog()), box = root.querySelector("[name=file]"), dt = new DataTransfer();
    dt.items.add(new File([SVG_MOVE_EXAMPLE], "wave.json", { type: "application/json" }));
    box.files = dt.files; box.dispatchEvent(new Event("change", { bubbles: true }));
    for (let i = 0; i < 40 && !detailsOf(root).name; i++) await wait(50);   // (the file is read a moment later, longer on a busy computer)
    const d = detailsOf(root), say = root.querySelector(".svgm-preview").textContent;
    await shut();
    return (d.name === "Wave hello" && d.tags.join() === "wave" && say.includes("1 step on arm-r")) || `${JSON.stringify(d)} ${say}`;
  });

  await check("one bar over the cards on Templates, blocks, Movements, Poses, Movable aspects, Motion effects, Explainer blocks and Thumbnails: it searches, sorts and keeps its tags", async () => {
    const key = "selftest-list", items = [{ name: "Beta", tags: ["x"] }, { name: "Alpha", tags: ["y"] }, { name: "Gamma", tags: ["x"] }], bad = [];
    const names = () => searchedList(key, items, { textOf: (a) => [a.name], tagsOf: (a) => a.tags }).list.map((a) => a.name).join();
    const sortWas = prefs["ls-sort:" + key];
    try {
      if (names() !== "Beta,Alpha,Gamma") bad.push("as given: " + names());
      prefs["ls-sort:" + key] = "az"; if (names() !== "Alpha,Beta,Gamma") bad.push("A–Z: " + names());
      SEARCH[key] = "x -gamma"; if (names() !== "Beta") bad.push("a tag's word, without a name: " + names());
      SEARCH[key] = ""; TAGF[key] = ["y"]; if (names() !== "Alpha") bad.push("a tag: " + names());
    } finally { delete SEARCH[key]; delete TAGF[key]; if (sortWas === undefined) delete prefs["ls-sort:" + key]; }
    for (const p of ["templates", "motion", "movements", "poses", "aspects", "motion-effects", "explainers", ""]) {
      if ((p === "motion-effects" && !installed("motion-effects")) || (p === "explainers" && !installed("explainer-blocks")) || (!p && !installed("cover-maker"))) continue;
      p ? go("templates", p) : go("thumbnails");
      for (let i = 0; i < 40 && document.querySelectorAll("#main .tp-search .f-q").length !== 1; i++) await wait(50);
      const n = document.querySelectorAll("#main .tp-search .f-q").length; if (n !== 1) bad.push(`${p || "thumbnails"}: ${n} bars`);
    }
    go("home");
    return !bad.length || bad.join("; ");
  });
  await check("a style only uses theme colours that exist", () => {
    const text = [...document.styleSheets].flatMap((s) => { try { return [...s.cssRules].map((r) => r.cssText); } catch { return []; } }).join("\n");
    const made = new Set([...text.matchAll(/(--[a-z][\w-]*)\s*:/gi)].map((m) => m[1]));
    const wrong = [...new Set([...text.matchAll(/var\((--(?:bg|panel|line|border|text|muted|accent|ok|warn|bad|stage|on|hover|sec|rv|over|behind|no|size|round)[\w-]*)/g)].map((m) => m[1]))].filter((v) => !made.has(v));
    return !wrong.length || "not in themes-and-basics.css: " + wrong.join(", ");
  });
  await check("text sizes and corners in the styles come from the one scale, not from numbers of their own", () => {
    const own = [];
    const walk = (rules) => { for (const r of rules) { if (r.cssRules?.length) walk(r.cssRules); if (!r.style) continue;
      const t = r.style.cssText, m = t.match(/font-size:\s*[1-9][\d.]*px/) || t.match(/border-[\w-]*radius:[^;]*?(?<![\w-])[1-9][\d.]*px/); if (m) own.push(`${r.selectorText}: ${m[0]}`); } };
    for (const s of document.styleSheets) { try { walk(s.cssRules); } catch { /* another site's sheet */ } }
    return !own.length || own.slice(0, 6).join("; ");
  });
  await check("a drop-down's choices take pairs or named things, mark the picked one and escape what they show", () => {
    const box = document.createElement("select"); box.innerHTML = optionList([["a", "A & B"], ["b", "<b>"]], "b");
    const named = document.createElement("select"); named.innerHTML = optionList([{ id: "x", name: "X" }, { id: "y", name: "Y" }], "y");
    const got = [box.value, box.options[0].text, box.options[1].text, named.value, named.options[0].text].join("|");
    return got === "b|A & B|<b>|y|X" || got;
  });
}
