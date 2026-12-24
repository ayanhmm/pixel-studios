// ---- Site Settings → Developer tools (2026-12-24, owner). Built into the studio (core), not an add-on, and opt-in twice:
// 1. the administrator's feature flag: "features": {"developer-tools": true} in configs/features/feature-flags.json (shipped
//    false; a user-data/configs copy replaces the whole file). It is read when the studio starts and comes to the page as
//    S.config.features["developer-tools"]. Off: the Developer tools category says to contact the administrator, and the three
//    tools stay off whatever was chosen before.
// 2. the person's own switches, all off at first, kept in prefs.devTools = { naming, pageState, errors }:
//    - naming:    Shift+click names what you click (dev/element-names.js), with Copy name and Copy as a prompt; an "Inspecting"
//                 badge sits in the left menu while it's on. Shift+click is taken over everywhere while this is on.
//    - pageState: Copy page state (dev/page-state.js), from the name label and from this category.
//    - errors:    Show errors on screen (dev/errors-on-screen.js).
// A switch takes effect at once. A tool that is off adds no listener and keeps nothing (devToolsApply registers and removes them).
const DEVT = { applied: { naming: false, pageState: false, errors: false } };
const devAllowed = () => !!S.config?.features?.["developer-tools"];
const devToolOn = (k) => devAllowed() && !!prefs.devTools?.[k];
const DEV_TOOLS = [
  ["naming", "Shift+click names what you click", "Shift+click anything, pop-ups too, to see its name (page > section > element), its CSS selector and the address, with Copy name and Copy as a prompt. While this is on, Shift+click does nothing else (the workflow diagram's Shift+click picking waits until you turn it off).", "mod+alt+1"],
  ["pageState", "Copy page state", "A button that copies the page's state for a bug report: address, page and tabs, open pop-up, what is selected, saves waiting, Filters, Sort and Contents, the last 10 requests (method, address and status only) and the last errors.", "mod+alt+2"],
  ["errors", "Show errors on screen", "A small bubble in the bottom right corner counts page errors, failed requests and the studio's error messages; press it for the list, with Copy and Clear.", "mod+alt+3"],
];
function devToolsApply() {
  for (const [k] of DEV_TOOLS) {
    const want = devToolOn(k);
    if (DEVT.applied[k] === want) continue;
    DEVT.applied[k] = want;
    if (k === "naming") devNamingOn(want);
    if (k === "pageState") devPageStateOn(want);
    if (k === "errors") devErrorsOn(want);
  }
  devBadgeDraw();
}
function setDevTool(k, on) {
  if (!devAllowed()) { toast("Developer tools are turned off for this studio. " + ADDON_ASK); return; }
  prefs.devTools = { ...(prefs.devTools || {}), [k]: !!on }; savePrefs();
  devToolsApply();
  const [, title] = DEV_TOOLS.find(([x]) => x === k);
  toast(`${title}: ${on ? "on" : "off"}`);
}
// the "Inspecting" badge in the left menu, while Shift+click naming is on (so a Shift+click doing something else is no surprise)
function devBadgeDraw() {
  const foot = $("#sidebar .rail-foot"); if (!foot) return;
  let b = $("#dev-inspecting");
  if (!devToolOn("naming")) { b?.remove(); return; }
  if (b) return;
  foot.insertAdjacentHTML("afterbegin", `<button type="button" id="dev-inspecting" class="rail-btn dev-inspecting" aria-label="Inspecting: Shift+click names what you click. Open Developer tools"
    data-tip="Inspecting: Shift+click names what you click (Developer tools)">${typeof lineIcon === "function" ? lineIcon("target", 22) : ""}<span>Inspecting</span></button>`);
  $("#dev-inspecting").onclick = () => siteSettings({ group: "devtools" });
}
const devUnavailableHtml = () => `<div class="card" style="margin:6px 0"><b>Developer tools are turned off for this studio.</b><div class="muted" style="margin-top:4px">${esc(ADDON_ASK)}</div></div>`;
SS_GROUPS.splice(SS_GROUPS.findIndex(([g]) => g === "storage"), 0, ["devtools", "🛠", "Developer tools", () => devAllowed(), "Developer tools", devUnavailableHtml]);
DEV_TOOLS.forEach(([k, title, tip, key]) => {
  SITE_SETTINGS.push({ id: "dev-" + k, group: "devtools", title, tip, key: comboShow(key), when: () => devAllowed(),
    options: [[1, "On", "Turn it on"], [0, "Off", "Turn it off"]], get: () => (prefs.devTools?.[k] ? 1 : 0), set: (v) => setDevTool(k, Number(v) === 1) });
  defineShortcut({ id: "dev-" + k, area: "Developer tools", label: `Turn “${title}” on or off`, keys: [key], inModal: true, notInBox: true,
    available: () => devAllowed(), unavailableText: "Developer tools are turned off for this studio. " + ADDON_ASK, run: () => setDevTool(k, !prefs.devTools?.[k]) });
});
SITE_SETTINGS.push({ id: "dev-copy-state", group: "devtools", title: "Copy page state now", tip: "Copies the state of the page under this pop-up (Site Settings itself is left out).",
  button: "⧉ Copy page state", when: () => devToolOn("pageState"), run: () => copyText(devPageStateText({ skipModal: true }), $('[data-ss-run="dev-copy-state"]')) });
