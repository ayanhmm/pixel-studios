// Page checks: how a scene is drawn.
import { wait, draw, base } from "./helpers.js";

export default async function (check) {
  // (2026-12-02) the owner's eight: the big text in the Layers' order, a template's motion on top, the Custom layout
  await check("a part only a later variant has moves once it shows; a face the first drawing has keeps its own way (2026-12-29)", () => {
    const u = "/user-data/selftest-parts.svg", kept = SVG_TEXT[u];
    SVG_TEXT[u] = '<svg xmlns="http://www.w3.org/2000/svg"><g id="ps-arm-l"/><g id="ps-mouth-a"/><g id="ps-head"/></svg>';
    try {
      const got = [partsOverScene(["head", "mouth-open"], [{ u }]), partsOverScene([], [{ u }]), partsOverScene(["head"], null)].map((x) => x.join(" "));
      return got.join("|") === "head mouth-open arm-l|arm-l mouth-a head|head" || JSON.stringify(got);
    } finally { if (kept === undefined) delete SVG_TEXT[u]; else SVG_TEXT[u] = kept; }
  });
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
    VO_SEL[c.id] = 1; const d = document.createElement("div"); d.innerHTML = voiceMoreBox(r, c, ""); delete VO_SEL[c.id];
    const got = d.querySelector(".vm-audio")?.selectedOptions[0]?.textContent || "";
    return got.startsWith("⚠ Its audio is gone") || got;
  });
}
