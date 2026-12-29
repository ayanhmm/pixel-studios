// Page checks: the second round of platform-wide bug fixes (2026-12-18, the owner; issue #23). "N results" counts, Sort on
// every list, Remove all filters, the Contents menu, Create and New folder beside the search, the Projects page's layout,
// the Watermarks Create pop-up, a picture's warnings, and a video's copy kept on screen while it is fetched again.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  // ---- one wording for every count: "155 results"
  await check("a list's count reads N results, whatever the page called it", () => {
    const got = [resultsText("155 images · tagged rigged"), resultsText("1 video"), resultsText("1,204 sounds"), resultsCount(0), resultsCount(1)];
    return JSON.stringify(got) === JSON.stringify(["155 results", "1 result", "1204 results", "0 results", "1 result"]) || JSON.stringify(got);
  });

  // ---- Sort: the same choices on every list, kept per list
  await check("Sort orders a list by name either way, or by when it was added, and offers dates only where there are some", () => {
    const items = [{ name: "beta", created: "2026-12-02" }, { name: "Alpha", created: "2026-12-03" }, { name: "gamma", created: "2026-12-01" }];
    const was = prefs["ls-sort:selftest"], got = [];
    try {
      for (const k of ["az", "za", "newest", "oldest", ""]) { prefs["ls-sort:selftest"] = k; got.push(sortList("selftest", items).map((x) => x.name[0].toLowerCase()).join("")); }
      const withDates = sortSelect("selftest", items), without = sortSelect("selftest", [{ name: "x" }]);
      const ok = JSON.stringify(got) === JSON.stringify(["abg", "gba", "abg", "gba", "bag"]) && /newest/.test(withDates) && !/newest/.test(without) && /aria-label="Sort"/.test(without);
      return ok || JSON.stringify({ got, withDates: withDates.slice(0, 120), without: without.slice(0, 120) });
    } finally { if (was === undefined) delete prefs["ls-sort:selftest"]; else prefs["ls-sort:selftest"] = was; }
  });

  // ---- the Filters pop-up: what is on, and Remove all filters
  await check("the filters that are on are found (a Show menu, Semantic search), counted once each, and each can be turned off", () => {
    const holder = document.createElement("div");
    holder.innerHTML = `<div class="card"><div class="row"><input class="f-q" value=""><select class="f-kind"><option>All</option><option selected>Pictures</option></select>
      <button type="button" class="f-meaning" aria-pressed="true">Semantic search</button><select class="ls-sort"><option>Default order</option><option selected>A to Z</option></select></div></div>`;
    document.body.appendChild(holder);
    try {
      const btn = $(".f-meaning", holder); btn.onclick = () => btn.setAttribute("aria-pressed", "false");
      const on = fxActive(holder), n = on.reduce((a, x) => a + x.n, 0);
      on.forEach((x) => x.off());
      const after = fxActive(holder);
      return (n === 2 && after.length === 0 && $(".ls-sort", holder).selectedIndex === 1) || JSON.stringify({ n, after: after.length, sort: $(".ls-sort", holder).selectedIndex });
    } finally { holder.remove(); }
  });

  // ---- Contents: what each card shows
  await check("Contents hides only the parts turned off, on that page's cards, and never the name", () => {
    const was = prefs.cardFields;
    try {
      prefs.cardFields = { movements: { tags: true, steps: true } };
      ctStyle();
      const css = $("#ct-style").textContent;
      const ok = /\[data-ct-page="movements"\] \[data-ct="tags"\]/.test(css) && /\[data-ct="steps"\]/.test(css) && !/data-ct="desc"/.test(css)
        && Object.values(CARD_FIELDS).every((fs) => !fs.some(([f]) => f === "name"));
      return ok || css;
    } finally { prefs.cardFields = was; ctStyle(); }
  });

  // ---- Projects: the new layout, Create and New folder beside the search
  await check("Projects: its title in the top bar, Create in line with the search on the right, and New folder as an icon right of it", async () => {
    go("projects"); await wait(300);
    const main = $("#main"), create = $("#new-project", main), folder = $("#new-folder", main), q = $(".f-q", main);
    const row = create?.parentElement, sameRow = !!(row && q && row.contains(q) && folder?.parentElement === row);
    const ok = sameRow && /Create/.test(create.textContent) && folder.classList.contains("icon-btn") && folder.classList.contains("nf-btn")
      && $("#topbar .tb-title")?.textContent.includes("Projects") && !$(":scope > .card > p.muted", main);
    const why = { sameRow, create: create?.textContent, folder: folder?.className, title: $("#topbar .tb-title")?.textContent };
    go("home"); await wait(200);
    return ok || JSON.stringify(why);
  });

  // ---- Watermarks: the Watermark maker page itself makes a new one: Made from the creator here or created externally (no pop-up)
  await check("the Watermark maker (Workshop) is only the maker: the creator here and Create externally, no list", async () => {
    if (typeof renderMarkPage !== "function") return true;   // the watermarks add-on isn't in this install
    const box = document.createElement("div"); document.body.append(box);
    try { renderMarkPage("new", box); } finally { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); }
    const ways = $$("[data-way]", box).map((b) => b.dataset.way).join(","), seg = $$("[data-wmseg]", box).map((b) => b.dataset.wmseg).join(",");
    box.remove();
    return (ways === "creator,site" && seg === "what,place") || ways + " | " + seg;
  });

  await check("unsaved changes to a watermark wait while another one is on the page", async () => {
    if (typeof renderMarkPage !== "function") return true;
    const box = document.createElement("div"), had = S.watermarks; document.body.append(box);
    S.watermarks = [{ id: "wm-selftest", name: "Mine", kind: "text", text: "a" }];
    let got = "";
    try {
      renderMarkPage("wm-selftest", box); const n = $(".we-name", box); n.value = "Changed"; n.dispatchEvent(new Event("input", { bubbles: true }));
      renderMarkPage("new", box); const other = $(".we-name", box).value;
      renderMarkPage("wm-selftest", box); got = other + "|" + $(".we-name", box).value + "|" + WMED.dirty;
    } finally { S.watermarks = had; Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); box.remove(); }
    return got === "|Changed|true" || got;
  });

  await check("the watermark maker is empty again once a watermark is made, though the page was drawn anew meanwhile", async () => {
    if (typeof freshMaker !== "function") return true;
    const old = document.createElement("div"), box = document.createElement("div"); box.className = "lk-maker-host"; document.body.append(box);
    try {
      renderMarkPage("new", old); WMED.st.name = "Just made"; WMED.dirty = true; renderMarkPage("new", box); freshMaker(old);
      return $(".we-name", $("#wm-maker-host") || $(".lk-maker-host")).value === "" && !WMED.dirty;
    } finally { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); box.remove(); }
  });

  // ---- a picture's alerts: ⚠ on its card and in its ✎ Edit (2026-12-29: a tab, each with a switch, the owner's own)
  await check("a picture's alerts show as ⚠ on its card (a Contents part) and in its Alerts tab, those turned off too; none says so", () => {
    const x = { warnings: [{ kind: "Missing eyes", text: "It's rigged but has no eyes, so it never blinks." }], warnings_off: [{ kind: "Missing mouth", text: "No mouth." }] };
    const badge = alertBadge(x), box = itemAlertsHtml(x, alertsCopy({ off: ["Missing mouth"], own: [{ id: "a-1", text: "Mine" }] }), "picture"), none = itemAlertsHtml({}, alertsCopy(null), "picture");
    return (/⚠ 1/.test(badge) && /data-ct="warnings"/.test(badge) && /Missing eyes/.test(box) && /al-row is-off"[^]*Missing mouth/.test(box) && /Mine/.test(box) && alertBadge({}) === "" && /has no alerts/.test(none) && alertsSaved(alertsCopy(null)) === null) || badge + " | " + box;
  });

  // ---- moving a clip: the video's copy stays on screen while the new one is fetched (it flashed "Loading…" and lost its order)
  await check("a changed video on screen keeps showing its copy until the new one arrives", async () => {
    const id = "r-selftest-move", wasView = view.reelId;
    let asked = 0;
    const back = stand(["fetch"], [async (u) => { if (String(u).includes(id)) asked++; await wait(20); return { ok: false, status: 404, json: async () => ({}) }; }]);
    try {
      view.reelId = id; REELS_FULL.set(id, { id, clips: [] });
      staleReel(id);
      const kept = REELS_FULL.has(id);
      await wait(80);
      return (kept && asked === 1) || JSON.stringify({ kept, asked });
    } finally { back(); view.reelId = wasView; REELS_FULL.delete(id); FULL_FAILED.delete("reels" + id); }
  });
}
