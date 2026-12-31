// Developer tools (2026-12-24, owner; static/js/dev/): the administrator's feature flag, the three switches (all off at first),
// Alt+Shift+click naming with Copy as a prompt, Copy page state, and Show errors on screen. Each check puts the flag, the switches
// and anything it drew back the way they were.
import { wait, stand } from "./helpers.js";

// the flag and the switches for one check; after it they are put back and the tools follow them again
async function withDev(allowed, tools, fn) {
  const keepFeatures = S.config.features, keepTools = prefs.devTools;
  S.config.features = { ...(keepFeatures || {}), "developer-tools": allowed };
  prefs.devTools = tools;
  const back = stand(["copyText", "savePrefs"], [async () => true, () => {}]);
  try { devToolsApply(); return await fn(); } finally {
    back(); devNameClose();
    S.config.features = keepFeatures;
    if (keepTools === undefined) delete prefs.devTools; else prefs.devTools = keepTools;
    devToolsApply();
  }
}
// a stand-in box on the page for one check, taken off after
async function onHost(html, fn) {
  const host = document.createElement("div");
  host.innerHTML = html;
  document.body.append(host);
  try { return await fn(host); } finally { host.remove(); }
}
const altShiftClick = (el) => el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, shiftKey: true, altKey: true, button: 0, clientX: 20, clientY: 20 }));
const shiftClick = (el) => el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, shiftKey: true, button: 0, clientX: 20, clientY: 20 }));

