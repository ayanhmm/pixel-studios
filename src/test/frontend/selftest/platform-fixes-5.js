// Platform wide bug fixes, fifth round (2026-12-19, the owner): a connections page's header names its area and task, the
// clips editor's Scene tab without its template buttons (Explainer blocks moved to the template editor's Staging), the
// Template editor box under the clips editor's video, Workshop tabs (3D character maker in the 3D player; Cover maker and
// Watermark maker in the film editor) and Template editor in the Workshop menu, every menu in Filters drawn like the other
// filters (a project picker too), Remove all filters, Created and Status filters, "?" opening on hover, the project page's
// Prompts tab, On/Off choices in Site Settings, and the Workflows diagram's ＋ and tabbed panel.
import { wait } from "./helpers.js";

export default async function (check) {
  await check("a connections page's header names its area and its task (Image generation connections, Video clipping connections)", () => {
    const got = [connTitle({ group: "image", label: "Generation" }), connTitle({ group: "video", label: "Clipping" }), connTitle({ group: "agents", label: "Semantic index" }), connTitle({ group: "x", groupLabel: "Text based", label: "Writing" })];
    return got.join("|") === "Image generation connections|Video clipping connections|AI agent semantic index connections|Text writing connections" || JSON.stringify(got);
  });

  await check("the clips editor's Scene tab has no template buttons (only the hidden one the Template editor box presses), and the box sits under the video", () => {
    const d = document.createElement("div"); d.innerHTML = sceneFields({});
    const tpl = d.querySelector(".sc-tpl-ed"), gone = [".sc-open", ".sc-xb", "[data-sc-tpl]"].filter((s) => d.querySelector(s)).length;
    const words = /Change the template|Background…|Pictures…|Explainer blocks…/.test(d.textContent.replace(/Template editor/g, ""));
    // (2026-12-20) the box holds the editor itself (.stp-inline) for a scene with a template; otherwise it says what it waits for
    const t0 = TPL().templates[0];
    const box = document.createElement("div"); box.innerHTML = reelTplBox(false, { id: "c-x", template_effective: t0?.id });
    const off = document.createElement("div"); off.innerHTML = reelTplBox(true, null);
    const inBox = t0 ? !!box.querySelector(".stp-inline[data-clip='c-x']") : !!box.querySelector(".re-tpl-box:not(.stp-inline)");
    const ok = tpl && tpl.hidden && !gone && !words && inBox && off.querySelector(".re-tpl-box:not(.stp-inline)");
    return !!ok || JSON.stringify({ tpl: !!tpl, hidden: tpl?.hidden, gone, words, inBox, off: !!off.querySelector(".re-tpl-box") });
  });

  await check("the template editor's Staging has an Explainer blocks tab, and a missing add-on shows the contact-admin card there", () => {
    const tab = STAGE_TABS.some(([k]) => k === "xb");
    const d = document.createElement("div"); d.innerHTML = xbStagePane(null);
    const panel = typeof ADDONS["explainer-blocks"]?.panel === "function" || !installed("explainer-blocks");
    const h = document.createElement("div"), was = window.needAddOn; let asked = "";
    try { window.needAddOn = (id) => { asked = id; return null; }; xbMissingCard(h); h.querySelector("button")?.click(); } finally { window.needAddOn = was; }
    const card = h.textContent.includes(ADDON_ASK) && asked === "explainer-blocks";
    return tab && !!d.textContent.trim() && panel && card || JSON.stringify({ tab, text: d.textContent.slice(0, 60), panel, card, asked });
  });

  await check("Workshop: the 3D character maker is a tab of the 3D player and Cover maker and Watermark maker are tabs of the film editor; the menu has Template editor", () => {
    const groups = wsGroupOf("3d-characters")?.[0] === "3d-player" && wsGroupOf("cover-maker")?.[0] === "film-editor" && wsGroupOf("watermarks")?.[0] === "film-editor";
    const items = RAIL_GROUPS.tools(), tpl = items.some((x) => x.label === "Template editor");
    const hidden = ["cover-maker", "watermarks"].every((m) => !wsHostHere("film-editor") || !items.some((x) => x.href === addr("addon", m)));
    return groups && tpl && hidden || JSON.stringify({ groups, tpl, hidden, items: items.map((x) => x.label) });
  });

  await check("a menu in Filters (a project picker too) is drawn as a row with its list, and picking in the list changes the page's own menu", () => {
    const wrap = document.createElement("div");
    wrap.innerHTML = `<label>Project</label><span class="pp-wrap"><select class="f-project"><option value="">All projects</option><option value="a">Alpha</option><option value="b">Beta</option></select><button type="button" class="pp-btn">All projects</button></span>`;
    document.body.append(wrap);
    try {
      const sel = wrap.querySelector("select"), row = document.createElement("div"); let fired = 0;
      sel.addEventListener("change", () => fired++);
      fxSelectRow(row, sel, fxSelectLabel(sel)); wrap.append(row);
      const opts = row.querySelectorAll(".fx-opt"), label = row.querySelector(".fx-lbl")?.textContent;
      opts[2]?.click();
      return opts.length === 3 && label === "Project" && sel.value === "b" && fired === 1 && row.querySelector(".fx-val")?.textContent === "Beta" && !!row.querySelector(".fx-hold select")
        || JSON.stringify({ n: opts.length, label, v: sel.value, fired, val: row.querySelector(".fx-val")?.textContent });
    } finally { wrap.remove(); }
  });

  await check("Remove all filters turns each filter off once (a switch like Semantic search stays off) and the menus go back to their first choice", async () => {
    go("home"); await wait(200);
    const main = $("#main");
    main.innerHTML = `<div class="card"><div class="row"><input type="search" class="f-q"><select class="f-cfilter" aria-label="Status"><option>All</option><option selected>Built</option></select>
      <button type="button" class="f-meaning" aria-pressed="true">Semantic</button></div></div>`;
    const m = main.querySelector(".f-meaning"); let presses = 0;
    // it changes a moment later, like a filter that draws the page again: a loop that doesn't wait would press it twice
    m.onclick = () => { presses++; setTimeout(() => m.setAttribute("aria-pressed", String(m.getAttribute("aria-pressed") !== "true")), 20); };
    await fxClearAll();
    const got = { presses, pressed: m.getAttribute("aria-pressed"), sel: main.querySelector(".f-cfilter").selectedIndex, left: fxActive(main).length };
    go("home"); await wait(200);
    return got.presses === 1 && got.pressed === "false" && got.sel === 0 && got.left === 0 || JSON.stringify(got);
  });

  await check("Created filters a list by when its things were made (today, the last days, or between two dates), and lists with no dates get no Created menu", () => {
    const k = "selftest-created", was = prefs["created:" + k], day = 864e5;
    try {
      const now = new Date().toISOString(), old = new Date(Date.now() - 40 * day).toISOString();
      prefs["created:" + k] = { r: "month" };
      const month = [inCreated(k, { created: now }), inCreated(k, { created: old }), inCreated(k, {})];
      prefs["created:" + k] = { r: "custom", from: "2024-01-01", to: "2024-01-31" };
      const custom = [inCreated(k, { created: "2024-01-31T23:00:00" }), inCreated(k, { created: "2024-02-01T00:00:01" }), inCreated(k, { created: "2023-12-31T23:59:00" })];
      const sorted = sortList(k, [{ name: "a", created: "2024-01-10" }, { name: "b", created: "2024-03-01" }]).map((x) => x.name).join();
      prefs["created:" + k] = { r: "custom", from: "2024-01-31", to: "2024-01-01" };   // the wrong way round: swapped
      const swapped = inCreated(k, { created: "2024-01-15T12:00:00" });
      prefs["created:" + k] = { r: "custom" };   // "Between dates" with no dates yet: nothing left out
      const empty = inCreated(k, {});
      delete prefs["created:" + k];
      const pick = createdPick(k, [{ created: now }]), none = createdPick(k, [{ name: "x" }]);
      const ok = month.join() === "true,false,false" && custom.join() === "true,false,false" && sorted === "a" && /class="f-created"/.test(pick) && /aria-label="Created"/.test(pick) && none === "" && inCreated(k, {}) && swapped && empty;
      return ok || JSON.stringify({ month, custom, sorted, pick: !!pick, none, swapped, empty });
    } finally { if (was === undefined) delete prefs["created:" + k]; else prefs["created:" + k] = was; }
  });

  await check("a list whose filter is about states calls it Status (videos, workflows)", () => {
    const c = cardControls("selftest-status", { a: ["A", () => 0] }, { all: ["All", () => true], built: ["Built", () => true] }, [{}], () => "", "", { filterLabel: "Status" });
    return /aria-label="Status"/.test(c.html) || c.html.slice(0, 200);
  });

  await check("hovering a “?” opens its words, and clicking it then keeps them open", async () => {
    const b = document.createElement("span"); b.className = "help-i"; b.dataset.help = "Selftest help words"; b.textContent = "?";
    document.body.append(b);
    try {
      openHelp(b, true);
      const hover = !HELP_POP.hidden && HELP_POP.dataset.hover === "1" && HELP_POP.textContent.includes("Selftest help words");
      b.click(); await wait(20);
      const pinned = !HELP_POP.hidden && !HELP_POP.dataset.hover;
      return hover && pinned || JSON.stringify({ hover, pinned });
    } finally { HELP_POP.hidden = true; b.remove(); }
  });

  await check("a project's Instructions tab is called Prompts", async () => {
    const p = (S.projects || [])[0]; if (!p) return true;
    go(p.id); await wait(300);
    const tab = $('[data-pj-tab="instructions"]')?.textContent || "";
    go("home"); await wait(200);
    return /^Prompts/.test(tab.trim()) || tab;
  });

  await check("Site Settings' on/off checkboxes show as an On / Off choice that still sets the checkbox", () => {
    const d = document.createElement("div");
    d.innerHTML = `<label class="ap-switch"><input type="checkbox" id="selftest-sw"> Workflows</label>`;
    document.body.append(d);
    try {
      const cb = d.querySelector("input"); let changes = 0; cb.addEventListener("change", () => changes++);
      ssOnOff(d);
      const seg = d.querySelector(".ss-onoff"), [on, off] = seg ? [...seg.querySelectorAll("button")] : [];
      on?.click();
      const after = cb.checked;
      off?.click();
      return !!seg && cb.classList.contains("ss-onoff-cb") && after === true && cb.checked === false && changes === 2 || JSON.stringify({ seg: !!seg, after, now: cb.checked, changes });
    } finally { d.remove(); }
  });

  await check("Workflows: the diagram has a ＋ after the last node (none when read-only), and the panel shows a step's settings in tabs", async () => {
    if (typeof WF === "undefined" || typeof wfPlusAt !== "function") return true;
    const keep = { cur: WF.cur, on: WF.on, sel: WF.sel, link: WF.link, alerts: WF.alerts, ptab: WF.ptab };
    const host = document.createElement("div");
    host.innerHTML = `<svg id="wf-svg"></svg><aside id="wf-panel" class="wf-panel"></aside>`;
    document.body.append(host);
    try {
      WF.cur = { id: "selftest-wf", name: "Check", inputs: [], nodes: [{ id: "n1", kind: "start", name: "Start", x: 60, y: 60 }, { id: "n2", kind: "step", name: "Plan", x: 290, y: 60, groups: [], models: [], guides: [], inputs: [], output: [] }], links: [{ from: "n1", to: "n2" }] };
      WF.on = true; WF.sel = new Set(); WF.link = -1; WF.alerts = []; WF.ptab = {};
      const at = wfPlusAt(WF.cur);
      wfDiagramDraw();
      const plus = !!host.querySelector(".wf-plus[data-plus='n2']");
      WF.sel = new Set(["n2"]); wfPanelDraw();
      const tabs = [...host.querySelectorAll("[data-wfptab]")].map((b) => b.dataset.wfptab).join();
      host.querySelector('[data-wfptab="data"]')?.click();
      const data = /Inputs/.test(host.querySelector("#wf-panel").textContent) && !host.querySelector("#wf-panel textarea[data-f=instruction]");
      WF.cur.built_in = true; wfDiagramDraw();
      const ro = !host.querySelector(".wf-plus");
      return at?.a.id === "n2" && plus && tabs === "setup,prompts,data,tools" && data && ro || JSON.stringify({ at: at?.a.id, plus, tabs, data, ro });
    } finally { Object.assign(WF, keep); host.remove(); }
  });
}
