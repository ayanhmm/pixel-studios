// Platform wide bug fixes, sixth round (2026-12-20, the owner, with what testing PRs #8 to #29 found): the Workflows diagram's
// ＋ (adds after the picked step, in between when it leads on, Paste from clipboard), its Prompts tab, Run buttons that follow
// the alerts, the Auto-pilot top bar naming the section picked, and Remove all filters (a hover "?" pop-up covered it).
import { wait, stand } from "./helpers.js";

// a stand-in workflow on a stand-in diagram: nothing is saved (the save timer is cleared), and WF is put back after
async function onStandIn(fn) {
  const keep = { cur: WF.cur, on: WF.on, sel: WF.sel, link: WF.link, alerts: WF.alerts, ptab: WF.ptab, ver: WF.ver, saved: WF.savedVer, dirty: WF.dirty };
  const host = document.createElement("div");
  host.innerHTML = `<div id="wf-canvas" class="wf-canvas" tabindex="0"><svg id="wf-svg"></svg></div><aside id="wf-panel" class="wf-panel"></aside>`;
  document.body.append(host);
  try {
    WF.cur = { id: "selftest-wf6", name: "Check", inputs: [], nodes: [{ id: "n1", kind: "start", name: "Start", x: 60, y: 60 }, { id: "n2", kind: "step", name: "Plan", x: 290, y: 60, instruction: "Plan it.", groups: ["reading"], models: [], guides: [], inputs: [], output: [] }], links: [{ from: "n1", to: "n2" }] };
    WF.on = true; WF.sel = new Set(); WF.link = -1; WF.alerts = []; WF.ptab = {};
    return await fn(host);
  } finally { clearTimeout(WF.saveTimer); Object.assign(WF, { cur: keep.cur, on: keep.on, sel: keep.sel, link: keep.link, alerts: keep.alerts, ptab: keep.ptab, ver: keep.ver, savedVer: keep.saved, dirty: keep.dirty }); host.remove(); }
}

