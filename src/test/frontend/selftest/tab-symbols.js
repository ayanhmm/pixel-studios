// Page checks: the row of tabs pinned under the top bar shows symbols that slide open to their names (2026-12-25).
import { wait } from "./helpers.js";

export default async function (check) {
  await check("the pinned tabs are symbols on every page: each has its own picture, closed until pointed at (the open tab stays open), keeps its name for screen readers, and still opens its section", async () => {
    const wasLook = prefs.topTabs; applyTopTabs("open");
    const bad = [], seen = new Set(), nav = () => document.querySelector("#main > nav.sub-nav:first-child");
    const places = [["all"], ...Object.keys(CONN_PAGE).map((p) => [p]), ["template-editor"], ...Object.keys(ADDON_PAGES).map((p) => [p]),
      ...(S.projects || []).slice(0, 1).map((p) => [p.id]), ...Object.keys(ADDONS).filter((id) => ADDONS[id].page).map((id) => ["addon", id])];
    for (const [page, id] of places) {
      go(page, id); await wait(300);   // (a tab takes 0.22 s to open or close)
      const row = nav(); if (!row) continue;
      const tabs = [...row.querySelectorAll(".re-tab")], where = id || page;
      seen.add(where);
      tabs.forEach((t) => {
        const name = t.querySelector(":scope > .tab-name")?.textContent.trim(), pic = t.querySelector(":scope > .tab-ic :is(svg, img)");
        const wide = t.querySelector(".tab-name")?.getBoundingClientRect().width || 0;
        if (!name) bad.push(`${where}: a tab without its name`);
        else if (!pic) bad.push(`${where}: "${name}" has no symbol (TAB_SYMBOLS, js/ui/tab-symbols.js)`);
        else if (t.matches(".on") ? wide < 20 : wide > 1 && !t.matches(":hover, :focus-visible")) bad.push(`${where}: "${name}" is ${Math.round(wide)} px wide, ${t.matches(".on") ? "but it is the open tab" : "but nobody points at it"}`);
      });
      const pics = tabs.map((t) => t.querySelector(".tab-ic")?.innerHTML);
      if (new Set(pics).size !== pics.length) bad.push(`${where}: two tabs share a symbol`);
    }
    if (seen.size < 5) bad.push("only these had a pinned row: " + [...seen]);
    const names = document.createElement("div"); names.innerHTML = `<button class="re-tab">Clips editor <span class="muted">6</span></button>`;
    if (tabWords(names.firstChild) !== "Clips editor") bad.push("a tab's count was read as part of its name");
    const p = (S.projects || [])[0];
    if (p) {
      go(p.id); await wait(120);
      nav()?.querySelector('[data-pj-tab="about"] .tab-ic')?.dispatchEvent(new MouseEvent("click", { bubbles: true })); await wait(120);
      if (!nav()?.querySelector('[data-pj-tab="about"].on .tab-ic')) bad.push("pressing a symbol didn't open its section");
    }
    applyTopTabs(wasLook); go("home");
    return !bad.length || bad.join("; ");
  });

  await check("Site Settings: Top tabs picks one of three looks, each says what it does; the ? and hover label switches are in Appearance; Developer tools holds Feature flags and Develop app (2026-12-25)", async () => {
    const bad = [], keep = prefs.topTabs, m = () => document.querySelector("#modal"), pick = (v) => m().querySelector(`[data-toptabs-set="${v}"]`);
    try {
      go("all"); await wait(150);
      siteSettings({ group: "help" }); await wait(60);   // the category that went: it opens Appearance
      const row = m().querySelector("[data-ss=toptabs]");
      if (!row?.querySelector(".help-i")) bad.push("no ? beside Top tabs");
      if ([...row.querySelectorAll(".seg-b")].some((b) => !b.dataset.tip) || row.querySelectorAll(".seg-b").length !== 3) bad.push("not three options with a hover label each");
      if (!["boxes", "tplaces", "helpbtn", "hovertips"].every((id) => m().querySelector(`[data-ss=${id}]`))) bad.push("a setting isn't in Appearance");
      if (m().querySelector('[data-ss-group="help"], [data-ss-group="flags"], [data-ss-group="storage"]')) bad.push("an old category is still listed");
      const other = () => document.querySelector("#main > nav.sym-tabs .sym-tab:not(.on)"), name = () => other().querySelector(".tab-word"), pic = () => other().querySelector(".tab-ic").getBoundingClientRect();
      for (const [look, ok] of [["named", () => pic().width === 24 && name().getBoundingClientRect().top >= pic().bottom], ["names", () => pic().width === 0 && other().getBoundingClientRect().width > 40],
        ["open", () => pic().width === 28 && other().querySelector(".tab-name").getBoundingClientRect().width < 2]]) {
        pick(look).click(); for (let i = 0; i < 40 && (i < 2 || !ok()); i++) await wait(100);   // (a busy browser draws it later)
        if (!pick(look).classList.contains("on") || prefs.topTabs !== look || !ok()) bad.push(`"${look}" doesn't look as it says`);
      }
      siteSettings({ group: "storage" }); await wait(60);
      if ([...m().querySelectorAll(".ss-pane [data-ss]")].map((x) => x.dataset.ss).join() !== "autosave,storage") bad.push("Saving doesn't hold autosave and storage");
      siteSettings({ group: "flags" }); await wait(60);
      const subs = [...m().querySelectorAll(".ss-subcat")].map((x) => x.textContent).join();
      if (subs.replace(/,Dev test studio$/, "") !== "Feature flags,Develop app") bad.push("Developer tools lists: " + subs);
      if (!m().querySelector('[data-ss-panel="feature-flags"]')) bad.push("Feature flags didn't open");
      m().querySelector('[data-ss-pick="Develop app"]').click(); await wait(60);
      if (!m().querySelector('[data-ss-panel="dev-off"], [data-ss="dev-naming"]')) bad.push("Develop app is empty");
    } finally { if (m().open) m().close(); if (keep === undefined) delete prefs.topTabs; else prefs.topTabs = keep; savePrefs(); applyTopTabs(keep); go("home"); }
    return !bad.length || bad.join("; ");
  });
}
