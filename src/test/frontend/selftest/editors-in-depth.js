// Page checks: what the detailed test of the film editor, the voice studio and the Workflows page found (2026-12-25).
import { wait, stand } from "./helpers.js";

export default async function (check) {
  await check("a workflow's diagram: its own Copy button beside the header's, a dot that isn't covered, 60 nodes at most, yes and no swap, and the page drawn again leaves it standing", async () => {
    if (!(typeof agentsOn === "function" && agentsOn() && ADDONS["agent-autopilot"]?.autopilot)) return true;
    go("autopilot"); wfGo("wf-make-a-video");
    for (let i = 0; i < 60 && document.querySelectorAll("#wf-svg .wf-node").length < 9; i++) await wait(100);
    const keep = { cur: WF.cur, on: WF.on, sel: WF.sel, link: WF.link, ver: WF.ver, saved: WF.savedVer, dirty: WF.dirty }, bad = [];
    const back = stand(["wfSave"], [async () => {}]);   // nothing is sent
    try {
      const one = (q) => document.querySelectorAll(q).length === 1;
      if (!one("#wf-copy") || !one("#wf-ncopy")) bad.push("the two Copy buttons share an id");
      const ed = document.querySelector("#main .wf-ed");
      render();
      if (document.querySelector("#main .wf-ed") !== ed) bad.push("drawing the page again made the editor anew");
      WF.cur = { ...JSON.parse(JSON.stringify(keep.cur)), built_in: false }; WF.on = true; WF.sel = new Set(["n1"]); WF.link = -1;
      wfDiagramFrame();
      const stub = document.querySelector("#wf-svg .wf-plus-stub");
      if (!stub || getComputedStyle(stub).pointerEvents !== "none") bad.push("the ＋'s line covers the node's dot");
      const c = WF.cur.links.find((l) => l.when === "yes"), other = WF.cur.links.find((l) => l.from === c.from && l.when === "no");
      WF.link = WF.cur.links.indexOf(c); WF.sel.clear(); wfPanelDraw();
      const pick = document.querySelector('#wf-panel [data-l="when"]'); pick.value = "no"; pick.dispatchEvent(new Event("change", { bubbles: true }));
      if (c.when !== "no" || other.when !== "yes") bad.push("both ways are " + c.when);
      while (WF.cur.nodes.length < 60) WF.cur.nodes.push({ id: "x" + WF.cur.nodes.length, kind: "step", name: "X" + WF.cur.nodes.length, x: 0, y: 0 });
      wfAdd("step");
      if (WF.cur.nodes.length !== 60) bad.push("a 61st node was added");
    } finally {
      clearTimeout(WF.saveTimer); back();
      WF.cur = keep.cur; WF.on = keep.on; WF.sel = keep.sel; WF.link = keep.link; WF.ver = keep.ver; WF.savedVer = keep.saved; WF.dirty = keep.dirty;
      go("home"); await wait(200);
    }
    return !bad.length || bad.join("; ");
  });

  await check("voice studio: Enter in a take's field keeps it open, an end before the start goes back to the take's end, and the equaliser's curve can be undone", async () => {
    if (typeof voiceStudio !== "function") return true;
    const bad = [], sent = [];
    const back = stand(["call", "vsWave", "vsLoadMine"], [async (m, p) => { sent.push(p); return null; }, () => {}, async () => {}]);
    try {
      voiceStudio({ title: "a check", script: "" });
      const root = $("#modal-body"), fire = (el, ev, more = {}) => el.dispatchEvent(ev === "keydown" ? new KeyboardEvent(ev, { bubbles: true, cancelable: true, ...more }) : new Event(ev, { bubbles: true }));
      VS.st.pieces = [{ piece: "p1", url: "", duration: 4, name: "Take 1", from: 0, to: 0, gap: 0, volume: 100, clean: { ...VS_CLEAN0 }, voice: { ...VS_VOICE0 }, preset: "natural" }];
      vsChanged(root);
      fire($(".vs-vol", root), "keydown", { key: "Enter" }); await wait(50);
      if (sent.some((p) => p.endsWith("/save")) || !root.isConnected || !$(".vs-takes", root)) bad.push("Enter saved the voice");
      const type = (q, v) => { const el = $(q, root); el.value = v; fire(el, "input"); fire(el, "change"); };
      type(".vs-from", 2); type(".vs-to", 1);
      if (VS.st.pieces[0].to !== 0) bad.push("ends at " + VS.st.pieces[0].to + " before it starts");
      VS.page = "polish"; VS.tab = "finish"; VS.st.eq = { bands: [], gain: 0 }; vsPolish(root);
      const steps = VS.hist.length; $(".vs-eqed .eq-add", root).click();
      if (VS.hist.length !== steps + 1) bad.push("the equaliser made " + (VS.hist.length - steps) + " undo steps");
    } finally { back(); MODAL.dirty = false; if ($("#modal").open) $("#modal").close(); vsStop(); }
    return !bad.length || bad.join("; ");
  });

  await check("film editor: closing it while it opens leaves no error, K plays as well as pauses, and a locked track's pieces stay as they are", async () => {
    if (typeof feClose !== "function") return true;
    const bad = [], root = Object.assign(document.createElement("div"), { className: "fe", tabIndex: -1 }), plays = [];
    const back = stand(["feSave", "feSend", "refresh", "fePlay", "feDraw"], [async () => {}, async () => ({}), () => {}, () => plays.push(1), () => {}]);
    try {
      document.body.append(root);
      Object.assign(FE, { root, ctx: { project: "selftest" }, els: new Map(), hist: [], fut: [], playing: false, menu: null,
        doc: { media: [], tracks: [{ id: "v1", kind: "video", name: "Video", lock: true }], items: [{ id: "a", track: "v1", src: { media: "m" }, name: "a", at: 0, in: 0, len: 2 }] }, sel: new Set(["a"]) });
      try { fePause(); } catch (e) { bad.push("pausing an editor still opening: " + e.message); }
      feDuplicate();
      feKey(new KeyboardEvent("keydown", { key: "k", cancelable: true }));
      if (plays.length !== 1) bad.push("K didn't play");
      if (FE.doc.items.length !== 1) bad.push("a locked piece was duplicated");
    } finally { back(); clearTimeout(FE.saveT); root.remove(); Object.assign(FE, { root: null, doc: null, sel: new Set(), hist: [], fut: [], dirty: false }); }
    return !bad.length || bad.join("; ");
  });
}