export default async function (check) {
  const wf = () => typeof WF !== "undefined" && typeof wfPlusAt === "function";

  await check("Workflows: ＋ on a step that leads on goes in between (later nodes move right), names don't repeat, and the ＋ menu's choices add nodes (2026-12-20)", () => !wf() || onStandIn(async (host) => {
    WF.sel = new Set(["n1"]);
    const at = wfPlusAt(WF.cur);
    wfAdd("step", "n1"); clearTimeout(WF.saveTimer);
    const a = WF.cur.nodes.find((n) => n.name === "New step");
    const links = WF.cur.links.map((l) => `${l.from}>${l.to}`).sort().join(" ");
    const moved = WF.cur.nodes.find((n) => n.id === "n2").x === 520;
    wfAdd("step", "n2"); clearTimeout(WF.saveTimer);
    const second = WF.cur.nodes.some((n) => n.name === "New step 2");
    // the ＋ menu: clicking Step adds a node (it threw and added nothing)
    const count = WF.cur.nodes.length, errs = []; let paste = false;
    const onErr = (e) => errs.push(String(e.message || e)); window.addEventListener("error", onErr);
    try {
      WF.sel = new Set(["n2"]); wfPlusMenu("n2");
      paste = !!document.querySelector(".wf-plus-menu [data-add-kind='paste']");
      document.querySelector(".wf-plus-menu [data-add-kind='step']")?.click(); clearTimeout(WF.saveTimer);
      await wait(50);
    } finally { window.removeEventListener("error", onErr); document.querySelector(".wf-plus-menu")?.remove(); }
    const ok = at?.between && links === `n1>${a?.id} ${a?.id}>n2`.split(" ").sort().join(" ") && moved && second && WF.cur.nodes.length === count + 1 && !errs.length && paste;
    return ok || JSON.stringify({ between: at?.between, links, moved, second, added: WF.cur.nodes.length - count, errs, paste });
  }));

  await check("Workflows: nodes pasted after a step go in between it and the next, not on top of the copied ones (2026-12-20)", () => !wf() || onStandIn(async () => {
    WF.cur.nodes.push({ id: "n3", kind: "step", name: "Write", x: 520, y: 60, instruction: "Write it.", groups: ["reading"], models: [], guides: [], inputs: [], output: [] });
    WF.cur.links.push({ from: "n2", to: "n3" });
    WF.sel = new Set(["n3"]); const c = wfCopySel();
    wfPaste(c, "n2"); clearTimeout(WF.saveTimer);
    const copy = WF.cur.nodes.find((n) => n.name === "Write 2");
    const links = WF.cur.links.map((l) => `${l.from}>${l.to}`);
    const ok = copy && links.includes(`n2>${copy.id}`) && links.includes(`${copy.id}>n3`) && !links.includes("n2>n3") && WF.cur.nodes.find((n) => n.id === "n3").x > copy.x;
    return !!ok || JSON.stringify({ copy: copy?.id, links });
  }));

  await check("Workflows: a step's Prompts tab adds, orders and takes out step-wise prompts (2026-12-20)", () => !wf() || onStandIn(async (host) => {
    WF.sel = new Set(["n2"]); WF.ptab.step = "prompts"; wfPanelDraw();
    const tabs = [...host.querySelectorAll("[data-wfptab]")].map((b) => b.dataset.wfptab).join();
    host.querySelector("#wfp-padd")?.click(); host.querySelector("#wfp-padd")?.click(); clearTimeout(WF.saveTimer);
    const tas = [...host.querySelectorAll(".wf-prow textarea")];
    tas[0].value = "first"; tas[0].dispatchEvent(new Event("input")); tas[1].value = "second"; tas[1].dispatchEvent(new Event("input"));
    host.querySelector('.wf-prow [data-pc="down"]')?.click(); clearTimeout(WF.saveTimer);
    const order = (wfNode("n2").prompts || []).join();
    host.querySelectorAll('.wf-prow [data-pc="x"]').forEach(() => host.querySelector('.wf-prow [data-pc="x"]')?.click()); clearTimeout(WF.saveTimer);
    const gone = !("prompts" in wfNode("n2")) || wfNode("n2").prompts === undefined;
    return tabs === "setup,prompts,data,tools" && order === "second,first" && gone || JSON.stringify({ tabs, order, gone });
  }));

  await check("Workflows: Run says to fix the red alerts first while one stands (2026-12-20)", () => !wf() || typeof wfRunTip !== "function" || onStandIn(async () => {
    WF.alerts = [{ level: "must", node: "n2", text: "x" }];
    const red = wfMust() === 1 && /red alerts/.test(wfRunTip());
    WF.alerts = [{ level: "should", node: "n2", text: "x" }];
    const amber = wfMust() === 0 && wfRunTip() === "Start a run";
    return red && amber || JSON.stringify({ red, amber });
  }));

  await check("Auto-pilot: the top bar names the section picked (Agent Chat, Agent Workflows), and the Create button's name is short (2026-12-20)", async () => {
    if (typeof ADDON_PAGES === "undefined" || !ADDON_PAGES.autopilot || typeof wfGo !== "function" || typeof wfOn !== "function") return true;
    go("autopilot");
    for (let i = 0; i < 40 && !document.querySelector("#main nav[data-sections]"); i++) await wait(100);
    if (typeof renderTopbar === "function") renderTopbar();
    const chat = $("#topbar .tb-title")?.textContent || "";
    document.querySelector('[data-apsec="workflows"]')?.click();
    for (let i = 0; i < 50 && !document.querySelector("#wf-new"); i++) await wait(100);
    await wait(150); if (typeof renderTopbar === "function") renderTopbar();
    const flows = $("#topbar .tb-title")?.textContent || "", label = document.querySelector("#wf-new")?.getAttribute("aria-label") || "";
    go("home"); await wait(200);
    return /Auto-pilot · Agent Chat/.test(chat) && /Auto-pilot · Agent Workflows/.test(flows) && (!label || label === "Create: New workflow") || JSON.stringify({ chat, flows, label });
  });

  await check("Filters: a \"?\" pop-up opened by hovering lets clicks through, and the Filters pop-up does not open by itself on the next page (2026-12-20)", async () => {
    const pop = document.getElementById("help-pop");
    if (!pop || typeof fxClearAll !== "function") return true;
    const keep = { hidden: pop.hidden, hover: pop.dataset.hover };
    pop.dataset.hover = "1"; pop.hidden = false;
    const through = getComputedStyle(pop).pointerEvents === "none";
    pop.dataset.hover = ""; const clickable = getComputedStyle(pop).pointerEvents !== "none";
    pop.hidden = keep.hidden; pop.dataset.hover = keep.hover || "";
    // open the pop-up on All generations, then go to another page that has one
    go("all");
    for (let i = 0; i < 40 && !document.querySelector("#main .fx-menu"); i++) await wait(100);
    const m = document.querySelector("#main .fx-menu"); if (!m) return through && clickable || JSON.stringify({ through, clickable });
    m.open = true; await wait(50);
    go("catalog");
    for (let i = 0; i < 40 && !(location.pathname === "/catalog" && document.querySelector("#main .fx-menu")); i++) await wait(100);
    const leaked = !!document.querySelector("#main .fx-menu[open]");
    go("home"); await wait(200);
    return through && clickable && !leaked || JSON.stringify({ through, clickable, leaked });
  });

  await check("Filters: Remove all filters turns off Created, Project and Status on All generations (2026-12-20)", async () => {
    if (typeof fxClearAll !== "function") return true;
    go("all");
    for (let i = 0; i < 40 && !document.querySelector("#main .fx-menu"); i++) await wait(100);
    const picks = [...document.querySelectorAll("#main .fx-menu .fx-pick")];
    if (!picks.length) { go("home"); return true; }
    for (let i = 0; i < picks.length; i++) {
      const row = document.querySelectorAll("#main .fx-menu .fx-pick")[i], opts = row?.querySelectorAll(".fx-opt");
      if (opts && opts.length > 1) { opts[opts.length - 1].click(); await wait(300); }
    }
    const on = fxActive($("#main")).length;
    await fxClearAll(); await wait(300);
    const left = fxActive($("#main")).map((x) => x.key), q = location.search;
    go("home"); await wait(200);
    return on > 0 && !left.length && !/filters=/.test(q) || JSON.stringify({ on, left, q });
  });

  // a CSS rule with this selector (any order of spaces) and this text in its body, in the page's own style sheets
  const ruleHas = (sel, body) => [...document.styleSheets].some((sh) => { try { return [...sh.cssRules].some((r) => (r.selectorText || "").replace(/\s+/g, " ").includes(sel) && r.style.cssText.includes(body)); } catch (e) { return false; } });

  await check("Template editor: a pressed ▶ keeps its place (so the click reaches it), pop-ups sit in the window, and the long Staging names wrap (2026-12-20)", () => {
    const play = ruleHas(".tp-pv:not(.on) .tp-pv-play:not(:disabled):active", "translate(-50%");
    const modal = ruleHas("#modal:modal", "position: fixed");
    const tabs = ruleHas(".stage-side .tpe-txt b", "white-space: normal");   // (2026-12-24) they are down the side now: the long name wraps
    return play && modal && tabs || JSON.stringify({ play, modal, tabs });
  });

  await check("Template editor: a preview waits for its add-on parts (explainer blocks) before it draws (2026-12-20)", async () => {
    if (typeof wirePreviewBox !== "function" || typeof previewBox !== "function") return true;
    const host = document.createElement("div"); host.innerHTML = previewBox("x"); document.body.append(host);
    const box = host.firstElementChild, keep = window.tplPreview, calls = [];
    let open; const ready = new Promise((r) => { open = r; });
    window.tplPreview = (...a) => calls.push(a);
    try {
      wirePreviewBox(box, () => [{}, { explainers: [1] }, null, 3, [], ready]);
      box.querySelector(".tp-pv-play").click();
      await wait(30); const early = calls.length;
      open(); await wait(30); const late = calls.length;
      return early === 0 && late === 1 && calls[0][2].explainers?.length === 1 || JSON.stringify({ early, late });
    } finally { window.tplPreview = keep; host.remove(); }
  });

  await check("Clips editor: the scene's template editor is drawn in its box under the video (not a pop-up), and a draft stays when the page is drawn again (2026-12-20)", async () => {
    const r = (S.reels || []).find((x) => x.project_id && x.stage !== "script" && (x.clips || []).some((c) => tplOf(c.template_effective)));
    if (!r) return true;   // no such video in this install
    const was = RE.btab, c = r.clips.find((x) => tplOf(x.template_effective));
    RE.btab = "scenes"; RE.sel = c.id; go(r.project_id, r.id); KEEP_OPEN.add("re-tpl-sec"); render();   // (2026-12-24) the editor is in a section that folds: opened first
    for (let i = 0; i < 60 && !document.querySelector("#main .stp-inline .tpe-grid"); i++) await wait(100);
    const box = document.querySelector("#main .stp-inline"), grid = !!box?.querySelector(".tpe-grid"), modalOpen = $("#modal").open;
    let kept = true;
    if (grid) { STP_KEEP[c.id].dirty = true; render(); kept = document.querySelector("#main .stp-inline")?.classList.contains("dirty") && !document.querySelector("#main .stp-inline .stp-save").disabled; delete STP_KEEP[c.id]; render(); }
    KEEP_OPEN.delete("re-tpl-sec"); RE.btab = was; go("home"); await wait(200);
    return grid && !modalOpen && kept || JSON.stringify({ box: !!box, grid, modalOpen, kept });
  });

  await check("Script tab: the writing desk is drawn on the page; a change shows Save, outlives a redraw, Save sends it, and after it nothing is left to save (2026-12-20)", async () => {
    if (typeof writingDesk !== "function" || typeof WD_LIVE === "undefined") return true;
    const r = { id: "selftest-desk-inline", title: "Desk check", script: "Scene 1: Hello\nVO: one two" }, sent = [];
    // the first save fails (leaving the desk saves, so the redraw below sends one): what was typed must stay, unsaved
    let fail = true;
    const back = stand(["call", "refresh"], [async (m, u, b) => { if (b && "script" in b) { if (fail) { fail = false; throw new Error("offline"); } sent.push(b.script); } return {}; }, async () => {}]);
    const host = document.createElement("div"); host.className = "wd-inline"; document.body.append(host);
    try {
      localStorage.removeItem("desk:" + r.id); writingDesk(r, host); await wait(30);
      const drawn = !!host.querySelector(".wd-doc .dl") && host.querySelector(".wd-save").disabled;
      host.querySelector(".wd-doc").focus(); host.querySelector('[data-ins="pause"]').click(); await wait(200);
      const dirty = host.classList.contains("dirty") && !host.querySelector(".wd-save").disabled;
      host.innerHTML = ""; await wait(150); writingDesk(r, host); await wait(30);
      const kept = host.querySelector(".wd-doc").textContent.includes("[pause 0.6]") && host.classList.contains("dirty");
      host.querySelector(".wd-save").click(); await wait(100);
      const saved = sent.some((t) => t.includes("[pause 0.6]"));
      host.innerHTML = ""; writingDesk(r, host); await wait(30);   // the page drawn again after the save: nothing left to save
      const clean = !host.classList.contains("dirty") && host.querySelector(".wd-save").disabled && r.script.includes("[pause 0.6]");
      return drawn && dirty && kept && saved && clean || JSON.stringify({ drawn, dirty, kept, saved, clean });
    } finally { back(); host.remove(); delete WD_LIVE[r.id]; localStorage.removeItem("desk:" + r.id); }
  });

  await check("Workshop groups: every page of a group shows one row, the main page and its sections first, then each other page and its sections (2026-12-20)", () => {
    if (typeof wsGroupTabs !== "function" || !wsHostHere("3d-player")) return true;   // the 3D player isn't installed here
    const was = prefs.wsSecs ? JSON.parse(JSON.stringify(prefs.wsSecs)) : undefined;   // the real save runs: put back after
    try {
      prefs.wsSecs = { "3d-characters": ["Build a 3D character"] };
      const host = wsGroupTabs("3d-player", ["Import a 3D model"]), member = wsGroupTabs("3d-characters", ["Build a 3D character"]);
      const hostOk = host.me === wsPageName("3d-player") && host.after.includes('data-wslink="3d-characters"') && host.after.includes('data-wssec="Build a 3D character"');
      const memberOk = member.me === "3D character maker" && member.before.includes('data-wslink="3d-player"') && member.before.includes('data-wssec="Import a 3D model"') && !member.after;
      return hostOk && memberOk || JSON.stringify({ host, member });
    } finally { if (was === undefined) delete prefs.wsSecs; else prefs.wsSecs = was; savePrefs(); }
  });

  await check("Status counts follow Project and Created: each choice counts what picking it would show (2026-12-20)", () => {
    const key = "selftest-counts", now = new Date().toISOString(), old = new Date(Date.now() - 400 * 864e5).toISOString();
    // a: counted; b: older than the week; c: counted (not On); d: another project's (keep leaves it out)
    const items = [{ id: "a", made: now, on: true }, { id: "b", made: old, on: true }, { id: "c", made: now, on: false }, { id: "d", made: now, on: true }];
    const was = prefs["created:" + key];
    try {
      prefs["created:" + key] = { r: "week" };
      const c = cardControls(key, { a: ["A", () => 0] }, { all: ["All", () => true], on: ["On", (x) => x.on] }, items, () => "", "", { keep: (x) => x.id !== "d" });
      const ok = /All \(2\)/.test(c.html) && /On \(1\)/.test(c.html);
      return ok || c.html.match(/<option[^>]*>[^<]*/g)?.join(" | ");
    } finally { if (was === undefined) delete prefs["created:" + key]; else prefs["created:" + key] = was; }
  });

  await check("Workflows: Tidy puts a node that Start doesn't reach in a row under the diagram, not past its right edge (2026-12-20)", () => {
    if (typeof wfTidy !== "function") return true;
    const w = { nodes: [{ id: "s", kind: "start", x: 0, y: 0 }, { id: "a", kind: "step", x: 0, y: 0 }, { id: "b", kind: "step", x: 0, y: 0 }, { id: "z", kind: "step", x: 900, y: 0 }], links: [{ from: "s", to: "a" }, { from: "s", to: "b" }] };
    wfTidy(w);
    const at = Object.fromEntries(w.nodes.map((n) => [n.id, [n.x, n.y]]));
    return at.z[0] === 60 && at.z[1] > Math.max(at.a[1], at.b[1]) && at.a[0] === 290 || JSON.stringify(at);
  });

  await check("Site Settings: one height for every category, so the dialog doesn't jump as you move between them (2026-12-20)", () => {
    const has = [...document.styleSheets].some((sh) => { try { return [...sh.cssRules].some((r) => r.selectorText === ".ss-wrap" && /clamp\(/.test(r.style.height)); } catch { return false; } });
    return has || "no fixed height on .ss-wrap";
  });
}