export default async function (check) {
  await check("Developer tools: the flag ships false, the category says to contact the administrator, and no tool runs even if it was on before (2026-12-24)", () => withDev(false, { naming: true, pageState: true, errors: true }, () => {
    const off = SITE_SETTINGS.find((s) => s.id === "dev-off");   // Develop app says who to ask; the category itself stays, for Feature flags (2026-12-25)
    const said = SS_GROUPS.some(([g, , , has]) => g === "devtools" && !has) && off.when() && off.sub === "Develop app" && /contact the app administrator/i.test(off.panel.render());
    const none = !DEVT.applied.naming && !DEVT.applied.pageState && !DEVT.applied.errors && callWatch === null && showErrorWatch === null
      && !$("#dev-err-bubble") && !$("#dev-inspecting");
    const rows = ["dev-naming", "dev-pageState", "dev-errors"].every((id) => SITE_SETTINGS.some((s) => s.id === id && s.group === "devtools" && !s.when()));
    const keys = ["dev-naming", "dev-pageState", "dev-errors"].every((id) => KEYMAP.defs.some((s) => s.id === id && !s.available()));
    return (said && none && rows && keys) || JSON.stringify({ said, none, rows, keys });
  }));

  await check("Developer tools: with the flag on, the three switches start off and register nothing; turned on, each registers, and off takes it all away (2026-12-24)", () => withDev(true, undefined, () => {
    const offAtFirst = ["dev-naming", "dev-pageState", "dev-errors"].every((id) => { const s = SITE_SETTINGS.find((x) => x.id === id); return s.when() && s.get() === 0; })
      && callWatch === null && showErrorWatch === null && !$("#dev-err-bubble") && !$("#dev-inspecting");
    prefs.devTools = { naming: true, pageState: true, errors: true }; devToolsApply();
    const on = DEVT.applied.naming && callWatch === devCallSeen && showErrorWatch === devOnShowError && !!$("#dev-err-bubble")
      && (!$("#sidebar .rail-foot") || !!$("#dev-inspecting"));
    prefs.devTools = { naming: false, pageState: false, errors: false }; devToolsApply();
    const off = !DEVT.applied.naming && callWatch === null && showErrorWatch === null && !$("#dev-err-bubble") && !$("#dev-inspecting");
    return (offAtFirst && on && off) || JSON.stringify({ offAtFirst, on, off });
  }));

  await check("Alt+Shift+click naming: page > section > element, data-name wins over the guess, repeats get (2 of 3), and the selector finds that one element (2026-12-24)", () => onHost(
    `<section aria-label="Selftest shelf"><div class="card"><h3>First box</h3><button type="button" class="st-go">Open</button></div>
     <div class="card"><h3>Second box</h3><button type="button" class="st-go">Open</button></div>
     <div class="st-row"><button type="button" class="st-same">Save</button><button type="button" class="st-same">Save</button><button type="button" class="st-same">Save</button></div>
     <button type="button" class="st-named" data-name="Big green start">▶ Go</button></section>`,
    (host) => {
      const page = devPageName();
      const a = devNameOf(host.querySelector(".card:nth-child(2) .st-go"));
      const card = a === `${page} > Selftest shelf > Card "Second box" > "Open" button` || a;
      const b = devNameOf(host.querySelectorAll(".st-same")[1]);
      const count = / > "Save" button \(2 of 3\)$/.test(b) || b;
      const c = devNameOf(host.querySelector(".st-named"));
      const named = c.endsWith("> Big green start") || c;
      const sel = devSelectorOf(host.querySelectorAll(".st-same")[2]);
      const one = (document.querySelectorAll(sel).length === 1 && document.querySelector(sel) === host.querySelectorAll(".st-same")[2]) || sel;
      return [card, count, named, one].every((x) => x === true) || JSON.stringify({ card, count, named, one });
    }));

  await check("Copy as a prompt: one sentence with where it is, what it is, its selector and the address, and room for what to change (2026-12-24)", () => onHost(
    `<section aria-label="Selftest prompt"><button type="button" id="st-prompt-btn">Publish</button></section>`, (host) => {
      const p = devPromptOf(host.querySelector("#st-prompt-btn"));
      return (p.startsWith(`On ${devPageName()} > Selftest prompt, the "Publish" button (selector #st-prompt-btn, address ${location.pathname}`) && p.endsWith("<write what to change here>")) || p;
    }));

  await check("Alt+Shift+click naming: while on, Alt+Shift+click shows the name label and the page's own click doesn't run; plain Shift+click and plain clicks still reach the page; off, Alt+Shift+click works as before (2026-12-24)", () => withDev(true, { naming: true }, () => onHost(
    `<button type="button" class="st-shift">Shift me</button>`, async (host) => {
      let ran = 0; const btn = host.querySelector(".st-shift"); btn.addEventListener("click", () => { ran++; });
      altShiftClick(btn); await wait(10);
      const pop = $("#dev-name-pop"), shown = !!pop && /"Shift me" button/.test(pop.querySelector("[data-dev-name]").textContent)
        && !!pop.querySelector('[data-dev-copy="prompt"]') && !pop.querySelector('[data-dev-copy="state"]');
      const blocked = ran === 0;
      devNameClose();
      shiftClick(btn); const shiftOk = ran === 1 && !$("#dev-name-pop");   // plain Shift+click (multi-select) is left alone
      btn.click(); const plain = ran === 2;
      prefs.devTools = { naming: false }; devToolsApply();
      altShiftClick(btn); const back = ran === 3 && !$("#dev-name-pop");
      return (shown && blocked && shiftOk && plain && back) || JSON.stringify({ shown, blocked, shiftOk, plain, back });
    })));

  await check("Alt+Shift+click naming over an open window: the label is inside it, so its buttons are what a click there presses, not what is under them (2026-12-30)", () => withDev(true, { naming: true }, async () => {
    modal(`<h2>TEST</h2><div style="height:300px"><input class="st-under" style="width:100%;height:100%"></div>`, () => true);
    try {
      altShiftClick($("#modal .st-under")); await wait(30);
      const pop = $("#dev-name-pop"), b = pop?.querySelector('[data-dev-copy="name"]'), r = b?.getBoundingClientRect();
      const hit = r && document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);
      return (pop?.closest("dialog")?.open && (hit === b || b.contains(hit))) || JSON.stringify({ inside: !!pop?.closest("dialog"), hit: hit?.className || hit?.tagName });
    } finally { MODAL.dirty = false; $("#modal").close(); }
  }));
  // every floating box with a button in it: over an open window a press must reach that button, never what is under it (2026-12-30, owner)
  await check("Floating boxes over an open window can be pressed: the error box, the ? text, the page errors and the reload bar; the notices go back on the page when it closes (2026-12-30)", () => withDev(true, { errors: true }, async () => {
    const reach = (sel) => { const el = document.querySelector(sel), r = el?.getBoundingClientRect(), h = r && document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2); return !!h && (h === el || el.contains(h)); };
    const bad = [], keep = errorsList.slice();
    modal(`<h2>TEST ${help("What it is")}</h2><div style="height:320px"><input style="width:100%;height:100%"></div>`, () => true);
    try {
      showError("TEST error"); await wait(20); if (!reach("#errbox .eb-x")) bad.push("error box");
      if (!reach("#dev-err-bubble")) bad.push("errors bubble");
      $("#dev-err-bubble").click(); await wait(20); if (!reach("#dev-err-list .dev-x")) bad.push("errors list");
      $("#dev-err-list .dev-x").click(); $("#errbox .eb-x").click(); await wait(20);
      ffReloadBar(); await wait(20); if (!reach("#ff-reload-later")) bad.push("reload bar");
      $("#modal .help-i").click(); await wait(20); if (!HELP_POP.closest("dialog")) bad.push("? text"); HELP_POP.hidden = true;
      MODAL.dirty = false; $("#modal").close(); await wait(20);
      if ($("#ff-reload")?.parentElement !== document.body || !reach("#ff-reload-later")) bad.push("reload bar after the window closed");
      return !bad.length || bad.join(", ");
    } finally { $("#ff-reload")?.remove(); errorsList.length = 0; errorsList.push(...keep); renderAlerts(); MODAL.dirty = false; if ($("#modal").open) $("#modal").close(); }
  }));
  await check("A sound's Edit window has the voice studio and the Equaliser in a folded section of its Details, and its card has no button for them (2026-12-30)", async () => {
    const keep = S.audio; S.audio = [{ id: "st-snd", name: "TEST sound", kind: "music", duration: 2, url: "media/audio/none.mp3" }];
    let got = null, eq = null; const back = stand(["openInStudio"], [(x) => { got = x.id; }]), had = ADDONS["voice-studio"]; ADDONS["voice-studio"] = { ...had, eq: (o) => { eq = o.audio; } };
    try {
      const card = !/au-studio|au-eq/.test(audioLibrary());
      mediaEdit("audio", "st-snd"); const fold = $("#modal .dt-board .me-studio"), closed = !!fold && !fold.open;
      fold.open = true; fold.querySelector(".me-studio-go").click(); await wait(30);
      const shut = !$("#modal").open; mediaEdit("audio", "st-snd"); $("#modal .me-eq-go").click(); await wait(30);
      return (card && closed && shut && got === "st-snd" && eq === "st-snd" && !$("#modal").open) || JSON.stringify({ card, closed, shut, got, eq });
    } finally { back(); S.audio = keep; if (had) ADDONS["voice-studio"] = had; else delete ADDONS["voice-studio"]; MODAL.dirty = false; if ($("#modal").open) $("#modal").close(); }
  });

  await check("Copy page state: the address, page and last requests (method, address without its ?… values, status) and no request bodies (2026-12-24)", () => withDev(true, { pageState: true }, () => {
    callWatch("POST", "drawing/save?token=abc123", 200);
    callWatch("GET", "outline", 500);
    const t = devPageStateText({ skipModal: true });
    const ok = t.includes(`Address: ${location.pathname}`) && t.includes(`Page: ${devPageName()}`) && /POST \/api\/drawing\/save\?…\s+200/.test(t)
      && /GET \/api\/outline\s+500\s+✗ failed/.test(t) && !t.includes("abc123") && /Filters: /.test(t) && /Open pop-up: none/.test(t);
    prefs.devTools = { pageState: false }; devToolsApply();
    const cleared = DEVPS.calls.length === 0 && callWatch === null;
    return (ok && cleared) || JSON.stringify({ ok, cleared, t });
  }));

  await check("Show errors on screen: the bubble counts studio errors and page errors, the list has Copy for each, and Clear empties it (2026-12-24)", () => withDev(true, { errors: true }, async () => {
    showError("Selftest error", { method: "POST", path: "selftest?x=1", status: 418 });
    devErrAdd("Page error", "Selftest page error", "at selftest.js:1:1");
    const b = $("#dev-err-bubble"), counted = !!b && b.classList.contains("has") && /2/.test(b.textContent);
    b.click(); await wait(10);
    const l = $("#dev-err-list"), listed = !!l && l.querySelectorAll("[data-dev-errcopy]").length === 2 && /Request POST \/api\/selftest \(418\)/.test(l.textContent);
    l.querySelector("[data-dev-errclear]").click(); await wait(10);
    const cleared = DEVERR.list.length === 0 && /0/.test($("#dev-err-bubble").textContent) && !$("#dev-err-bubble").classList.contains("has");
    const i = errorsList.findIndex((e) => e.msg === "Selftest error"); if (i >= 0) errorsList.splice(i, 1);
    $("#errbox .eb-x")?.click();
    return (counted && listed && cleared) || JSON.stringify({ counted, listed, cleared });
  }));

  await check("Feature flags: Developer tools has its own row under Built into the studio, locked when the file marks it false (2026-12-24)", () => {
    const keep = { rows: FF.rows, features: FF.features, restart: FF.restart, failed: FF.failed };
    try {
      Object.assign(FF, { rows: [], restart: false, failed: "", features: [{ id: "developer-tools", name: "Developer tools", locked: true, user_off: false, on_now: false, on_next: false }] });
      const box = document.createElement("div"); box.innerHTML = ffPanelHtml();
      const cb = box.querySelector('[data-ff="developer-tools"]');
      const locked = !!box.querySelector(".ff-built") && !!cb && cb.disabled && !cb.checked && /marked false by the administrator/.test(box.textContent);
      FF.features = [{ id: "developer-tools", name: "Developer tools", locked: false, user_off: false, on_now: true, on_next: true }];
      box.innerHTML = ffPanelHtml();
      const free = !box.querySelector('[data-ff="developer-tools"]').disabled && box.querySelector('[data-ff="developer-tools"]').checked;
      return (locked && free) || JSON.stringify({ locked, free });
    } finally { Object.assign(FF, keep); }
  });
}
