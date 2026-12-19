// Platform wide bug fixes, fourth round (2026-12-19, the owner): Hide faulty under Images' Filters, Preview and Created time in
// Contents (Library cards and the video cards of All generations and a project's page), a Workshop page's Overview as cards with
// search, sort and Contents, the 3D player's words under the top bar's ? and its Import as a tab, and the Clips editor tab.
import { wait } from "./helpers.js";

export default async function (check) {
  // ---- Contents: Preview where a card has a picture or a player, Created time everywhere (off until it is ticked)
  await check("Contents offers Preview on the cards that show one and Created time on every list, which starts hidden", () => {
    const has = (pg, f) => (CARD_FIELDS[pg] || []).some(([k]) => k === f);
    const preview = ["images", "videos", "watermarks", "generations"].filter((pg) => !has(pg, "preview"));
    const created = Object.keys(CARD_FIELDS).filter((pg) => !has(pg, "created"));
    const was = prefs.cardFields;
    try {
      prefs.cardFields = {};
      const hidden = ctOff("images").created === true && !ctOff("images").preview;
      prefs.cardFields = { images: { created: false } };
      const shown = !ctOff("images").created;
      return (!preview.length && !created.length && hidden && shown) || JSON.stringify({ preview, created, hidden, shown });
    } finally { if (was === undefined) delete prefs.cardFields; else prefs.cardFields = was; }
  });
  await check("a card's created time is its own Contents part, and a card with no date shows none", () => {
    const a = ctWhen({ created: "2026-12-02T10:00:00Z" }), b = ctWhen({}), c = ctWhen({ created: "not a date" });
    return (/data-ct="created"/.test(a) && /Created/.test(a) && b === "" && c === "") || JSON.stringify({ a, b, c });
  });

  // ---- a Workshop page's Overview: cards, search, sort and Contents
  await check("a Workshop page's list is cards with a search box, Sort, a Show menu when there are kinds, and its own Contents list", () => {
    const key = "selftest-ws", page = "ws-" + key, items = [{ name: "beta", created: "2026-12-02", k: "x" }, { name: "Alpha", created: "2026-12-03", k: "y" }];
    const sorted = prefs[page + "sort"];
    try {
      prefs[page + "sort"] = "az";
      const w = workshopCards(key, items, { card: (x) => `<div class="ws-card" data-n="${esc(x.name)}"><b class="ws-name" data-ct="name">${esc(x.name)}</b>${ctWhen(x)}</div>`,
        fields: [["name", "Name"]], filters: { all: ["All", () => true], x: ["X only", (x) => x.k === "x"] } });
      const holder = document.createElement("div"); holder.innerHTML = w.html;
      const names = $$(".ws-card", holder).map((x) => x.dataset.n).join(",");
      const ok = !!$(`.ws-grid[data-ct-page="${page}"]`, holder) && !!$("input.f-q", holder) && !!$(".f-csort", holder) && !!$(".f-cfilter", holder)
        && names === "Alpha,beta" && CARD_FIELDS[page].map(([k]) => k).join(",") === "name,created";
      const one = workshopCards(key + "-1", items, { card: () => "", wide: true }).html;
      const single = !/f-cfilter/.test(one) && /ws-wide/.test(one) && /No|Nothing/.test(workshopCards(key + "-2", [], { card: () => "" }).html);
      return (ok && single) || JSON.stringify({ names, ok, single });
    } finally {
      if (sorted === undefined) delete prefs[page + "sort"]; else prefs[page + "sort"] = sorted;
      [page, page + "-1", page + "-2"].forEach((p) => delete CARD_FIELDS[p]);
    }
  });

  // ---- Images: Filters → Hide faulty
  await check("Images has Hide faulty with its ?, it leaves out pictures with warnings, and the address keeps it", async () => {
    const was = prefs.imgHideFaulty;
    try {
      prefs.imgHideFaulty = false;
      go("templates", "images"); await wait(400);
      const box = $("#main #im-faulty"), label = box?.closest("label.check");
      const helps = !!label && !!$(".help-i", label) && /warning/i.test($(".help-i", label)?.dataset.help || "");
      const picks = imgFaulty({ warnings: [{ kind: "x" }] }) && !imgFaulty({}) && !imgFaulty({ warnings: [] });
      let inUrl = false;
      if (box) { box.checked = true; inUrl = /faulty/.test(urlFilters()); box.checked = false; }
      return (!!box && helps && picks && inUrl && !/faulty/.test(urlFilters())) || JSON.stringify({ box: !!box, helps, picks, inUrl });
    } finally { prefs.imgHideFaulty = was; go("home"); await wait(200); }
  });

  // ---- the clips editor's tab is called Clips editor
  await check("a video's first tab is called Clips editor (it was Timeline)", () => {
    const t = RE_TABS.find(([k]) => k === "scenes");
    return (t && t[1] === "Clips editor" && !RE_TABS.some(([, l]) => l === "Timeline")) || JSON.stringify(t);
  });

  // ---- the 3D player: its long line is under the top bar's ?, and Import a 3D model is a button (its own section tab)
  await check("the 3D player's page has no line of words at the top, its ? says them, and Import a 3D model is a button", async () => {
    if (!installed("3d-player")) return true;   // not in this install
    go("addon", "3d-player"); await wait(500);
    const main = $("#main"), q = $("#topbar .help-i")?.dataset.help || "";
    const line = /play in scenes like drawn ones/.test(main.textContent || ""), imp = $(".p3-import", main) || $$("#main .ws-tabs button").find((b) => /Import a 3D model/.test(b.textContent));
    go("home"); await wait(200);
    return (!line && /play in scenes like drawn ones/.test(q) && !!imp) || JSON.stringify({ line, q: q.slice(0, 80), imp: !!imp });
  });
}
