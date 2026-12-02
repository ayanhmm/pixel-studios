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
  await check("a drawing is written as XML (a non-breaking space stays a character)", () => {
    const g = document.createElementNS("http://www.w3.org/2000/svg", "g"), t = document.createElementNS("http://www.w3.org/2000/svg", "text");
    t.textContent = "a b"; g.appendChild(t);
    const xml = new XMLSerializer().serializeToString(g);
    return !new DOMParser().parseFromString(`<svg xmlns="http://www.w3.org/2000/svg">${xml}</svg>`, "image/svg+xml").querySelector("parsererror") || xml;
  });

  const out = document.createElement("pre");
  out.id = "selftest-out";
  out.textContent = JSON.stringify(results);
  document.body.appendChild(out);
}
