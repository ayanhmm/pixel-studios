// Pixel Studios page checks (code review 2026-12-02 #37). Loaded only when the page is opened with ?selftest=1: the
// test suite (tests/api_test.py, group page_checks) opens it in headless Chrome against its own test server and reads
// the result from <pre id="selftest-out">. It uses the page's own functions (app.js), and changes no data.
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

export async function run() {
  const results = [];
  const check = async (name, fn) => {
    try { const v = await fn(); results.push({ name, ok: v === true, ...(v === true ? {} : { got: String(v) }) }); }
    catch (e) { results.push({ name, ok: false, got: String(e && e.stack || e) }); }
  };
  for (let i = 0; i < 100 && !(S.templates && document.querySelector("[data-nav]")); i++) await wait(100);   // the studio's state is in

  await check("menu entries work with the keyboard", () => {
    const n = [...document.querySelectorAll("[data-nav]")];
    return n.length > 0 && n.every((x) => x.getAttribute("role") === "link" && x.tabIndex === 0) || `${n.length} entries`;
  });
  await check("characters stand where the cast sliders start", () => {
    const two = castXs(2, "", 30), one = castXs(1, "one-left"), three = castXs(3, "");
    return JSON.stringify([two, one, three]) === JSON.stringify([[25, 75], [28], [20, 50, 80]]) || JSON.stringify([two, one, three]);
  });
  await check("number boxes are held to their limits", () => {
    const i = document.createElement("input"); i.type = "number"; i.min = "0.1"; i.max = "10";
    i.value = "25"; const hi = boxNum(i); i.value = "0"; const lo = boxNum(i); i.value = ""; const none = boxNum(i);
    return hi === 10 && lo === 0.1 && Number.isNaN(none) || [hi, lo, none].join(",");
  });
  await check("sign-only buttons get names, labels get their controls", async () => {
    const d = document.createElement("div");
    d.innerHTML = `<button type="button" data-tip="Undo">↶</button><div class="ss-grid"><label>Speed</label><span class="row"><input type="range"></span></div>`;
    document.body.appendChild(d);
    await wait(30);
    const ok = d.querySelector("button").getAttribute("aria-label") === "Undo" && d.querySelector("input").labels?.[0]?.textContent === "Speed";
    d.remove();
    return ok || d.innerHTML;
  });
  await check("a step without a way back leaves no undo step", async () => {
    const before = HIST.length;
    await act("selftest: no way back", async () => 1);
    const none = HIST.length === before;
    let undone = false;
    await act("selftest: with a way back", async () => 1, async () => { undone = true; });
    const pushed = HIST.length === before + 1;
    await stepHistory("undo");
    const ok = none && pushed && undone && HIST.length === before;
    FUTURE.splice(FUTURE.findIndex((e) => e.label === "selftest: with a way back"), 1);
    undoButtons();
    return ok || JSON.stringify({ none, pushed, undone, after: HIST.length, before });
  });
  await check("every template draws a scene", () => {
    const ts = TPL().templates || [], bad = [];
    const c0 = { place: SAMPLE.place, chars: SAMPLE.chars.slice(0, 2), things: SAMPLE.things, text: SAMPLE.text, narration: SAMPLE.narration };
    for (const t of ts) {
      try {
        const { html } = sceneDoc(t.slots, t.settings || {}, { ...c0, chars: c0.chars.map(svgChar), things: (c0.things || []).map(svgChar) }, { duration: 5, preview: true });
        if (!html || html.length < 100) bad.push(t.id + ": empty");
      } catch (e) { bad.push(t.id + ": " + e.message); }
    }
    return ts.length > 0 && !bad.length || `${ts.length} templates; ${bad.join("; ")}`;
  });
  // (2026-12-02) Ayan's eight: the big text in the Layers' order, a template's motion on top, the Custom layout
  const draw = (slots, settings, more = {}) => sceneDoc(slots, settings, { place: SAMPLE.place, chars: SAMPLE.chars.slice(0, 2).map(svgChar), things: [], text: "Hello there", narration: "one two three", ...more }, { duration: 5, preview: true });
  const base = () => { const t = (TPL().templates || []).find((x) => x.id === "two-characters") || TPL().templates[0]; return { slots: { ...t.slots }, settings: JSON.parse(JSON.stringify(t.settings || {})) }; };
  await check("the big text can go behind a picture (drawn with the pictures)", () => {
    const b = base(); b.slots.big_text = (TPL().blocks.find((x) => x.kind === "big_text" && x.builtin && x.motion === "fade") || TPL().blocks.find((x) => x.kind === "big_text" && x.motion !== "none")).id;
    const front = draw(b.slots, b.settings).html;
    const back = draw(b.slots, { ...b.settings, cast: { characters: [{ z: 5 }, { z: 6 }], layers: { text: { z: 1 } } } }).html;
    const inCam = (h) => h.indexOf('class="t ') > -1 && h.indexOf('class="t ') < h.indexOf('class="ov"');
    const doc = draw(b.slots, { ...b.settings, cast: { characters: [{ z: 5 }, { z: 6 }], layers: { text: { z: 1 } } } });
    return !inCam(front) && inCam(back) && doc.order.some((o) => o.key === "text") || JSON.stringify({ front: inCam(front), back: inCam(back), order: doc.order });
  });
  await check("a template's motion on top is drawn, and a scene's own none wins", () => {
    const b = base(), on = draw(b.slots, { ...b.settings, bg_motion: ["snow"] }).html, off = draw(b.slots, { ...b.settings, bg_motion: ["snow"] }, { motion: [] }).html;
    return on.includes("snow") && !off.includes("snow") || JSON.stringify({ on: on.includes("snow"), off: off.includes("snow") });
  });
  await check("no layout turns a character round by itself; faces left turns it (2026-12-03)", () => {
    const b = base(), two = draw({ ...b.slots, layout: "two-facing" }, b.settings).html, custom = draw({ ...b.slots, layout: "custom-cast" }, b.settings).html;
    const flips = (h) => (h.match(/scaleX\(-1\)|class="fx"|scale\(-1,\s*1\)/g) || []).length;
    const left = draw({ ...b.slots, layout: "two-facing" }, { ...b.settings, cast: { characters: [{ faces: "left" }, {}] } }).html;
    return flips(custom) === flips(two) && flips(left) === flips(two) + 1 || JSON.stringify({ two: flips(two), custom: flips(custom), left: flips(left) });
  });
  await check("a pop-up opened twice runs a click once (each pop-up gets a fresh frame)", async () => {
    let n = 0;
    const open = () => { modal(`<button type="button" class="st-once">x</button>`, () => {}, { nodirty: true }); $("#modal-body").addEventListener("click", (e) => { if (e.target.closest(".st-once")) n++; }); };
    open(); $("#modal").close(); open();
    $(".st-once").click();
    $("#modal").close();
    return n === 1 || `${n} runs`;
  });
  await check("a scene's template pop-up holds its background and pictures; a template's editor doesn't (2026-12-08)", () => {
    const t = TPL().templates.find((x) => (x.needs?.characters ?? 1) > 0) || TPL().templates[0];
    if (!t) return "no template";
    const st = { slots: { ...t.slots }, settings: {}, cast: t.cast ? JSON.parse(JSON.stringify(t.cast)) : null, sfx: [], elements: [], bg_motion: [] };
    const grid = (scene, ui) => tplEditorGrid({ st, ro: false, ui, mode: scene ? "scene" : "template", base: t, layers: { all: () => ({}) } });
    const bgS = grid(true, { slot: "background", itab: "scene" }), bgT = grid(false, { slot: "background", itab: "scene" });
    const elS = grid(true, { slot: "staging", stab: "element", ctab: "c0", ccomp: "" }), elT = grid(false, { slot: "staging", stab: "element", ctab: "c0", ccomp: "" });
    const got = [bgS.includes('data-host="bg"'), bgT.includes('data-host="bg"'), elS.includes('data-host="pics"'), elT.includes('data-host="pics"'), elS.includes("🖼 Picture")];
    return JSON.stringify(got) === JSON.stringify([true, false, true, false, true]) || JSON.stringify(got);
  });
  await check("a drawing is written as XML (a non-breaking space stays a character)", () => {
    const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), t = document.createElementNS("http://www.w3.org/2000/svg", "text");
    t.textContent = "a b"; g.appendChild(t);
    const xml = new XMLSerializer().serializeToString(g);
    return !new DOMParser().parseFromString(`<svg xmlns="http://www.w3.org/2000/svg">${xml}</svg>`, "image/svg+xml").querySelector("parsererror") || xml;
  });
  await check("hidden means hidden, whatever display a style gives", () => {
    const bad = [];
    for (const sh of document.styleSheets) {
      for (const r of sh.cssRules || []) {
        if (!r.selectorText || !r.style.display || r.style.display === "none") continue;
        const m = /^\.([a-zA-Z][\w-]*)$/.exec(r.selectorText.trim());
        if (!m) continue;
        const e = document.createElement("div"); e.className = m[1]; e.hidden = true; document.body.append(e);
        if (getComputedStyle(e).display !== "none") bad.push(m[1]);
        e.remove();
      }
    }
    return bad.length === 0 || bad.slice(0, 10).join(", ");
  });
  await check("no style sheet writes a hidden rule of its own", () => {
    const own = [];
    for (const sh of document.styleSheets) for (const r of sh.cssRules || []) if (r.selectorText && /\[hidden\]/.test(r.selectorText) && !/:not\(\[hidden\]\)/.test(r.selectorText) && r.selectorText.trim() !== "[hidden]") own.push(r.selectorText);
    return own.length === 0 || own.join(" | ");
  });
  await check("searches match the same way and say when nothing does", () => {
    const d = document.createElement("div");
    d.innerHTML = `<button class="mv-card" data-text="walk with knees">a</button><button class="mv-card" data-text="arms swing">b</button><button class="mv-card">Sword swing</button>`;
    document.body.append(d);
    const items = [...d.children];
    const seen = () => items.filter((x) => getComputedStyle(x).display !== "none").length;
    const got = [filterShown("swing arms", items), seen(), filterShown("swing -sword", items), seen(), filterShown("zzz", items), d.querySelectorAll(".f-none").length, filterShown("", items), seen(), d.querySelectorAll(".f-none").length];
    d.remove();
    return JSON.stringify(got) === JSON.stringify([1, 1, 1, 1, 0, 1, 3, 3, 0]) || JSON.stringify(got);
  });

  await check("a scene's voice pieces start where they say, on the first voice's words, and show in its captions (2026-12-08)", () => {
    const b = base(), words = [{ word: "one", start: 0.2, end: 0.6 }, { word: "two", start: 0.6, end: 1 }, { word: "three", start: 1, end: 1.5 }];
    const doc = draw(b.slots, b.settings, { words, voiceEnd: 1.65, voiceMore: [{ audio: "aud-a", start: "word:last", offset: 0.5, duration: 1, text: "hey you" }, { audio: "aud-b", start: "after", offset: 0.2, duration: 0.8 }] });
    const plain = draw(b.slots, b.settings, { words });
    const got = { voices: doc.voices, hey: doc.html.includes("hey"), plain: plain.voices };
    return JSON.stringify(got) === JSON.stringify({ voices: [{ audio: "aud-a", at: 1.5 }, { audio: "aud-b", at: 2.7 }], hey: true, plain: [] }) || JSON.stringify(got);
  });

  await check("deleting a character renumbers what names the rest and starts what named it at the scene's start (2026-12-08)", () => {
    const st = { settings: { camera: { when: "in:characters.1", offset: 0.5 } }, sfx: [{ audio: "a", when: "action:characters.2.0" }, { audio: "a", when: "in:things.0" }],
      cast: { characters: [{ actions: [{ move: "m", when: "enter:characters.1" }, { move: "m", when: "actionend:characters.2.0", offset: 0.3 }] }, { x: 10 }, { actions: [{ move: "m", when: "prev:end" }] }] } };
    const asked = refsToMember(st, "characters", 1), moved = castDelete(st, { characters: 3 }, "characters.1");
    const ui = { ctab: "c2" }; showingAfterDelete(ui, "characters.1");
    const got = { asked, moved, n: st.cast.characters.length, acts: st.cast.characters[0].actions.map((a) => a.when), cam: st.settings.camera, sfx: st.sfx.map((x) => x.when), ctab: ui.ctab,
      keys: keysAfterDelete({ "characters.0": 1, "characters.1": 2, "characters.2": 3, "things.1": 4 }, "characters", 1) };
    const want = { asked: 2, moved: 2, n: 2, acts: ["start", "actionend:characters.1.0"], cam: { when: "start", offset: 0.5 }, sfx: ["action:characters.1.0", "in:things.0"], ctab: "c1", keys: { "characters.0": 1, "characters.1": 3, "things.1": 4 } };
    return JSON.stringify(got) === JSON.stringify(want) || JSON.stringify(got);
  });

  await check("an SVG's processing instruction or CDATA can't put a tag into the page (code review 2026-12-08 #2)", async () => {
    delete document.body.dataset.pwned;
    const code = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><?x a="><img src=&quot;x&quot;/onerror=document.body.dataset.pwned=1>"?>`
      + `<style><![CDATA[rect{fill:red} </style><img src=x onerror=document.body.dataset.pwned=2>]]></style><rect id="ps-head" width="5" height="5"/></svg>`;
    const r = rigSvg(code, "selftest");
    const d = document.createElement("div");
    d.innerHTML = r ? r.html : "";
    document.body.appendChild(d);
    await wait(150);
    const got = { rig: !!r, img: !!d.querySelector("img"), pwned: document.body.dataset.pwned || "", style: (d.querySelector("style")?.textContent || "").includes("rect{fill:red}"), parts: r ? r.parts : [] };
    d.remove();
    return JSON.stringify(got) === JSON.stringify({ rig: true, img: false, pwned: "", style: true, parts: ["head"] }) || JSON.stringify(got);
  });

  const out = document.createElement("pre");
  out.id = "selftest-out";
  out.textContent = JSON.stringify(results);
  document.body.appendChild(out);
}
