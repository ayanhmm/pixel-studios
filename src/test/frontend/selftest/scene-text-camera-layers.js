// Page checks: a scene's words, camera and smart overlays in the template editor (2026-12-27).
import { wait } from "./helpers.js";

export default async function (check) {
  const t = () => TPL().templates.find((x) => x.id === "story-card") || TPL().templates[0];
  const scene = (more = {}) => ({ id: "c-selftest-txt", narration: "one two three", template_effective: t().id, maker_effective: "render", overrides: {}, template_settings: {}, ...more });
  const editorOn = (host, ui, mode = "scene", c = scene()) => {
    const ed = { ro: false, ui, mode, base: t(), words: ["one"], spoken: ["one"], words0: "", st: sceneDraft(t(), c), layers: { all: () => ({}) }, scene: () => [{ id: "r-selftest", clips: [c] }, c], changed() {} };
    ed.redraw = () => { host.innerHTML = tplEditorGrid(ed); wireTplEditor(host, ed); }; ed.redraw(); return ed;
  };
  const inPage = (fn) => async () => { const host = document.createElement("div"); document.body.append(host); try { return await fn(host); } finally { host.remove(); } };
  const tabs = (host) => [...host.querySelectorAll(".tpe-insp [data-itab]")].map((x) => x.textContent.replace(" ·", "").trim()).join();

  await check("Text holds Title text and Captions; a scene's Title text opens on Wording, and typing there goes into the draft", inPage((host) => {
    const bad = [], ed = editorOn(host, { slot: "background", itab: "block" });
    if (host.querySelector('.tpe-grid > .tpe-parts:not(.tpe-iside) [data-part="captions"]')) bad.push("Captions still has an entry of its own in Blocks");
    host.querySelector('[data-part="big_text"]').click();
    const side = [...host.querySelectorAll(".tpe-iside .tpe-txt")].map((x) => x.textContent.trim()).join();
    if (side !== "Title text,Captions") bad.push(side);
    host.querySelector('[data-side="big_text:words"]').click();
    if (tabs(host) !== "Wording,Block,Settings,Instruction") bad.push(tabs(host));
    const box = host.querySelector(".tpe-ip:not([hidden]) .tpe-wording"); if (!box) return "no Wording box";
    box.value = "Hello"; box.dispatchEvent(new Event("input", { bubbles: true }));
    if (ed.st.on_screen_text !== "Hello") bad.push("the words don't reach the draft");
    if (!partInstruction(ed, "big_text", tplNeeds(ed.st)).includes("Hello")) bad.push("the Instruction doesn't say the words");
    host.querySelector('[data-side="captions:words"]').click();
    if (tabs(host) !== "Wording,Block,Settings,Instruction" || !host.querySelector(".tpe-insp-h .help-i")) bad.push(`Captions: ${tabs(host)}`);
    editorOn(host, { slot: "big_text", itab: "words" }, "template");
    if (tabs(host) !== "Block,Settings,Instruction") bad.push(`a template: ${tabs(host)}`);
    return !bad.length || bad.join("; ");
  }));

  await check("every part of the template editor has an Instruction tab with words in it", inPage((host) => {
    const bad = [];
    for (const mode of ["scene", "template"]) {
      const ed = editorOn(host, { slot: "background", itab: "block" }, mode);
      for (const part of [...host.querySelectorAll(".tpe-grid > .tpe-parts:not(.tpe-iside) [data-part]")].map((x) => x.dataset.part)) {
        host.querySelector(`.tpe-grid > .tpe-parts [data-part="${part}"]`).click();
        const sides = [...host.querySelectorAll(".tpe-iside [data-side]")].map((x) => x.dataset.side);
        for (const s of sides.length ? sides : [""]) {
          if (s) host.querySelector(`[data-side="${s}"]`).click();
          const b = host.querySelector('.tpe-insp .tpe-ip:not([hidden]) [data-atab="instr"], .tpe-insp .tpe-pane > [role=tablist] [data-atab="instr"], .tpe-insp [data-itab="instr"]');
          if (!b) { bad.push(`${mode} ${part} ${s}: no Instruction tab`); continue; }
          b.click();
          const shown = [...host.querySelectorAll(".tpe-insp .tpe-instr-part")].find((x) => !x.closest("[hidden]"));
          if (!shown?.textContent.trim()) bad.push(`${mode} ${part} ${s}: nothing in it`);
          host.querySelector('.tpe-insp [data-atab="block"], .tpe-insp [data-itab="block"]')?.click();
        }
      }
      ed.pv?.stop();
    }
    return !bad.length || bad.join("; ");
  }));

  await check("a scene made on this Mac has no Camera in its Scene tab; one made on a video site has the Cam tracker's blocks and its extra words there", () => {
    const c = scene(), html = document.createElement("div");
      html.innerHTML = sceneFields(c, {}, [], true);
      const none = !html.querySelector(".sc-cam, [data-sc='camera']") && !!html.querySelector('[data-sc="length"]') && !html.textContent.includes("empty = as long");
      html.innerHTML = sceneFields(c, {}, [], false);
      const pick = html.querySelector(".sc-cam"), ids = [...pick.options].map((o) => o.value), want = cameraBlocks().map((b) => b.id), other = ids.find((x) => x !== t().slots.camera);
      const site = !!html.querySelector('[data-sc="camera"]');
      const set = sceneCameraChange(c, other).overrides.camera === other, own = !("camera" in sceneCameraChange({ ...c, overrides: { camera: other } }, t().slots.camera).overrides);
      return pick.value === t().slots.camera && ids.join() === want.join() && none && site && set && own || JSON.stringify({ at: pick.value, ids, none, site, set, own });
  });

  await check("smart overlays are layers: listed in front of the pictures, put behind them, hidden, and moved with the list", async () => {
    if (!ADDONS["explainer-blocks"]?.layers) return true;   // not in this install
    const bad = [], b = XB_BLOCKS.find((x) => x.sample), item = { block: b.id, place: { x: 50, y: 40, w: 60 }, data: JSON.parse(JSON.stringify(b.sample)) };
    const s = t(), draw = (list, layers = {}) => sceneDoc(s.slots, { ...s.settings, explainers: list.map((x, n) => ({ ...x, n })) }, { place: SAMPLE.place, chars: SAMPLE.chars.slice(0, 1), things: [], text: "Hi", narration: "one two", layers }, { duration: 4, preview: true });
    const keys = (d) => d.order.map((o) => o.key);
    const plain = draw([item]), at = keys(plain);
    if (!(at.indexOf("overlays.0") > at.indexOf("characters.0") && at.indexOf("overlays.0") < at.indexOf("text"))) bad.push(`its place in the order: ${at}`);
    const back = draw([{ ...item, layer: { z: 1 } }], { "characters.0": { z: 2 } }), k2 = keys(back);
    if (!(k2.indexOf("overlays.0") < k2.indexOf("characters.0")) || !/data-ly-key="overlays\.0"[^>]*z-index:10;/.test(back.html)) bad.push(`put behind: ${k2}`);
    const hid = draw([{ ...item, layer: { hide: true } }]);
    if (hid.html.includes("data-ly-key") || !keys(hid).includes("overlays.0")) bad.push("hidden is still drawn, or not listed");
    const c = { id: "c1" }, rr = { id: "r1", explainers: { c1: [item, { ...item, data: item.data }] } }, draft = {}, ov = overlayLayers(draft, () => ({ rr, cc: c }));
    ov.put("overlays.1", "z", 3); ov.put("overlays.1", "x", 20);
    if (!ov.changed() || ov.all().c1[1].layer.z !== 3 || ov.all().c1[1].place.x !== 20 || ov.all().c1[0].layer) bad.push("a change isn't written into its overlay");
    ov.moved([1, 0]); if (draft["overlays.0"]?.z !== 3 || draft["overlays.1"]) bad.push("a change doesn't follow its overlay when the list moves");
    await wait(0);
    return !bad.length || bad.join("; ");
  });

  await check("Captions → Wording: Custom warns, empties the narration, draws its own words, and Video narration brings it back", inPage((host) => {
    const bad = [], c = scene({ narration: "one two three" }), ed = editorOn(host, { slot: "captions", itab: "words" }, "scene", c), ask = window.confirm, pick = (v) => host.querySelector(`[name="capw"][value="${v}"]`).click();
    let asked = 0;
    try {
      window.confirm = () => { asked++; return false; }; pick("own");
      if (ed.st.captions.own || asked !== 1) bad.push("a No still picks Custom, or nothing was asked");
      window.confirm = () => true; pick("own");
      if (captionChange(ed.st, c)) bad.push("Custom without words already changes the scene");
      const box = host.querySelector(".capw-text"); box.value = "my own words"; box.dispatchEvent(new Event("input", { bubbles: true }));
      const [next, back] = captionChange(ed.st, c);
      if (next.caption_text !== "my own words" || next.narration !== null || back.narration !== "one two three" || back.caption_text !== null) bad.push(JSON.stringify([next, back]));
      if (!host.querySelector(".tp-check")?.textContent.includes("emptied")) bad.push("no warning on the tab");
      if (captionScene(ed.st, c).narration !== "") bad.push("the preview still speaks the narration");
      const kept = scene({ narration: "", caption_text: "my own words", narration_kept: { narration: "one two three" } }), e2 = editorOn(host, { slot: "captions", itab: "words" }, "scene", kept);
      pick("said"); const again = captionScene(e2.st, kept);
      if (again.narration !== "one two three" || again.caption_text !== null || !host.querySelector(".capw-said").textContent.includes("one two three")) bad.push(JSON.stringify(again));
      const doc = (more) => sceneDoc({ ...t().slots, captions: TPL().blocks.find((b) => b.kind === "captions" && b.motion !== "none").id }, t().settings, { place: SAMPLE.place, chars: [], things: [], text: "", narration: "spoken", ...more }, { duration: 4 }).html;
      if (!doc({}).includes("spoken") || doc({ captionText: "written" }).includes(">spoken<") || !doc({ captionText: "written" }).includes("written")) bad.push("the drawn captions");
    } finally { window.confirm = ask; ed.pv?.stop(); }
    return !bad.length || bad.join("; ");
  }));
}
