// Page checks: the "from the Catalog" buttons beside choices that are Catalog cards, their switch in Site Settings, and the tags a
// maker gives by itself (2026-12-27, owner). Nothing is saved here.
import { wait } from "./helpers.js";

export default async function (check) {
  const box = (html) => { const d = document.createElement("div"); d.innerHTML = html; document.body.append(d); return d; };

  await check("a choice whose options are Catalog cards has a button that says so, and its link opens the card picked now", async () => {
    const bad = [], t = TPL().templates[0], d = box(`<div class="ss-grid">${overrideFields("data-x", {}, t.id)}<label>Template ${fromCatalog("")}</label>${tplSelect("data-t", t.id, "None")}</div>`);
    try {
      const all = [...d.querySelectorAll(".cat-i")];
      if (all.length !== TPL_SLOTS.length + 1) bad.push(`${all.length} buttons for ${TPL_SLOTS.length + 1} choices`);
      const cam = all.find((b) => b.dataset.catalog === "camera"), menu = d.querySelector('[data-x="camera"]');
      if (catalogLinkOf(cam)[0] !== "/catalog/camera") bad.push(`nothing picked: ${catalogLinkOf(cam)[0]}`);
      menu.value = menu.options[2].value;
      if (catalogLinkOf(cam)[0] !== `/catalog/camera?card=${menu.value}` || !catalogLinkOf(cam)[1].includes(blockOf(menu.value).name)) bad.push(catalogLinkOf(cam).join(" "));
      if (catalogLinkOf(all.at(-1))[0] !== `/catalog?card=${t.id}`) bad.push(catalogLinkOf(all.at(-1))[0]);
      cam.click(); await wait(30);
      const pop = document.querySelector("#help-pop"), a = pop.querySelector("a");
      if (pop.hidden || !/cards in the Catalog/.test(pop.textContent) || !a.getAttribute("href").includes("?card=") || a.target !== "_blank") bad.push("its pop-up: " + pop.textContent);
      pop.hidden = true;
      if (fromCatalog("no-such-page") !== "") bad.push("a page that isn't there still gives a button");
    } finally { d.remove(); }
    return !bad.length || bad.join("; ");
  });

  await check("title text's Flies in along has the button, to the Motion paths cards; a plain setting has none", () => {
    const b = TPL().blocks.find((x) => (x.settings || []).some((s) => s.key === "fx_path"));
    if (!b) return true;   // the motion effects add-on isn't in this install
    const d = box(blockSettingsFields(b, { fx_path: "Arc", fx_shape: "Circle" })), at = (key) => d.querySelector(`[data-bs="${key}"]`).previousElementSibling.querySelector(".cat-i");
    const path = at("fx_path"), shape = at("fx_shape"), out = [path && catalogLinkOf(path)[0], shape && catalogLinkOf(shape)[0], !!at("fx_path_turn")].join();
    d.remove();
    return out === "/catalog/motion-effects/motion-paths?card=Arc,/catalog/motion-effects/morph,false" || out;   // (no Morph card is called Circle alone)
  });

  await check("a link to a card brings it into view and outlines it, on a later page of the list too", async () => {
    const was = CARD_WANTED;
    try {
      go("templates", "movements"); await wait(300);
      const cards = [...document.querySelectorAll("#main .tp-card")], id = cards.at(-1)?.dataset.mvc;
      if (!id) return "no movement cards";
      CARD_WANTED = id; render(); await wait(200);
      const on = [...document.querySelectorAll(".card-wanted")].map((c) => c.dataset.mvc).join();
      return on === id || `outlined: ${on || "none"}, wanted ${id}`;
    } finally { clearTimeout(showWantedCard.t); CARD_WANTED = was; go("home"); }
  });

  await check("Site Settings: Catalog buttons hides and shows them, and the ? buttons keep their own switch", () => {
    const s = SITE_SETTINGS.find((x) => x.id === "catalogbtn"), was = s.get(), helpWas = document.documentElement.classList.contains("hide-help"), d = box(help("x") + fromCatalog("camera"));
    const seen = () => [...d.children].map((x) => getComputedStyle(x).display !== "none").join();
    try {
      setHelpHidden(false); s.set(1); const both = seen(); s.set(0); const noCards = seen(), kept = localStorage.getItem("ps-hide-catalog-buttons"); s.set(1); setHelpHidden(true); const noHelp = seen();
      return both === "true,true" && noCards === "true,false" && kept === "1" && noHelp === "false,true" || [both, noCards, kept, noHelp].join(" | ");
    } finally { s.set(was); setHelpHidden(helpWas); d.remove(); }
  });

  await check("a maker's own tags show from the start, can't be taken off, follow what is made, and are saved with yours", () => {
    const d = box(detailsBoard({ name: "A", tags: "mine", own: ["3d", "blocky 3d"], buttons: "" }));
    try {
      const own = () => [...d.querySelectorAll(".tag-chip.own")].map((x) => x.dataset.t).join(), first = own(), fixed = !d.querySelector(".tag-chip.own button"), tags = detailsOf(d).tags.join();
      detailsOwn(d, ["3d", "blocky 3d", "walk"]);
      return first === "3d,blocky 3d" && fixed && tags === "3d,blocky 3d,mine" && own() === "3d,blocky 3d,walk" && detailsOf(d).tags.join() === "3d,blocky 3d,walk,mine" || JSON.stringify({ first, fixed, tags, after: own(), all: detailsOf(d).tags });
    } finally { d.remove(); }
  });
}
