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
  await check("setting rows: the slider and its number follow each other, and given values are held to what is allowed", async () => {
    const box = document.createElement("div"), params = [{ key: "a", label: "A", min: 1, max: 5, step: 1, def: 2, integer: true }, { key: "b", label: "B", options: ["x", "y"], def: "x" }, { key: "c", label: "C", type: "color", def: "#112233" }];
    const values = heldValues(params, { a: 99, b: "z", c: "red" }), told = [];
    if (JSON.stringify(values) !== '{"a":5,"b":"x","c":"#112233"}' || heldValues(params, { a: "" }).a !== 2 || heldValues(params, { a: 3.4 }).a !== 3) return JSON.stringify(values);
    box.innerHTML = settingRows(params, values); wireSettingRows(box, values, (k) => told.push(k));
    const slider = box.querySelector("[data-k=a]"), number = box.querySelector("[data-n=a]");
    slider.value = 3; slider.oninput(); const followed = number.value === "3" && values.a === 3;
    number.value = 9; number.onchange();
    return (followed && slider.value === "5" && number.value === "5" && values.a === 5 && told.join() === "a,a") || `${followed} ${slider.value} ${number.value} ${values.a} ${told}`;
  });
  await check("a Workshop page: its buttons run, a card's button gets its own thing, a filled-in name gives way to a typed one", async () => {
    const main = document.createElement("div"), seen = [], items = [{ id: "one", name: "<b>One", url: "a.svg" }, { id: "two", name: "Two", url: "b.svg" }];
    const list = { html: items.map((x) => madeCard(x, { badge: "kind", actions: cardButtons([false, ["t-open", "Open", "a tip"]]) })).join(""), wire: () => seen.push("wired") };
    workshopPage(main, { title: "T", about: "what", buttons: [{ cls: "t-new", label: "New", run: () => seen.push("new") }, { cls: "t-off", label: "Off", off: true, run() {} }], list, items, acts: { ".t-open": (x) => seen.push(x.id) } });
    main.querySelector(".t-new").click(); main.querySelectorAll(".t-open")[1].click();
    const name = document.createElement("input"), named = suggestName(name); named("first"); named("second");
    const filled = name.value; name.value = "mine"; name.dispatchEvent(new Event("input")); named("third");
    return (seen.join() === "wired,new,two" && main.querySelector(".t-off").hidden && !main.querySelector(".ws-name b") && filled === "second" && name.value === "mine") || `${seen} ${filled} ${name.value}`;
  });
  await check("a movement file fills Details with its own name and tags", async () => {
    const root = await opened(() => svgImportMoveDialog()), box = root.querySelector("[name=file]"), dt = new DataTransfer();
    dt.items.add(new File([SVG_MOVE_EXAMPLE], "wave.json", { type: "application/json" }));
    box.files = dt.files; box.dispatchEvent(new Event("change", { bubbles: true }));
    for (let i = 0; i < 40 && !detailsOf(root).name; i++) await wait(50);   // (the file is read a moment later, longer on a busy computer)
    const d = detailsOf(root), say = root.querySelector(".svgm-preview").textContent;
    await shut();
    return (d.name === "Wave hello" && d.tags.join() === "2d,movement,drawn,wave" && say.includes("1 step on arm-r")) || `${JSON.stringify(d)} ${say}`;
  });

  await check("one bar over the cards on Templates, blocks, Movements, Poses, Movable aspects, Motion effects, Smart overlays and Thumbnails: it searches, sorts and keeps its tags", async () => {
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
  await check("no add-on's style takes a name the core already styles (the world builder once squeezed the writing desk that way)", () => {
    const names = (core) => { const got = new Set(); for (const s of document.styleSheets) { if (!s.href || s.href.includes("/addons/") === core || s.href.includes("section-shading")) continue;
      const walk = (rules) => { for (const r of rules) { if (r.cssRules?.length) walk(r.cssRules); (r.selectorText || "").split(",").forEach((x) => { const m = x.trim().match(/^\.([a-z][\w-]*)$/); if (m) got.add(m[1]); }); } };
      try { walk(s.cssRules); } catch { /* another site's sheet */ } } return got; };
    const mine = names(true), both = [...names(false)].filter((n) => mine.has(n));
    return !both.length || "in the core and in an add-on: " + both.join(", ");
  });
  await check("the writing desk: the text has most of the room", async () => {
    const root = await opened(() => writingDesk({ id: "selftest-room", title: "Room", script: "" })), w = root.querySelector(".wd-editor")?.getBoundingClientRect().width || 0, all = root.querySelector(".wd-main")?.getBoundingClientRect().width || 1;
    await shut(); localStorage.removeItem("desk:selftest-room");
    return w > all * 0.6 || `${Math.round(w)} of ${Math.round(all)} px`;
  });
  await check("text sizes and corners in the styles come from the one scale, not from numbers of their own", () => {
    const own = [];
    const walk = (rules) => { for (const r of rules) { if (r.cssRules?.length) walk(r.cssRules); if (!r.style || r.style.getPropertyValue("font")) continue;   // (Safari writes the short "font" as its parts)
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
  await check("folders on the left: all cards at first, a folder shows only its own, and an empty one says so", () => {
    const main = document.querySelector("#main"), was = prefs["selftestShelf"], host = document.createElement("div"); main.append(host);
    const items = [{ id: "a", f: "One" }, { id: "b", f: "Two" }, { id: "c", f: "One" }], draw = () => {
      const s = sideFolders({ key: "selftest", page: "selftest", all: { name: "All", icon: "folder" }, items, folderOf: (x) => x.f, card: (x) => `<i class="x-card">${x.id}</i>`,
        folders: ["One", "Two", "<b>Three"].map((f) => ({ id: f, name: f, pic: folderPic("folder"), empty: f === "<b>Three" ? sfEmpty({ icon: "folder", title: "Empty" }) : "" })) });
      host.innerHTML = s.html; s.wire(draw); };
    const seen = () => [...host.querySelectorAll(".x-card")].map((x) => x.textContent).join(""), press = (n) => host.querySelectorAll(".sf-item")[n].click();
    try {
      delete prefs["selftestShelf"]; draw(); const all = seen(); press(1); const one = seen(); press(3); const none = !!host.querySelector(".sf-empty") && !host.querySelector(".sf-name b");
      return (all === "abc" && one === "ac" && none) || `${all} ${one} ${none}`;
    } finally { if (was === undefined) delete prefs["selftestShelf"]; else prefs["selftestShelf"] = was; savePrefs(); host.remove(); }
  });
  await check("the voice studio's and the world builder's side menus: a symbol and a name each, and the open one's settings", async () => {
    const bad = [], look = async (name, open) => { await open(); for (let i = 0; i < 40 && !document.querySelector("#modal-body .mk-side .re-tab"); i++) await wait(50);
      const tabs = [...document.querySelectorAll("#modal-body .mk-sided > .mk-side .re-tab")]; if (tabs.length < 5 || tabs.some((t) => !t.querySelector("svg") || !t.textContent.trim())) bad.push(`${name}: ${tabs.length}`);
      tabs[1]?.click(); await wait(50); if (document.querySelectorAll("#modal-body .mk-side .re-tab.on").length !== 1) bad.push(`${name}: picked`); MODAL.dirty = false; document.querySelector("#modal").close(); };
    if (typeof voiceStudio === "function" && installed("voice-studio")) await look("voice", () => voiceStudio({ title: "a check" }));
    if (typeof WD_KITS !== "undefined" && WD_KITS["basic-world"]) await look("world", () => ADDONS["basic-world"].build());
    return !bad.length || bad.join("; ");
  });
}
