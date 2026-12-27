// Page checks (2026-12-24): the one "?" button, the default text box style, and Staging's parts down the side in both editors.
import { stand } from "./helpers.js";
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

export default async function (check) {
  await check("every ? is the shared button: a real button, or a stand-in where a button can't go", () => {
    const box = document.createElement("div"); box.innerHTML = help('Say "this" & <that>', { label: "About it", cls: "x" }) + help("b", { inside: true });
    const [a, b] = box.children;
    return a.tagName === "BUTTON" && a.className === "help-i x" && a.dataset.help === 'Say "this" & <that>' && a.getAttribute("aria-label") === "About it" && b.tagName === "SPAN" && b.getAttribute("role") === "button" && b.tabIndex === 0 || box.innerHTML;
  });
  await check("Site Settings: a click on the ? beside Text boxes shows what it says", async () => {
    siteSettings({ group: "appearance" }); await wait(50);
    try {
      const q = document.querySelector("[data-ss=boxes] .help-i"); if (!q) return "no ?";
      q.click(); return !HELP_POP.hidden && /Quiet mix is the default/.test(HELP_POP.textContent) || HELP_POP.textContent;
    } finally { HELP_POP.hidden = true; document.querySelector("#modal").close(); }
  });
  await check("text boxes are Quiet mix until another style is picked", () => {
    const root = document.documentElement, was = root.dataset.boxes;
    try { applyBoxes(); const none = root.dataset.boxes; applyBoxes("classic"); const classic = root.dataset.boxes; applyBoxes("bar"); return none === "quiet" && classic === undefined && root.dataset.boxes === "bar"; }
    finally { applyBoxes(was || "classic"); }
  });
  await check("Staging: its four parts are down the side in a template's editor and a scene's, the picked one in the middle", () => {
    const t = TPL().templates.find((x) => x.id === "two-characters") || TPL().templates[0], out = [];
    for (const mode of ["template", "scene"]) for (const [k, name] of STAGE_TABS) {
      const box = document.createElement("div");
      box.innerHTML = tplEditorGrid({ mode, base: t, st: { slots: { ...t.slots }, settings: {}, cast: null, sfx: [], elements: [] }, ro: false, ui: { stab: k }, content: () => null });
      const on = box.querySelectorAll(".stage-side .on");
      if (box.querySelectorAll(".stage-side [data-stab]").length !== 4 || on.length !== 1 || on[0].dataset.stab !== k || !box.querySelector(".stage-main .re-pane-h").textContent.includes(name)) out.push(mode + " " + k);
    }
    return !out.length || out.join();
  });
  await check("Element-wise: a scene's characters and things are picture cards, with one row of tabs and no empty box", () => {
    const t = TPL().templates.find((x) => x.id === "two-characters") || TPL().templates[0], out = [];
    for (const [who, ccomp, tabs] of [["c0", "", "pic var look cuts motion moves"], ["t0", "motion", "pic var look motion moves"]]) {
      const box = document.createElement("div"), ui = { stab: "element", ctab: who, ccomp }, onPic = !ccomp;
      box.innerHTML = tplEditorGrid({ mode: "scene", base: t, st: { slots: { ...t.slots }, settings: {}, cast: null, sfx: [], elements: [] }, ro: false, ui, content: () => ({ chars: [{ url: "data:image/gif;base64,R0lGODlhAQABAAAAACw=" }], things: [] }), layers: { all: () => ({}), nameOf: () => "👤 Asha" } });
      const got = [...box.querySelectorAll("[data-ccomp]")].map((b) => b.dataset.ccomp).join(" ");
      if (got !== tabs || box.querySelector(".cast-pic").hidden === onPic || box.querySelector(".cast-own").hidden !== onPic) out.push(who + ": " + got);
      const c0 = box.querySelector(".cast-who[data-who=c0]"), t0 = box.querySelector(".cast-who[data-who=t0]");
      if (c0.querySelector("b").textContent !== "Asha" || !c0.querySelector("img") || !/No picture yet/.test(t0.textContent) || !box.querySelector(`.cast-who.on[data-who=${who}]`)) out.push(who + " cards");
    }
    return !out.length || out.join();
  });
  await check("Element-wise: the column on the left shows five and scrolls to the rest, with the picked one in sight", () => {
    const t = TPL().templates.find((x) => x.id === "two-characters") || TPL().templates[0], root = document.createElement("div"); root.style.width = "1000px"; document.body.append(root);
    try {
      const st = { slots: { ...t.slots }, settings: {}, cast: { characters: [{}, {}, {}], things: { count: 5 } }, sfx: [], elements: [], bg_motion: [] }, ui = { stab: "element", ctab: "t4", ccomp: "" };
      const ed = { mode: "template", base: t, st, ro: false, ui, content: () => null, redraw() {}, changed() {} };
      root.innerHTML = tplEditorGrid(ed); wireTplEditor(root, ed);
      const col = root.querySelector(".cast-whos"), box = col.getBoundingClientRect(), on = col.querySelector(".on").getBoundingClientRect(), first = col.querySelector(".cast-who").getBoundingClientRect();
      const five = Math.floor((col.clientHeight + 6) / (first.height + 6)), seen = on.top >= box.top - 1 && on.bottom <= box.bottom + 1, left = innerWidth <= 800 || box.right <= root.querySelector(".cast-main").getBoundingClientRect().left;
      ed.pv?.stop();
      return five === 5 && col.children.length === 8 && col.scrollHeight > col.clientHeight && seen && left || JSON.stringify({ five, n: col.children.length, seen, left });
    } finally { root.remove(); }
  });
  await check("Video style, in Camera's side menu, opens its box; a pick goes into the draft and the preview, and without the add-on it says who to ask", () => {
    const t = TPL().templates.find((x) => x.id === "story-card") || TPL().templates[0], root = document.createElement("div"), out = [], was = ADDONS["video-styles"];
    document.body.append(root);
    try {
      for (const gone of [false, true]) {
        if (gone) delete ADDONS["video-styles"];
        const st = { slots: { ...t.slots }, settings: {}, cast: null, sfx: [], elements: [], bg_motion: [], video_style: "", video_style_settings: {} };
        const ed = { mode: "template", base: t, st, ro: false, ui: { slot: "video_style" }, content: () => null, redraw() {}, changed() {} };
        root.innerHTML = tplEditorGrid(ed); wireTplEditor(root, ed);
        const last = root.querySelector('.tpe-iside [data-side="video_style:"]'), lit = [...root.querySelectorAll(".tpe-grid > .tpe-parts:not(.tpe-iside) .tpe-part.on")].map((x) => x.dataset.part).join();
        if (!last?.classList.contains("on") || lit !== "camera") out.push(`not picked in Camera's menu (${lit})`);
        // (a page without the add-on, or where another check stood in for it, has no box to pick in: it says who to ask)
        if (gone || !was?.editorPane) { if (!root.querySelector(".tpe-style-pane .vst-missing")) out.push("no contact-admin box without the add-on"); }
        else {
          const pick = root.querySelector(".tpe-style-pane .vst-pick"), id = [...pick.options].map((o) => o.value).find((v) => v && v !== "none");
          pick.value = id; pick.dispatchEvent(new Event("change"));
          if (st.video_style !== id || !root.querySelector(".tpe-style-pane [data-vst]")) out.push("a pick doesn't reach the draft or show its controls");
          if (tpeStyleSettings(ed).video_style?.id !== id) out.push("the preview doesn't draw with it");
          if (!last.isConnected || !last.classList.contains("own") || !root.querySelector('.tpe-grid > .tpe-parts [data-part="camera"].own')) out.push("no dot once picked");
        }
        ed.pv?.stop();
      }
    } finally { if (was) ADDONS["video-styles"] = was; root.remove(); }
    return !out.length || out.join("; ");
  });
  await check("Smart overlays: each folds to one line, one you add opens, and what's folded is still saved", async () => {
    if (typeof xbScenePanel !== "function") return true;
    const host = document.createElement("div"); document.body.append(host);
    const b = XB_BLOCKS[0], back = stand(["fetch"], [async () => ({ ok: true, status: 200, json: async () => ({}), text: async () => "{}", headers: new Headers() })]);
    try {
      const c = { id: "c-selftest", narration: "one two" }, r = { id: "r-selftest", title: "T", clips: [c], explainers: { [c.id]: [{ block: b.id, data: JSON.parse(JSON.stringify(b.sample || {})) }] } };
      xbScenePanel(host, r, c, 0);
      const first = host.querySelector(".xb-item"), folded = first.tagName === "DETAILS" && !first.open && first.querySelector("summary").textContent.includes(b.name);
      const add = host.querySelector(".xb-add"); add.value = b.id; add.dispatchEvent(new Event("change", { bubbles: true }));
      const now = [...host.querySelectorAll(".xb-item")], items = [{ block: b.id }, { block: b.id }]; xbReadItems(host, items);
      const when = now[0].querySelector(".xb-when"); when.value = "word:1"; when.dispatchEvent(new Event("change", { bubbles: true }));
      if (!/On “two”/.test(now[0].querySelector("summary").textContent)) return "its line: " + now[0].querySelector("summary").textContent;
      await wait(700);   // (it saves a moment after a change)
      return folded && now.length === 2 && !now[0].open && now[1].open && Object.keys(items[0].data || {}).length > 0 || JSON.stringify([folded, now.map((x) => x.open), items]);
    } finally { back(); host.remove(); }
  });
}
