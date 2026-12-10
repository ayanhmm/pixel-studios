// Pixel Studios page checks (code review 2026-12-02 #37). Loaded only when the page is opened with ?selftest=1: the
// test suite (tests/api_test.py, group page_checks) opens it in headless Chrome against its own test server and reads
// the result from <pre id="selftest-out">. It uses the page's own functions (app.js), and changes no data.
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const GLB_AT = new URLSearchParams(location.search).get("glb");   // read now: a check below moves to another page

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
    const got = { rig: !!r, img: !!d.querySelector("img"), pwned: document.body.dataset.pwned || "", style: /rect\s*\{\s*fill:\s*red/.test(d.querySelector("style")?.textContent || ""), parts: r ? r.parts : [] };
    d.remove();
    return JSON.stringify(got) === JSON.stringify({ rig: true, img: false, pwned: "", style: true, parts: ["head"] }) || JSON.stringify(got);
  });

  await check("an SVG's own style stays in that drawing, and its url(#…) follows the new ids (code review 2026-12-08 #33)", () => {
    const svg = (col, extra = "") => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><defs><linearGradient id="g"><stop offset="0" stop-color="#0f0"/></linearGradient></defs>`
      + `<style>.cls-1{fill:${col}} ${extra}</style><rect class="cls-1" id="ps-head" width="5" height="5"/><circle class="cls-2" r="2"/></svg>`;
    const a = rigSvg(svg("#ff0000"), "sta"), b = rigSvg(svg("#0000ff", "svg .cls-2{fill:url(#g)}"), "stb");
    const d = document.createElement("div");
    d.innerHTML = (a ? a.html : "") + (b ? b.html : "");
    document.body.appendChild(d);
    const [ra, rb] = d.querySelectorAll("rect"), cb = d.querySelectorAll("circle")[1];
    const got = { a: ra && getComputedStyle(ra).fill, b: rb && getComputedStyle(rb).fill, grad: cb && getComputedStyle(cb).fill.includes("stb-g") };
    d.remove();
    return JSON.stringify(got) === JSON.stringify({ a: "rgb(255, 0, 0)", b: "rgb(0, 0, 255)", grad: true }) || JSON.stringify(got);
  });

  await check("a video that can't be fetched isn't asked for again and again (code review 2026-12-08 #37)", async () => {
    const f0 = window.fetch, r0 = window.render, id = "r-selftest-gone";
    let n = 0;
    window.fetch = async (u, o) => { if (String(u).includes(id)) { n++; return new Response("{}", { status: 500 }); } return f0(u, o); };
    window.render = () => {};
    try {
      reelFull(id); await wait(60);
      reelFull(id); reelFull(id); await wait(60);
      return n === 1 || `fetched ${n} times`;
    } finally { window.fetch = f0; window.render = r0; if (typeof FULL_FAILED !== "undefined") FULL_FAILED.delete("reels" + id); }
  });

  await check("undoing a change made on a three-part page goes back to that very page (code review 2026-12-08 #38)", async () => {
    const g0 = window.go, n = HIST.length;
    let got = null;
    window.go = (a, b) => { got = [a, b]; };
    HIST.push({ label: "selftest", run: async () => {}, back: async () => {}, where: "/connections/video/generation" });
    try { await stepHistory("undo"); }
    finally { window.go = g0; HIST.length = n; undoButtons(); }
    return JSON.stringify(got) === JSON.stringify(["connections", "video/generation"]) || JSON.stringify(got);
  });

  await check("voice cards follow voices added meanwhile, and kept edits can still be saved (code review 2026-12-08 #39)", () => {
    const p = { id: "p-selftest-voices", name: "Selftest", voices: [{ name: "A", default: true }] }, d = document.createElement("div");
    document.body.appendChild(d);
    const draw = () => { d.innerHTML = projectVoices(p); wireProjectVoices(p); };
    try {
      draw();
      p.voices = [...p.voices, { name: "B" }];   // an agent added a voice
      draw();
      const names = [...d.querySelectorAll(".pv-name")].map((i) => i.value).join(",");
      const inp = d.querySelector(".pv-name"); inp.value = "A2"; inp.dispatchEvent(new Event("input", { bubbles: true }));
      draw();   // the page drawn again with that edit unsaved
      const kept = d.querySelector(".pv-name").value, canSave = !d.querySelector(".pv-save").disabled;
      return (names === "A,B" && kept === "A2" && canSave) || JSON.stringify({ names, kept, canSave });
    } finally { d.remove(); delete PV_EDIT[p.id]; if (typeof PV_BASE !== "undefined") delete PV_BASE[p.id]; }
  });

  await check("the automatic crop of a see-through picture shows no error and doesn't force a redraw (code review 2026-12-08 #40)", async () => {
    const keep = { fetch: window.fetch, measurePicture: window.measurePicture, showError: window.showError, refresh: window.refresh };
    let errors = 0, forced = 0, answer = 400;
    const ims = [1, 2].map((n) => ({ id: `img-selftest-crop${n}`, url: `user-data/media/images/library/selftest-crop${n}.png`, file: `media/images/library/selftest-crop${n}.png`, tags: [] }));
    S.images.push(...ims);
    window.measurePicture = async () => ({ x: 0.2, y: 0.2, w: 0.5, h: 0.5, ar: 1 });
    window.fetch = async (u, o) => String(u).includes("/crop") ? new Response(JSON.stringify(answer === 200 ? { cropped: { times: 1 } } : { error: "no" }), { status: answer, headers: { "Content-Type": "application/json" } })
      : String(u).includes("img-selftest-crop") ? new Response("{}") : keep.fetch(u, o);
    window.showError = () => { errors++; };
    window.refresh = async (force) => { if (force) forced++; };
    try {
      await measureFit("/" + ims[0].url);
      answer = 200;
      await measureFit("/" + ims[1].url);
    } finally { Object.assign(window, keep); S.images = S.images.filter((x) => !ims.includes(x)); }
    return (errors === 0 && forced === 0) || JSON.stringify({ errors, forced });
  });

  await check("Enter in a pop-up's text box presses Save, not Cancel (code review 2026-12-08 #42)", async () => {
    let saved = null;
    modal(`<input name="n" value="Suggested name"><div class="row"><button value="cancel">Cancel</button><button value="save">Save</button></div>`, (fd) => { saved = fd.get("n"); });
    $("#modal-body input[name=n]").dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true }));
    await wait(50);
    const open = $("#modal").open;
    if (open) { MODAL.dirty = false; $("#modal").close(); }
    return (saved === "Suggested name" && !open) || JSON.stringify({ saved, open });
  });

  await check("the searchable dropdown says which choice is highlighted; light badges are readable (code review 2026-12-08 #43)", async () => {
    const s = document.createElement("select");
    s.setAttribute("aria-label", "Selftest pick");
    s.innerHTML = Array.from({ length: 12 }, (_, i) => `<option value="${i}">Choice ${i}</option>`).join("");
    s.value = "3"; document.body.appendChild(s);
    openSelPop(s);
    const q = $(".sel-pop .sel-q"), act = q && document.getElementById(q.getAttribute("aria-activedescendant") || "-");
    const aria = { role: q?.getAttribute("role"), active: act?.textContent, selected: act?.getAttribute("aria-selected") };
    closeSelPop(); s.remove();
    const was = document.documentElement.dataset.theme, b = document.createElement("span");
    document.documentElement.dataset.theme = "light"; b.className = "badge ready"; b.textContent = "Ready"; document.body.appendChild(b);
    const lum = (c) => { const v = c.match(/[\d.]+/g).slice(0, 3).map((x) => { x /= 255; return x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4; }); return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]; };
    const cs = getComputedStyle(b), a = lum(cs.color), z = lum(cs.backgroundColor), ratio = (Math.max(a, z) + 0.05) / (Math.min(a, z) + 0.05);
    b.remove(); if (was == null) delete document.documentElement.dataset.theme; else document.documentElement.dataset.theme = was;
    return (aria.role === "combobox" && aria.active === "Choice 3" && aria.selected === "true" && ratio >= 4.5) || JSON.stringify({ ...aria, ratio });
  });

  await check("a voice piece whose audio is gone says so in its Voice tab (code review 2026-12-08 #22)", () => {
    const c = { id: "c-selftest", voice_more: [{ audio: "aud-gone", start: "after", offset: 0.3 }] }, r = { id: "r-selftest", project: "", clips: [c] };
    const d = document.createElement("div"); d.innerHTML = voiceMoreBox(r, c, "");
    const got = d.querySelector(".vm-audio")?.selectedOptions[0]?.textContent || "";
    return got.startsWith("⚠ Its audio is gone") || got;
  });
  // (code review 2026-12-08 #14, #16) the film editor (an add-on: checked when it's installed). Its server calls and
  // the page's redraw are stood in for, so nothing is sent or changed.
  const stand = (names, fns) => { const was = names.map((n) => window[n]); names.forEach((n, i) => { window[n] = fns[i]; }); return () => names.forEach((n, i) => { window[n] = was[i]; }); };
  const fakeEditor = () => { const r = document.createElement("div"); r.innerHTML = `<button class="fe-play"></button><span class="fe-saved"></span>`; document.body.appendChild(r);
    Object.assign(FE, { root: r, ctx: { project: "selftest" }, doc: { tracks: [], items: [], media: [] }, els: new Map(), dirty: false, saving: false, playing: false, menu: null }); return r; };
  await check("closing the film editor during a save sends the changes made meanwhile, and asks when they couldn't be saved (code review 2026-12-08 #14)", async () => {
    if (typeof feClose !== "function") return true;
    const sent = [];
    let fail = false, asked = 0;
    const back = stand(["feSend", "refresh", "fePause", "confirm"], [async (m, path, body) => { sent.push(JSON.stringify(body)); if (fail) throw new Error("refused"); return {}; }, () => {}, () => {}, () => { asked++; return false; }]);
    try {
      fakeEditor();
      FE.saving = true; FE.dirty = true; FE.doc.name = "changed meanwhile";
      const closing = feClose();
      await wait(250);
      FE.saving = false;   // the save that was sending ends
      await closing;
      const first = { sent: sent.length, last: sent.at(-1)?.includes("changed meanwhile"), closed: FE.root === null };
      const r = fakeEditor(); fail = true; FE.dirty = true;
      await feClose();
      const second = { asked, open: FE.root === r };
      r.remove(); FE.root = null; FE.dirty = false; clearTimeout(FE.saveT);
      const got = { first, second };
      return JSON.stringify(got) === JSON.stringify({ first: { sent: 1, last: true, closed: true }, second: { asked: 1, open: true } }) || JSON.stringify(got);
    } finally { back(); }
  });
  await check("a piece copied in one film editor isn't pasted into another's files (code review 2026-12-08 #16)", async () => {
    if (typeof filmEditor !== "function") return true;
    const back = stand(["feGet", "refresh", "fePause"], [async () => { throw new Error("stand-in"); }, () => {}, () => {}]);
    try {
      FE.root = null; FE.ctx = { project: "selftest-a" };
      FE.clip = [{ id: "it-x", track: "v1", src: { media: "m-1" }, at: 0, len: 1 }]; FE.clipFrom = "project:selftest-a";
      await filmEditor({ project: "selftest-b" });
      const other = FE.clip;
      FE.clip = [{ id: "it-y" }]; FE.clipFrom = "project:selftest-b";
      await filmEditor({ project: "selftest-b" });
      const same = FE.clip;
      FE.clip = null; FE.clipFrom = undefined;
      return other === null && Array.isArray(same) && same.length === 1 || JSON.stringify({ other, same });
    } finally { back(); FE.root?.remove(); FE.root = null; document.documentElement.classList.remove("fe-open"); }
  });

  await check("pressing record again during the voice studio's 3-2-1 opens no second microphone (code review 2026-12-08 #23)", async () => {
    if (typeof vsRecord !== "function") return true;   // the voice studio isn't installed
    const md = navigator.mediaDevices, had = Object.getOwnPropertyDescriptor(Navigator.prototype, "mediaDevices");
    let opened = 0, stopped = 0;
    const fake = { getUserMedia: async () => { opened++; return { getTracks: () => [{ stop: () => { stopped++; } }] }; }, enumerateDevices: async () => [] };
    Object.defineProperty(navigator, "mediaDevices", { value: fake, configurable: true });
    const root = document.createElement("div");
    root.innerHTML = `<select class="vs-mic"><option value=""></option></select><input type="checkbox" class="vs-bns"><input type="checkbox" class="vs-countin" checked><div class="vs-count" hidden></div><div class="vs-rec-state"></div>`;
    document.body.appendChild(root);
    try {
      const first = vsRecord(root);
      await wait(50);
      await vsRecord(root);   // a second press during the count-in
      await first;   // (the count-in ends: no pop-up is open here, so it stops and lets the microphone go)
      return opened === 1 && stopped === 1 || JSON.stringify({ opened, stopped });
    } finally {
      root.remove(); delete navigator.mediaDevices; if (!had && md) Object.defineProperty(navigator, "mediaDevices", { value: md, configurable: true });
    }
  });

  // (code review 2026-12-08 #46) small page bugs
  await check("Compile's Details stay open when its box is drawn again (code review 2026-12-08 #46)", async () => {
    const keep = { p: COMPILE.p, open: COMPILE.open }, host = document.createElement("div");
    const p = { state: "preparing", percent: 10, now: "Making scene 1", steps: [{ label: "Scene 1: scene", state: "now", detail: "not made yet" }] };
    document.body.appendChild(host);
    try {
      COMPILE.open = false;
      host.innerHTML = compileBox(p);
      $("#compile-box").outerHTML = compileBox(p);   // a step draws it again
      $("#compile-box .cp-details").open = true;
      await wait(60);
      $("#compile-box").outerHTML = compileBox(p);   // and the next step
      return $("#compile-box .cp-details").open === true || "it snapped shut";
    } finally { host.remove(); Object.assign(COMPILE, keep); }
  });
  const desk = async (script, fn) => {   // the writing desk on a stand-in video; its save is stood in for
    const r = { id: "selftest-desk", title: "Desk check", script }, back = stand(["call", "refresh"], [async () => ({}), async () => {}]);
    try { localStorage.removeItem("desk:" + r.id); writingDesk(r); await wait(30); return await fn($("#modal-body")); }
    finally { back(); if ($("#modal").open) $("#modal").close(); localStorage.removeItem("desk:" + r.id); }
  };
  await check("the writing desk keeps no stale draft after ⌘S (code review 2026-12-08 #46)", () => desk("one", async (root) => {
    const doc = $(".wd-doc", root);
    doc.textContent = "one two"; doc.dispatchEvent(new Event("input", { bubbles: true }));
    doc.dispatchEvent(new KeyboardEvent("keydown", { key: "s", metaKey: true, bubbles: true }));
    await wait(400);
    const left = localStorage.getItem("desk:selftest-desk");
    return left === null || `a draft was left: ${left}`;
  }));
  await check("Replace all puts “$” in as typed (code review 2026-12-08 #46)", () => desk("a b a", async (root) => {
    $(".wd-q", root).value = "a"; $(".wd-r", root).value = "$&!";
    $(".wd-all", root).click();
    const got = $('textarea[name="script"]', root).value;
    return got === "$&! b $&!" || got;
  }));
  await check("“Same as …” choices are escaped once (code review 2026-12-08 #46)", () => {
    const h = styleFields({}, { ...SS_DEFAULTS, camera: "push & pull", voice_style: "plain" }, "the project");
    return !h.includes("&amp;amp;") && h.includes("push &amp; pull") || (h.match(/[^"]*&amp;amp;[^"]*/) || [h.slice(0, 200)])[0];
  });
  await check("a refused left-menu move goes back (code review 2026-12-08 #46)", async () => {
    const keep = { projects: S.projects, folders: S.folders };
    const a = { id: "selftest-a", name: "A" }, b = { id: "selftest-b", name: "B" };
    S.projects = [a, b]; S.folders = [];
    const back = stand(["call", "errorBox"], [async () => { throw new Error("refused (stand-in)"); }, () => {}]);
    try {
      await applyLayout({ folders: ["X"], items: [{ id: "selftest-b", folder: "" }, { id: "selftest-a", folder: "X" }] }).catch(() => null);
      const now = S.projects.map((p) => p.id + ":" + (p.folder || "")).join() + "|" + S.folders.join();
      return now === "selftest-a:,selftest-b:|" || now;
    } finally { back(); S.projects = keep.projects; S.folders = keep.folders; renderSidebar(); }
  });
  await check("Escape closes an open ⋮ menu (code review 2026-12-08 #46)", async () => {
    const d = document.createElement("div");
    d.innerHTML = kebab([["copy", "Copy"]]);
    document.body.appendChild(d);
    try {
      $(".kb-btn", d).click();
      const opened = !$(".kb-menu", d).hidden;
      document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
      return opened && $(".kb-menu", d).hidden || `opened ${opened}, still open ${!$(".kb-menu", d).hidden}`;
    } finally { d.remove(); }
  });
  await check("a site's tab opens without a hold on the studio (code review 2026-12-08 #46)", () => {
    const opened = [], back = stand(["open"], [(url, name) => { const w = { opener: window, closed: false, location: { href: url } }; opened.push([w, url, name]); return w; }]);
    try {
      openSite({ id: "x", url: "https://example.com/" });
      const w = opened.at(-1)?.[0];
      return !!w && w.opener === null && w.location.href === "https://example.com/" || JSON.stringify(opened.map(([w, u, n]) => [u, n, w.opener === null]));
    } finally { back(); }
  });

  // (code review 2026-12-08) fixes first checked only by reading
  await check("an animation card left before it loaded plays again on the next hover (code review 2026-12-08 #46)", async () => {
    const was = document.getElementById("img-lib"); if (was) was.id = "img-lib-was";
    const host = document.createElement("div"); host.id = "img-lib";
    host.innerHTML = `<figure class="img-item" data-anim="selftest.json"></figure>`;
    document.body.appendChild(host);
    let calls = 0, stops = 0;
    const back = stand(["playLotties", "measureLibrary"], [async () => { calls++; await wait(80); return () => { stops++; }; }, async () => {}]);
    try {
      try { wireImageLibrary(); } catch { /* the rest of the Images page isn't here: the hover is wired first */ }
      const fig = $(".img-item", host);
      fig.dispatchEvent(new MouseEvent("mouseenter")); fig.dispatchEvent(new MouseEvent("mouseleave"));
      await wait(150);
      const early = stops;
      fig.dispatchEvent(new MouseEvent("mouseenter")); await wait(150);
      return early === 1 && calls === 2 && !!$(".lt-hover", fig) || JSON.stringify({ early, calls, stops, spot: !!$(".lt-hover", fig) });
    } finally { back(); host.remove(); if (was) was.id = "img-lib"; }
  });
  await check("a crop size picker lets go of its page listener once it's gone (code review 2026-12-08 #46)", async () => {
    const host = document.createElement("div");
    host.innerHTML = cropEditor({}, "vertical", "", { id: "v-selftest", name: "x", shape: "square" });
    document.body.appendChild(host);
    const added = [], removed = [], add = document.addEventListener, rem = document.removeEventListener;
    document.addEventListener = function (t, f, o) { if (t === "click") added.push(f); return add.call(this, t, f, o); };
    document.removeEventListener = function (t, f, o) { if (t === "click") removed.push(f); return rem.call(this, t, f, o); };
    try {
      wireCrop($(".crop-ed", host));
      host.remove();
      document.body.click();
      return added.length >= 1 && added.every((f) => removed.includes(f)) || JSON.stringify({ added: added.length, removed: removed.length, picker: !!$(".size-pick", host) });
    } finally { document.addEventListener = add; document.removeEventListener = rem; added.forEach((f) => rem.call(document, "click", f)); }
  });
  await check("an idea opens from its full copy only (code review 2026-12-08 #46)", async () => {
    const id = "i-selftest", host = document.createElement("div");
    host.innerHTML = `<div data-idea="${id}" tabindex="0">T <button type="button" class="i-pin">📌</button></div>`;
    document.body.appendChild(host);
    const opened = [], errs = [], realFetch = window.fetch;
    let answer = null;
    window.fetch = async (u, o) => String(u).includes(`/api/ideas/${id}`)
      ? (answer ? new Response(JSON.stringify(answer), { status: 200, headers: { "Content-Type": "application/json" } }) : new Response("{}", { status: 404 })) : realFetch(u, o);
    const back = stand(["editIdea", "errorBox", "render"], [(x) => opened.push(x), (m) => errs.push(m), () => {}]);
    try {
      IDEAS_FULL.delete(id); FULL_FAILED.delete("ideas" + id);
      wireIdeaList([{ id, title: "T", text: "the start…" }]);
      $("[data-idea]", host).click(); await wait(100);
      const refused = opened.length === 0 && errs.length === 1;
      answer = { id, title: "T", text: "the whole of it" }; FULL_FAILED.delete("ideas" + id);
      $("[data-idea]", host).click(); await wait(100);
      return refused && opened.length === 1 && opened[0].text === "the whole of it" || JSON.stringify({ opened, errs });
    } finally { back(); window.fetch = realFetch; host.remove(); IDEAS_FULL.delete(id); FULL_FAILED.delete("ideas" + id); }
  });
  await check("Save as template takes its new template away when a later step fails (code review 2026-12-08 #46)", async () => {
    const t = TPL().templates[0], r = { id: "r-selftest", title: "V", templates: ["x"] }, c = { id: "c-selftest", template_effective: t.id, images: {} };
    const calls = [], base = "reels/r-selftest/clips/c-selftest";
    const back = stand(["call", "refresh", "errorBox", "toast"], [async (m, p, b) => { calls.push([m, p, b]); if (m === "POST" && p === "templates") return { id: "tpl-selftest" };
      if (p === base) throw new Error("refused (stand-in)"); return {}; }, async () => {}, () => {}, () => {}]);
    try {
      saveSceneTemplate(r, c, 0, base);
      $("#modal-body").requestSubmit($('#modal-body button[value="save"]'));
      await wait(200);
      const s = calls.map(([m, p, b]) => m + " " + p + (b?.templates ? " " + b.templates.join("+") : ""));
      return s.includes("POST reels/r-selftest x+tpl-selftest") && s.includes("POST reels/r-selftest x") && s.includes("DELETE templates/tpl-selftest") || s.join(" | ");
    } finally { back(); if ($("#modal").open) $("#modal").close(); }
  });
  await check("Shift+Tab leaves the writing desk, Tab indents (code review 2026-12-08 #43)", () => desk("one", async (root) => {
    const doc = $(".wd-doc", root);
    const sh = new KeyboardEvent("keydown", { key: "Tab", shiftKey: true, bubbles: true, cancelable: true }); doc.dispatchEvent(sh);
    const t = new KeyboardEvent("keydown", { key: "Tab", bubbles: true, cancelable: true }); doc.dispatchEvent(t);
    return !sh.defaultPrevented && t.defaultPrevented || JSON.stringify([sh.defaultPrevented, t.defaultPrevented]);
  }));
  await check("menu items, rich notes and tag boxes show where the keyboard is (code review 2026-12-08 #43)", async () => {
    const d = document.createElement("div");
    d.innerHTML = `<div class="menu"><button type="button">A</button></div><div class="rich-text" contenteditable="true" tabindex="0">x</div><div class="tag-ed"><input class="tag-in"></div>`;
    document.body.appendChild(d);
    try {
      const out = [];
      for (const [sel, box] of [[".menu button", ".menu button"], [".rich-text", ".rich-text"], [".tag-in", ".tag-ed"]]) { $(sel, d).focus(); await wait(20); out.push(getComputedStyle($(box, d)).outlineStyle); }
      return out.every((x) => x === "solid") || out.join(",");
    } finally { d.remove(); }
  });
  await check("the import pop-up refuses a file too big for a video before reading it (code review 2026-12-08 #48)", async () => {
    let said = null;
    const toasts = [], back = stand(["toast"], [(m) => { toasts.push(m); said?.(); }]), keep = { ...IMP };
    try {
      IMP.tab = "file";
      importVideo({ id: "r-selftest", title: "Selftest", clips: [] });
      const send = (f) => new Promise((ok) => { said = ok; const inp = $("#modal-body .imp-file"), dt = new DataTransfer(); dt.items.add(f); inp.files = dt.files; inp.dispatchEvent(new Event("change")); setTimeout(ok, 5000); });   // (reading the file takes real time)
      await send(new File([new Uint8Array(8_000_100)], "big.json"));
      await send(new File(["a".repeat(2_000_100)], "long.json"));
      return toasts.length === 2 && /over/.test(toasts[0]) && /too long/.test(toasts[1]) || JSON.stringify(toasts);
    } finally { back(); Object.assign(IMP, keep); if ($("#modal").open) $("#modal").close(); }
  });
  await check("Captions → Export & open opens the site's tab at the click and closes it when the export fails (code review 2026-12-08 #46)", async () => {
    const site = S.sites.find((x) => /^https?:\/\//.test(x.url || "")), host = document.createElement("div");
    host.innerHTML = `<details id="cap-ed"></details><select id="cap-site"><option value="${esc(site.id)}" selected>x</option></select><button type="button" id="cap-go">Go</button>`;
    document.body.appendChild(host);
    const log = []; let fail = true;
    const back = stand(["tabNow", "call", "toast"], [() => { log.push("tab"); return { go: (u) => log.push("go " + u), close: () => log.push("close") }; },
      async (m, p) => { log.push(m + " " + p.replace(/^reels\/[^/]+\//, "")); if (p.endsWith("/export") && fail) throw new Error("x"); return { name: "v.mp4" }; }, () => {}]);
    try {
      wireCaptions({ id: "r-selftest", title: "V" });
      $("#cap-go", host).click(); await wait(80);
      const first = log.join(", "); log.length = 0; fail = false;
      $("#cap-go", host).click(); await wait(80);
      const second = log.join(", ");
      return first === "tab, POST export, close" && second.startsWith(`tab, POST export, go ${site.url}`) || first + " | " + second;
    } finally { back(); host.remove(); }
  });
  await check("a new idea's picture previews are let go (code review 2026-12-08 #46)", async () => {
    go("ideas"); for (let i = 0; i < 50 && !$("#ni-tpl"); i++) await wait(100);
    const revoked = [], rv = URL.revokeObjectURL, keep = { ...ideaDraft, files: [...ideaDraft.files] };
    URL.revokeObjectURL = (u) => { revoked.push(u); return rv.call(URL, u); };
    const back = stand(["call", "uploadIdeaPictures", "toast"], [async (m, p) => m === "POST" && p === "ideas" ? { id: "i-selftest" } : {}, async () => {}, () => {}]);
    try {
      newIdeaDialog();
      const inp = $("#ni-file"), dt = new DataTransfer();
      for (const n of ["a", "b"]) dt.items.add(new File([new Uint8Array(8)], `${n}.png`, { type: "image/png" }));
      inp.files = dt.files; inp.dispatchEvent(new Event("change")); await wait(80);
      const urls = ideaDraft.files.map((x) => x.url);
      $("#modal-body [data-unpick]")?.click(); await wait(50);
      ideaDraft.title = "selftest";
      $("#ni-save").click(); await wait(150);
      return urls.length === 2 && urls.every((u) => revoked.includes(u)) || JSON.stringify({ urls, revoked });
    } finally { URL.revokeObjectURL = rv; back(); Object.assign(ideaDraft, keep); if ($("#modal").open) $("#modal").close(); go("home"); await wait(300); }
  });
  // Auto-pilot (2026-12-08): the agent autopilot add-on's page and Connections → AI agents (reads only)
  const apOn = () => typeof agentsOn === "function" && agentsOn() && ADDONS["agent-autopilot"]?.autopilot;
  for (let i = 0; i < 50 && agentsOn?.() && !ADDONS["agent-autopilot"]?.autopilot; i++) await wait(100);   // (its script loads after the studio's)
  await check("Auto-pilot is in the left menu with its icon and draws its page (2026-12-08)", async () => {
    if (!apOn()) return true;
    const nav = document.querySelector('[data-nav="autopilot"]');
    go("autopilot");
    for (let i = 0; i < 40 && !document.querySelector(".ap-page"); i++) await wait(100);
    const tabs = document.querySelectorAll("#ap-side [data-apside]").length;
    document.querySelector("#ap-settings")?.click(); await wait(200);   // (2026-12-09) the shared settings are in a pop-up
    const sets = $("#modal").open ? document.querySelectorAll("#modal-body [data-apset]").length : 0;
    if ($("#modal").open) $("#modal").close();
    const got = { nav: !!nav?.querySelector("img[src='/addons/agent-autopilot/page/icons/autopilot.svg']"), page: !!document.querySelector(".ap-page"), input: !!document.querySelector("#ap-input"), tabs, sets };
    go("home"); await wait(200);
    return got.nav && got.page && got.input && tabs === 2 && sets === 4 || JSON.stringify(got);
  });
  await check("Connections has an AI agents tab offering the providers from settings.txt and Other (2026-12-08)", async () => {
    if (!apOn()) return true;
    go("ai-agents");
    for (let i = 0; i < 40 && !document.querySelector(".ap-preset"); i++) await wait(100);
    const got = { tab: [...document.querySelectorAll(".page-tabs .pt-tab")].some((a) => /AI agents/.test(a.textContent)), presets: document.querySelectorAll(".ap-preset").length,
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
  const glbAt = GLB_AT;   // (the test suite passes a .glb it uploaded; without one, this check is skipped there)
  if (glbAt) await check("a 3D model read for its poster lets go of its graphics (code review 2026-12-08 #36)", async () => {
    const gls = [], gc = HTMLCanvasElement.prototype.getContext;
    HTMLCanvasElement.prototype.getContext = function (...a) { const g = gc.apply(this, a); if (g && /webgl/.test(a[0])) gls.push(g); return g; };
    try {
      const buf = await (await fetch("/user-data/" + glbAt)).arrayBuffer();
      const r = await p3Read(new File([buf], "m.glb"));
      return !!r?.poster && gls.length >= 1 && gls.every((g) => g.isContextLost()) || JSON.stringify({ poster: !!r?.poster, gls: gls.length, lost: gls.map((g) => g.isContextLost()) });
    } finally { HTMLCanvasElement.prototype.getContext = gc; }
  });

  // (2026-12-09) the add-ons inside the 3D player work in the page: each prop engine that is installed makes a .glb, the Make a prop form
  // opens, builds and shows a preview; the movement maker's BoneDry makes a clip. With none installed this passes (nothing to check).
  await check("the 3D player's own add-ons make props and movements in the page", async () => {
    const a = ADDONS["3d-player"], isGlb = (g) => g instanceof ArrayBuffer && new Uint8Array(g, 0, 4).join() === "103,108,84,70";
    if (!a) return true;
    for (const e of a.propEngines || []) {
      const list = typeof e.recipes === "function" ? await e.recipes() : e.recipes;
      if (!list.length) return e.id + ": no recipes";
      if (!isGlb(await e.build(list[0], {}))) return e.id + ": " + list[0].id + " is not a .glb";
    }
    if (typeof a.makeClip === "function" && !isGlb(await a.makeClip("walk", {}))) return "BoneDry made no clip";
    if ((a.propEngines || []).length) {
      p3PropMaker();
      let state = "";
      for (let i = 0; i < 100 && !/^[✓✗]/.test(state); i++) { await new Promise((r) => setTimeout(r, 200)); state = document.querySelector("#modal-body .p3q-state")?.textContent || ""; }
      const saveOn = !document.querySelector("#modal-body .p3q-go")?.disabled;
      MODAL.dirty = false; $("#modal").close();
      if (!state.startsWith("✓") || !saveOn) return "the Make a prop form: " + state;
    }
    return true;
  });

  // (2026-12-10, Ayan) Make a 3D model: cards inside cards, each with ← Back; a maker opened from a card has a ← Back too
  await check("Make a 3D model's cards, their makers and the Back buttons", async () => {
    const wait = (ms) => new Promise((r) => setTimeout(r, ms)), body = () => document.querySelector("#modal-body");
    const titles = () => [...body().querySelectorAll("[data-m3d] b")].map((b) => b.textContent).join("|");
    const pick = (k) => body().querySelector(`[data-m3d="${k}"]`).click();
    addDialog("images", "model3d");
    if (titles() !== "Build from skeleton|Draw from scratch|Make a 3D movement") return titles();
    pick("skeleton"); if (titles() !== "Build a prop|Build a character") return titles();
    pick("prop"); if (titles() !== "Sculta|Pixel Studios 3D props maker") return titles();
    body().querySelector(".m3d-back").click(); pick("character"); if (titles() !== "Pixel Studios 3D character maker") return titles();
    body().querySelector(".m3d-back").click(); body().querySelector(".m3d-back").click();
    pick("scratch"); if (titles() !== "Draw a prop") return titles();
    pick("prop"); if (titles() !== "Sculta|Pixel Studios 3D props maker") return titles();
    if (installed("prop-maker") && installed("3d-player")) {
      pick("builtin");
      for (let i = 0; i < 40 && !body().querySelector("[data-add]"); i++) await wait(100);
      if (!body().querySelector(".modal-back")) return "Draw a prop has no Back";
      body().querySelector('[data-add="box"]').click();
      let state = "";
      for (let i = 0; i < 80 && !/^[✓✗]/.test(state); i++) { await wait(150); state = body().querySelector(".p3d-state")?.textContent || ""; }
      if (!state.startsWith("✓")) return "drawing a box: " + state;
      MODAL.dirty = false; $("#modal").close();
    } else { MODAL.dirty = false; $("#modal").close(); }
    addDialog("images", "model3d");
    pick("movement"); if (titles() !== "Build from skeleton|Import a clip file") return titles();
    pick("skeleton"); if (titles() !== "Pixel Studios 3D movements maker" || !body().textContent.includes("Based on BoneDry")) return titles();
    // with an add-on missing, its card says who to ask, and Back returns to the cards
    const addons = S.addons;
    try {
      S.addons = (S.addons || []).filter((a) => a.id !== "movement-maker");
      const had = ADDONS["movement-maker"]; delete ADDONS["movement-maker"];
      pick("maker"); await wait(200);
      const said = body().textContent.includes(ADDON_ASK);
      if (had) ADDONS["movement-maker"] = had;
      if (!said) return "a missing add-on: " + body().textContent.slice(0, 120);
      const back = body().querySelector(".modal-back"); if (!back) return "no Back on the missing add-on message";
      back.click(); await wait(200);
      if (titles() !== "Pixel Studios 3D movements maker") return "Back went to: " + titles();
    } finally { S.addons = addons; MODAL.dirty = false; $("#modal").close(); }
    return true;
  });

  const out = document.createElement("pre");
  out.id = "selftest-out";
  out.textContent = JSON.stringify(results);
  document.body.appendChild(out);
}
