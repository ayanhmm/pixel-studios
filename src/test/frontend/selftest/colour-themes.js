// Page checks: colour themes (2026-12-30, owner's spec part D): Default changes nothing on screen, the ready themes read well on both
// sides and keep success, warning and error green, amber and red, a scene looks the same under two themes, a damaged theme falls back
// to Default, the first paint puts the kept theme on the page as the studio would, and the nearest readable colour reads.
const SAMPLE_SEL = ["body", "button", "button.ghost", ".muted", "aside", ".top", "input", "label", "h2"];
const look = () => SAMPLE_SEL.map((sel) => { const el = document.querySelector(sel); if (!el) return [sel, null]; const c = getComputedStyle(el); return [sel, c.color, c.backgroundColor, c.borderTopColor, c.backgroundImage]; });
const keep = () => { const was = { colours: prefs.colours, colourVars: prefs.colourVars }; return () => { for (const k of ["colours", "colourVars"]) { if (was[k] === undefined) delete prefs[k]; else prefs[k] = was[k]; } ctApply(); savePrefs(); }; };
const hueOf = (h) => ctHsl(h)[0];

export default async function (check) {
  await check("Colours sits right under Light or dark in Site Settings → Appearance (2026-12-30)", () => {
    const i = SITE_SETTINGS.findIndex((s) => s.id === "theme");
    return SITE_SETTINGS[i + 1]?.id === "colours" && SITE_SETTINGS[i + 1].group === "appearance" && /Forest/.test(ctpRender()) || "not under Light or dark";
  });
  await check("with Default the studio's colours are exactly as before, and a theme taken off leaves nothing behind (2026-12-30)", async () => {
    const back = keep();
    try {
      delete prefs.colours; delete prefs.colourVars; ctApply(); await new Promise((r) => requestAnimationFrame(r));
      const before = JSON.stringify(look()), none = !document.getElementById("colour-theme") && !("colourVars" in prefs);
      prefs.colours = { pick: "forest", own: [] }; ctApply(); const themed = JSON.stringify(look());
      prefs.colours = { pick: "default", own: [] }; ctApply(); const after = JSON.stringify(look());
      return none && before === after && themed !== before && !document.getElementById("colour-theme") || JSON.stringify({ none, same: before === after, changed: themed !== before });
    } finally { back(); }
  });
  await check("each ready theme reads well on its light and dark side, and keeps success green, warning amber and error red (2026-12-30)", () => {
    const bad = [];
    for (const [id, , c] of CT_READY.filter(([, , c]) => c)) for (const light of [false, true]) {
      const s = c[light ? "light" : "dark"], t = ctTokens(s, light);
      ctChecks(s, light).forEach((x) => bad.push(`${id} ${light ? "light" : "dark"}: ${x.what} ${x.ratio}`));
      const ok = hueOf(t["--ok"]), warn = hueOf(t["--warn"]), red = hueOf(t["--bad"]);
      if (!(ok > 90 && ok < 170 && warn > 25 && warn < 55 && (red < 20 || red > 340))) bad.push(`${id}: meaning colours ${t["--ok"]} ${t["--warn"]} ${t["--bad"]}`);
      for (const k of ["ok", "warn", "bad"]) if (ctContrast(t[`--${k}-ink`], t[`--${k}-bg`]) < 4.5) bad.push(`${id}: ${k} badge`);
    }
    return !bad.length || bad.join("; ");
  });
  await check("a scene draws the same under two colour themes: a theme changes the studio, never a video (2026-12-30)", async () => {
    const back = keep(), b = (TPL().templates || []).find((x) => x.id === "two-characters") || TPL().templates[0];
    const frame = () => { const d = sceneDoc({ ...b.slots }, JSON.parse(JSON.stringify(b.settings || {})), { place: SAMPLE.place, chars: [], things: [], text: "Hello there", narration: "one two" }, { duration: 3, preview: true });
      // In a stage, as a still or the preview shows it. A colour counts where it is drawn: text colour only on an element with
      // text of its own (a box with no text only passes it on), a border only where it has width; a part not drawn (a <style>) has none.
      const s = document.createElement("div"); s.className = "tp-stage"; s.style.cssText = "position:fixed;left:-9999px;top:0;width:360px;height:640px;aspect-ratio:auto"; s.innerHTML = d.html; document.body.append(s);
      const id = s.firstElementChild?.id || "-", same = (t) => String(t).split(id).join("#scene");   // each draw gets its own random id
      try { return [same(d.html), ...[...s.querySelectorAll("*")].map((el, i) => { const c = getComputedStyle(el); if (c.display === "none") return `${i}:${el.tagName} not drawn`; const txt = [...el.childNodes].some((n) => n.nodeType === 3 && n.textContent.trim());
        return `${i}:${el.tagName}.${el.getAttribute("class") || ""} ${txt ? c.color : ""} ${c.backgroundColor} ${parseFloat(c.borderTopWidth) ? c.borderTopColor : ""} ${c.fill} ${c.stroke}`; }).map(same)]; } finally { s.remove(); } };
    try {
      prefs.colours = { pick: "default", own: [] }; ctApply(); const a = frame();
      prefs.colours = { pick: "sunset", own: [] }; ctApply(); const c = frame();
      const diffs = a.map((x, i) => x === c[i] ? "" : `${String(x).slice(0, 120)} → ${String(c[i]).slice(0, 120)}`).filter(Boolean);
      return !diffs.length && a.length === c.length || `the frame changed with the theme (${diffs.length}): ${diffs.slice(0, 3).join(" | ")}`;
    } finally { back(); }
  });
  await check("a damaged theme falls back to Default, and damaged kept colours are left off the page (2026-12-30)", () => {
    const back = keep();
    try {
      prefs.colours = { pick: "own-x", own: [{ id: "own-x", name: "Broken", dark: { main: "red", bg: "#000000", text: "#ffffff" }, light: { main: "#000000" } }] };
      const st = ctState(), css = ctCss({ dark: { "--bg": "url(x)", "--text": "#fff" }, light: { "--bg": "#ffffff;}" } });
      return st.pick === "default" && !st.own.length && css === "" || JSON.stringify({ st, css });
    } finally { back(); }
  });
  await check("the first paint in index.html puts the kept theme on the page exactly as the studio does (2026-12-30)", async () => {
    const html = await (await fetch("/index.html")).text(), code = html.match(/\/\/ \(2026-12-30\) the colour theme picked[\s\S]*?\n    \} catch \(e\) \{ \/\* no theme, or a damaged one: Default \*\/ \}/)?.[0];
    if (!code) return "no first-paint script";
    const vars = { dark: ctTokens(CT_READY[3][2].dark, false), light: ctTokens(CT_READY[3][2].light, true) }, made = [];
    const fakeDoc = { createElement: () => { const el = { textContent: "" }; made.push(el); return el; }, head: { appendChild() {} } };
    const fakeStore = { getItem: () => JSON.stringify({ colourVars: vars }) };
    new Function("localStorage", "document", code)(fakeStore, fakeDoc);
    const bad = []; new Function("localStorage", "document", code)({ getItem: () => "{bad" }, { createElement: () => bad.push(1), head: {} });
    return made[0]?.textContent === ctCss(vars) && !bad.length || "the first paint differs";
  });
  await check("the nearest readable colour reads (2026-12-30)", () => {
    const side = { main: "#3a3a3a", bg: "#111111", text: "#333333" }; let s = side;
    for (let i = 0; i < 5 && ctChecks(s, false).length; i++) s = ctFix(s, ctChecks(s, false)[0], false);
    return !ctChecks(s, false).length && ctHsl(s.main)[0] === ctHsl(side.main)[0] || JSON.stringify([s, ctChecks(s, false)]);
  });
}
