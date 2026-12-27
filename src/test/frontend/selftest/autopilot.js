// Page checks: the Auto-pilot add-on's page.
import { wait } from "./helpers.js";

export default async function (check) {
  // Auto-pilot (2026-12-08): the agent autopilot add-on's page and Connections → AI agents (reads only)
  const apOn = () => typeof agentsOn === "function" && agentsOn() && ADDONS["agent-autopilot"]?.autopilot;
  for (let i = 0; i < 50 && agentsOn?.() && !ADDONS["agent-autopilot"]?.autopilot; i++) await wait(100);   // (its script loads after the studio's)
  await check("Auto-pilot is in the left menu with its icon and draws its page (2026-12-08)", async () => {
    if (!apOn()) return true;
    const nav = document.querySelector('[data-nav="autopilot"]');
    go("autopilot");
    for (let i = 0; i < 40 && !document.querySelector(".ap-page"); i++) await wait(100);
    const tabs = document.querySelectorAll("#ap-side [data-apside]").length;
    // (2026-12-17) the chat list is the side panel's Chats tab only: no list down the left
    const chatsTab = !!document.querySelector('#ap-side [data-apside="chats"]'), noLeft = !document.querySelector(".ap-list");
    // (2026-12-18) the shared settings are sub-sections of Site Settings → Auto-pilot (no pop-up or button of the page's own)
    const noBtn = !document.querySelector("#ap-settings");
    siteSettings({ group: "autopilot" }); await wait(200);
    const sets = $("#modal").open ? Math.max(0, document.querySelectorAll("#modal-body .ss-subcat").length - 1) : 0;   // its sub-sections (Chat box, then General, Jobs, Permissions, MCP server (2026-12-24), Rules & prompts, Caps, Workflows)
    if ($("#modal").open) $("#modal").close();
    const got = { nav: !!nav?.querySelector("svg.line-ic"), page: !!document.querySelector(".ap-page"), input: !!document.querySelector("#ap-input"), tabs, sets, noBtn, chatsTab, noLeft, newChat: !!document.querySelector("#ap-new-chat") };
    go("home"); await wait(200);
    return got.nav && got.page && got.input && tabs === 3 && sets === 7 && noBtn && chatsTab && noLeft && got.newChat || JSON.stringify(got);
  });
  await check("Auto-pilot has Agent Chat and Workflows sections; the Workflows cards page, the starter's diagram, and copy and paste of nodes (2026-12-19)", async () => {
    if (!apOn()) return true;
    go("autopilot");
    for (let i = 0; i < 40 && !document.querySelector('[data-apsec="workflows"]'); i++) await wait(100);
    const sections = document.querySelectorAll(".ap-sections [data-apsec]").length;
    document.querySelector('[data-apsec="workflows"]')?.click();
    for (let i = 0; i < 50 && !document.querySelector('#wf-lib [data-wf="wf-make-a-video"]'); i++) await wait(100);
    const card = document.querySelector('#wf-lib [data-wf="wf-make-a-video"]'), url1 = location.pathname;
    const got = { sections, card: !!card, url1, search: !!document.querySelector("#wf-lib .f-q"), create: !!document.querySelector("#wf-new") };
    card?.querySelector("[data-wf-edit]")?.click();
    for (let i = 0; i < 50 && document.querySelectorAll("#wf-svg .wf-node").length < 9; i++) await wait(100);
    Object.assign(got, { url2: location.pathname, nodes: document.querySelectorAll("#wf-svg .wf-node").length, links: document.querySelectorAll("#wf-svg .wf-link").length,
      back: document.querySelectorAll("#wf-svg .wf-link.back").length, readOnly: !document.querySelector("#wf-svg .wf-plus"), tabs: document.querySelectorAll("[data-wftab]").length, panel: !!document.querySelector("#wf-panel") });
    // copy Write and Review into a stand-in copy (nothing is saved): new ids, the link between them and Write's notes input follow the copies, its input from Plan stays
    const keep = { cur: WF.cur, on: WF.on, sel: WF.sel, ver: WF.ver, saved: WF.savedVer, clip: localStorage.getItem("ps.wfClip") };
    try {
      WF.cur = { ...JSON.parse(JSON.stringify(keep.cur)), built_in: false }; WF.on = true; WF.sel = new Set(["n4", "n5"]);
      const c = wfCopySel(); wfPaste(c); clearTimeout(WF.saveTimer);
      const ns = WF.cur.nodes.filter((n) => !keep.cur.nodes.some((k) => k.id === n.id)), w2 = ns.find((n) => n.name === "Write 2"), r2 = ns.find((n) => n.name === "Review 2");
      Object.assign(got, { pasted: ns.length, linked: WF.cur.links.some((l) => l.from === w2?.id && l.to === r2?.id), notes: (w2?.inputs || []).some((i) => i.from === r2?.id), plan: (w2?.inputs || []).some((i) => i.from === "n2"),
        reaches: wfReaches(WF.cur, "n1", "n7") && !wfReaches(WF.cur, "n7", "n1") });
    } finally { clearTimeout(WF.saveTimer); WF.cur = keep.cur; WF.on = keep.on; WF.sel = keep.sel; WF.ver = keep.ver; WF.savedVer = keep.saved; if (keep.clip == null) localStorage.removeItem("ps.wfClip"); else localStorage.setItem("ps.wfClip", keep.clip); }
    go("home"); await wait(200);
    return got.sections === 3 && got.card && got.url1 === "/autopilot/workflows" && got.search && got.create && got.url2 === "/autopilot/workflows/wf-make-a-video" && got.nodes === 12 && got.links === 14 && got.back === 3
      && got.readOnly && got.tabs === 2 && got.panel && got.pasted === 2 && got.linked && got.notes && got.plan && got.reaches || JSON.stringify(got);
  });
  await check("Auto-pilot's ↶ Undo shows under a message whose work can still be undone, and only while it isn't working (2026-12-17)", async () => {
    if (!apOn()) return true;
    const { entry } = ADDONS["agent-autopilot"].apParts, st = ADDONS["agent-autopilot"].autopilotState();
    const keep = st.chat;
    try {
      const has = (chat, l) => { st.chat = chat; const d = document.createElement("div"); d.innerHTML = entry(l); return !!d.querySelector("[data-undo]"); };
      const got = { yes: has({ state: "done", undoable: [2] }, { n: 5, kind: "user", text: "make it", turn: 2 }), other: has({ state: "done", undoable: [2] }, { n: 6, kind: "user", text: "hi", turn: 3 }),
        working: has({ state: "working", undoable: [2] }, { n: 5, kind: "user", text: "make it", turn: 2 }), old: has({ state: "done", undoable: [2] }, { n: 1, kind: "user", text: "old" }) };
      return got.yes && !got.other && !got.working && !got.old || JSON.stringify(got);
    } finally { st.chat = keep; }
  });
  await check("Connections has an AI agents tab offering the providers from its config file and Other (2026-12-08)", async () => {
    if (!apOn()) return true;
    go("ai-agents");
    for (let i = 0; i < 40 && !document.querySelector(".ap-preset"); i++) await wait(100);
    const got = { tab: RAIL_GROUPS.connections().some((x) => /AI agents/.test(x.label)), presets: document.querySelectorAll(".ap-preset").length,
      other: [...document.querySelectorAll(".ap-preset")].some((b) => b.dataset.preset === "") };
    go("home"); await wait(200);
    return got.tab && got.presets >= 3 && got.other || JSON.stringify(got);
  });
  await check("Auto-pilot folds steps, asks with buttons, and a delete needs holding, not a click (2026-12-08)", async () => {
    if (!apOn()) return true;
    const { entry, holdButton } = ADDONS["agent-autopilot"].apParts, st = ADDONS["agent-autopilot"].autopilotState();
    const keep = st.chat;
    st.chat = { approvals: [{ id: "ap-1", kind: "tool", tool: "delete_video", group: "deleting", state: "open", args: {} }, { id: "ap-2", kind: "tool", tool: "build_video", group: "building", state: "open" }] };
    try {
      const d = document.createElement("div");
      d.innerHTML = entry({ n: 1, kind: "step", text: "Looked", ok: false, detail: "x" }) + entry({ n: 2, kind: "approval", approval: "ap-1", text: "Move it" }) + entry({ n: 3, kind: "approval", approval: "ap-2", text: "Build it" });
      const step = d.querySelector("details.ap-step"), del = d.querySelectorAll(".ap-ask")[0], build = d.querySelectorAll(".ap-ask")[1];
      document.body.appendChild(d);
      let fired = 0;
      const b = del.querySelector(".ap-hold");
      holdButton(b, () => fired++);
      b.click(); await wait(50);
      const afterClick = fired;
      b.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true })); await wait(1350);
      d.remove();
      const got = { folded: step && !step.open && step.classList.contains("bad"), hold: !!b && !del.querySelector('[data-how="chat"]'), build: !!build.querySelector('[data-how="chat"]') && !build.querySelector(".ap-hold"), afterClick, fired };
      return got.folded && got.hold && got.build && afterClick === 0 && fired === 1 || JSON.stringify(got);
    } finally { st.chat = keep; }
  });
  await check("a drawn coin turn squashes, mirrors, and shows side and back variants at the quarter turns (2026-12-09)", () => {
    const at = (fr, j) => fr.split("}")[j], sc = (fr, j) => Number(/scale:(-?[\d.]+)/.exec(at(fr, j))[1]), op = (fr, j) => Number(/opacity:(\d)/.exec(at(fr, j))[1]);
    const [plain, none] = coinFrames((u) => 360 * u, null), [fr, views] = coinFrames((u) => 360 * u, { side: "s.svg", back: "b.svg" });
    const got = { start: sc(plain, 0), edge: Math.abs(sc(plain, 18)), mirrored: sc(plain, 36), none,
      front0: op(views.front, 0), side90: op(views.side, 18), back180: op(views.back, 36), front180: op(views.front, 36), side270: sc(fr, 54), side90sc: sc(fr, 18), edge45: Math.abs(sc(fr, 9)) };
    return got.start === 1 && got.edge <= 0.02 && got.mirrored === -1 && got.none === null && got.front0 === 1 && got.side90 === 1 && got.back180 === 1 && got.front180 === 0
      && got.side270 === -1 && got.side90sc === 1 && got.edge45 <= 0.02 || JSON.stringify(got);
  });
  await check("turn to an angle and hold stays at its last key; the eases are the 3D player's (2026-12-09)", () => {
    const ks = [{ at: 0 }, { at: 0.5, deg: 90 }];
    const got = { held: keyValAt(ks, 1, "deg", true), loops: keyValAt(ks, 1, "deg"), mid: Math.round(keyValAt(ks, 0.25, "deg") * 1000) / 1000, frames: /100\.00%\{rotate:90\.00deg/.test(keysFrames(ks, 1, false, true)),
      same: typeof PS3D === "undefined" || ["ease", "in", "out", "in-out", "snap", "back", "linear"].every((e) => [0.1, 0.37, 0.8].every((x) => Math.abs(PS3D.curve(e, x) - easeAt(e, x)) < 1e-9)) };
    return got.held === 90 && got.loops === 0 && got.mid === 45 && got.frames && got.same || JSON.stringify(got);
  });
  await check("the movement form's Axis, Once round and Hold are read for a whole character only (2026-12-09)", () => {
    const d = document.createElement("div");
    d.innerHTML = stepsBox([{ part: "whole", kind: "keys", axis: "round", hold: true, keys: [{ at: 0 }, { at: 1, deg: 90 }] }, { part: "body", kind: "spin", axis: "sideways", once: true }, { part: "head", kind: "keys", axis: "round", keys: [{ at: 0 }, { at: 1, deg: 9 }] }]);
    document.body.appendChild(d);
    const st = readSteps(d), boxes = [...d.querySelectorAll(".mf-turnbox")].map((b) => b.hidden);
    d.remove();
    const got = { a: [st[0].axis, st[0].hold, st[0].once], b: [st[1].axis, st[1].once, st[1].hold], c: [st[2].axis, st[2].hold], boxes };
    return JSON.stringify(got) === JSON.stringify({ a: ["round", true, null], b: ["sideways", true, null], c: [null, null], boxes: [false, false, true] }) || JSON.stringify(got);
  });
  await check("a whole drawn character's round turn plays as a coin turn, its views over it; forward is skipped (2026-12-09)", () => {
    const kf = [], A = (n, fr, d, at, o = {}) => { kf.push(fr); return `${n} ${d}s ${o.easing || ""} ${at}s ${o.iter || 1} ${o.fill || ""}`; }, PA = {};
    const P = (part, list) => (PA[part] ||= []).push(...list); P.views = { side: "s.svg" };
    ownMoves({ custom: [{ steps: [{ part: "whole", kind: "spin", axis: "round", once: true, duration: 4 }, { part: "body", kind: "keys", axis: "forward", keys: [{ at: 0 }, { at: 1, deg: 30 }] }] }] }, ["body"], "t", 0, [], P, A);
    const got = { whole: (PA.whole || []).length, coin: (P.coin || []).map((c) => c.view), mirrored: kf.some((f) => /scale:-1\.000 1/.test(f)), once: (PA.whole || [])[0]?.includes(" 1 "), body: !!PA.body };
    return got.whole === 2 && got.coin.join() === "side" && got.mirrored && got.once && !got.body || JSON.stringify(got);
  });
  await check("the cover maker draws a scene as a still with the studio's scene drawing (2026-12-09)", async () => {
    const cm = ADDONS["cover-maker"]; if (!cm?.sceneStill) return true;   // (the add-on isn't installed)
    const c = { id: "c-self", template_effective: (S.templates || [])[0]?.id || "story-card", narration: "A still for the cover" }, r = { id: "r-self", title: "Self", format: "vertical", clips: [c, { id: "c-site" }] };
    const st = await cm.sceneStill(r, c, 1.5), g = st?.getContext("2d"), d = g ? g.getImageData(0, 0, st.width, st.height).data : [];
    let lit = 0; for (let k = 0; k < d.length; k += 4 * 97) if (d[k] + d[k + 1] + d[k + 2] > 30) lit++;
    const cv = document.createElement("canvas"); cv.width = 1280; cv.height = 720;
    cm.draw(cv, { bg: "frame", dim: 0, fit: "whole", chars: [], title: { x: 50, y: 85, w: 90, size: 10, color: "#ffffff", outline: "", band: "", caps: true, align: "center" } }, st, [], "x");
    const side = Array.from(cv.getContext("2d").getImageData(20, 360, 1, 1).data), mid = Array.from(cv.getContext("2d").getImageData(640, 300, 1, 1).data);
    const got = { scenes: cm.stillScenes(r).length, size: st && [st.width, st.height].join("x"), lit, sideDarker: side[0] + side[1] + side[2] <= mid[0] + mid[1] + mid[2] + 30 };
    return got.scenes === 1 && got.size === "405x720" && got.lit > 100 && got.sideDarker || JSON.stringify(got);
  });
  await check("a cover character holds its pose and the cover is laid out at its own size (2026-12-09)", async () => {
    const cm = ADDONS["cover-maker"]; if (!cm?.charImage) return true;   // (the add-on isn't installed)
    const pose = (S.poses || []).find((q) => moveType(q) === "rigged-2d" && (q.joints || []).some((j) => /^arm-/.test(j.part) && Math.abs(Number(j.deg) || 0) > 30));
    if (!pose) return "no 2D pose with a raised arm";
    const pic = { url: SAMPLE.chars[0] }, plain = await cm.charImage(pic, ""), posed = await cm.charImage(pic, pose.id);
    const px = (im) => { const c = document.createElement("canvas"); c.width = 60; c.height = 90; c.getContext("2d").drawImage(im, 0, 0, 60, 90); return Array.from(c.getContext("2d").getImageData(0, 0, 60, 90).data); };
    const a = plain && px(plain), b = posed && px(posed); let diff = 0; if (a && b) for (let k = 3; k < a.length; k += 4) if (Math.abs(a[k] - b[k]) > 60) diff++;
    const cv = document.createElement("canvas"); cv.width = 1080; cv.height = 1920;
    const lay = { bg: "place", dim: 0, bgbox: { x: 10, y: 0, w: 80, h: 50 }, chars: [{ x: 50, y: 100, h: 50 }], title: { x: 50, y: 20, w: 80, size: 6, color: "#ffffff", outline: "", band: "", caps: false, align: "center" } };
    const bx = cm.draw(cv, lay, posed, [posed], "A tall cover");
    const got = { posed: !!posed && posed !== plain, diff, size: [cv.width, cv.height].join("x"), char: bx.chars[0] && Math.round(bx.chars[0].h), bg: [bx.bg.x, bx.bg.w, bx.bg.h].map(Math.round).join(","),
      title: bx.title && Math.round(bx.title.x + bx.title.w / 2), sizes: cm.okSize({ w: 1080, h: 1350 }).preset + "," + cm.okSize({ w: 50, h: 50 }).preset };
    return got.posed && got.diff > 20 && got.char === 540 && got.bg === "108,864,960" && got.title === 540 && got.sizes === "ig-portrait,yt-thumb" || JSON.stringify(got);
  });
  await check("Branding → Thumbnails says who to ask without the cover maker (2026-12-09)", () => {
    const main = $("#main"), was = main.innerHTML, addons = S.addons;
    try {
      S.addons = (S.addons || []).filter((a) => a.id !== "cover-maker");
      renderThumbnails();
      const t = main.textContent;
      return t.includes(ADDON_ASK) && !main.querySelector(".cvt-grid") && BRANDING_TABS.some(([k, , icon]) => k === "thumbnails" && icon === "thumbnails") || t.slice(0, 200);
    } finally { S.addons = addons; main.innerHTML = was; }
  });
  await check("Workflows: a node can be pressed and picked, nothing lies over the board; a starter says it is for looking only and points at Make my own copy when you drag or delete (2026-12-26)", async () => {
    if (!apOn()) return true;
    const bad = [], q = (x) => document.querySelector(x), until = async (ok) => { for (let i = 0; i < 60 && !ok(); i++) await wait(100); return ok(); };
    const press = (el, type, x, y) => el.dispatchEvent(new PointerEvent(type, { bubbles: true, cancelable: true, button: 0, pointerId: 1, clientX: x, clientY: y }));
    history.pushState(null, "", "/autopilot/workflows/wf-make-a-video"); view = parseHash(); render();
    try {
      if (!await until(() => q('.wf-node[data-node="n2"] rect') && q("#wf-panel"))) return "no diagram";
      await wait(300); q("#wf-canvas").scrollIntoView({ block: "center" });
      const r = q('.wf-node[data-node="n2"] rect').getBoundingClientRect(), x = r.x + r.width / 2, y = r.y + r.height / 2;
      if (!document.elementFromPoint(x, y)?.closest(".wf-node")) bad.push("something lies over the node");
      if (getComputedStyle(q("#wf-panel")).position !== "static") bad.push("the settings are not simply under the diagram");
      const asked = () => { const was = q("#wf-locked")?.classList.contains("ask"); q("#wf-locked")?.classList.remove("ask"); return was; };
      press(q('.wf-node[data-node="n2"] rect'), "pointerdown", x, y); press(q("#wf-canvas"), "pointerup", x, y);
      if (!q('.wf-node[data-node="n2"].on') || asked()) bad.push("a press should only pick it");
      press(q('.wf-node[data-node="n2"] rect'), "pointerdown", x, y); press(q("#wf-canvas"), "pointermove", x + 40, y); press(q("#wf-canvas"), "pointerup", x + 40, y);
      if (!asked()) bad.push("a drag said nothing");
      q("#wf-canvas").dispatchEvent(new KeyboardEvent("keydown", { key: "Delete", bubbles: true })); if (!asked()) bad.push("Delete said nothing");
      if (!q("#wf-unlock")) bad.push("no copy button");
    } finally { go("home"); }
    return !bad.length || bad.join("; ");
  });
}
