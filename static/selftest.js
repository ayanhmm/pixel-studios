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

  const out = document.createElement("pre");
  out.id = "selftest-out";
  out.textContent = JSON.stringify(results);
  document.body.appendChild(out);
}
