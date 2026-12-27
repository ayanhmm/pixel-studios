// Page checks: Category, the button of its own beside Filters on the Catalog's pages with sections (2026-12-27).
import { wait } from "./helpers.js";

export default async function (check) {
  const main = () => document.querySelector("#main");
  const open = async (path) => {
    history.pushState({}, "", path); window.dispatchEvent(new PopStateEvent("popstate"));
    for (let i = 0; i < 50 && !(location.pathname === path && main().querySelector(".fx-menu")); i++) await wait(100);
    await wait(150);
  };

  await check("Category: Template blocks has it beside Filters, not in it; picking one changes the page, the button and the address, and closes the list", async () => {
    try {
      await open("/catalog/motion-instructions");
      const menu = main().querySelector(".cat-menu"), filters = main().querySelector(".fx-menu");
      if (!menu) return "no Category button";
      const beside = menu.previousElementSibling?.matches(".f-q") && menu.nextElementSibling === filters, inside = !!filters.querySelector(".fx-tabs, .re-tabs");
      const tab = catTabs().find((t) => catShort(t) === "Characters");
      menu.open = true; tab.click();
      for (let i = 0; i < 30 && main().querySelector(".cat-val")?.textContent !== "Characters"; i++) await wait(100);
      await wait(200);
      const said = main().querySelector(".cat-val")?.textContent, shut = !main().querySelector(".cat-menu[open]"), one = main().querySelectorAll(".cat-menu").length;
      const address = decodeURIComponent(location.search).includes("category:characters");
      return beside && !inside && said === "Characters" && shut && one === 1 && address || JSON.stringify({ beside, inside, said, shut, one, address });
    } finally { go("home"); await wait(200); }
  });

  await check("Category: a page whose only choice it is has no empty Filters button; the Library's collections stay in Filters", async () => {
    try {
      if (S.addons?.some((a) => a.id === "motion-effects")) {
        await open("/catalog/motion-effects");
        const f = main().querySelector(".fx-menu"), rows = [...f.querySelectorAll(".fx-row:not(.fx-clear-row)")].filter((r) => !r.hidden).length;
        if (!main().querySelector(".cat-menu") || f.hidden !== !rows) return JSON.stringify({ cat: !!main().querySelector(".cat-menu"), hidden: f.hidden, rows });
      }
      await open("/library/images");
      const kept = !!main().querySelector(".fx-menu .fx-tabs nav[data-mtabs]"), none = !main().querySelector(".cat-menu"), shown = !main().querySelector(".fx-menu").hidden;
      return kept && none && shown || JSON.stringify({ kept, none, shown });
    } finally { go("home"); await wait(200); }
  });
}
