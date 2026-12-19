// Platform wide bug fixes, third round (2026-12-18): one Create pop-up with tabs on Global instructions and Creation styles, the
// command palette (⌘K), a project page's tabs as the first thing on the page (pinned under the top bar) with Export in its
// Description tab, the clips editor without its second header, and Workshop pages opening their windows inside the page.
import { wait, stand } from "./helpers.js";

export default async function (check) {
  // ---- Global instructions / Creation styles: one Create, and its pop-up has the "From samples" tab
  await check("Global instructions has one Create button, and its pop-up has Write your own and From samples tabs", async () => {
    go("instructions"); await wait(300);
    const main = $("#main"), news = $$(".lib-new", main), samples = $$(".lib-samples", main);
    let tabs = "";
    if (news[0]) { news[0].click(); await wait(80); tabs = $$("#modal-body [data-libtab]").map((b) => b.dataset.libtab).join(","); }
    if ($("#modal").open) $("#modal").close();
    go("home"); await wait(200);
    return (news.length === 1 && samples.length === 0 && tabs === "new,samples") || JSON.stringify({ news: news.length, samples: samples.length, tabs });
  });

  // ---- the command palette
  await check("the command palette lists pages, actions and shortcuts, finds by words, and ⌘K is its shortcut", () => {
    const all = cmdkItems(), labels = all.map((x) => x.label);
    const pages = ["Home", "Projects"].every((l) => labels.includes(l));
    const found = all.filter((x) => cmdkScore(x, ["proj"]) >= 0).some((x) => x.label === "Projects") && all.every((x) => cmdkScore(x, ["zzqqxx"]) < 0);
    const key = KEYMAP.defs.find((d) => d.id === "palette");
    const ok = pages && found && key && key.keys.includes("mod+k") && !labels.some((l) => /command palette/i.test(l));
    return ok || JSON.stringify({ pages, found, key: key?.keys });
  });
  await check("the command palette opens with its search, narrows the list as you type, and closes again", async () => {
    openCommandPalette(); await wait(50);
    const box = $("#cmdk"), q = $(".cmdk-q", box), before = $$(".cmdk-i", box).length;
    q.value = "projects"; q.dispatchEvent(new Event("input")); await wait(30);
    const after = $$(".cmdk-i", box).length, first = $(".cmdk-i .cmdk-l", box)?.textContent;
    const open = box.open;
    box.close();
    return (open && before > after && after > 0 && /Projects/.test(first) && !box.open) || JSON.stringify({ open, before, after, first });
  });

  // ---- a project's page: tabs first (pinned with the top menu), Export and Edit in the Description tab
  await check("a project's page starts with its tab bar, and Export and Edit project are in its Description tab", async () => {
    const p = (S.projects || [])[0];
    if (!p) return true;   // no project in this install
    go(p.id); await wait(300);
    const main = $("#main"), first = main.firstElementChild;
    const tabsFirst = !!first && first.matches("nav.sub-nav.pj-tabs");
    const exp = $("#export-project", main), edit = $("#edit-project", main);
    const inAbout = !!exp && !!edit && !!exp.closest(".pj-about-head") && !!edit.closest(".pj-about-head");
    go("home"); await wait(200);
    return (tabsFirst && inAbout) || JSON.stringify({ first: first?.className, inAbout });
  });

  // ---- the clips editor: no second header; Import / Export / Templates editor in the clip panel, Compile and ⚠ in the Timeline tab
  await check("the clip panel's buttons: Import and Export always (the scene's template moved under the video on 2026-12-19)", () => {
    const scene = reelDocButtons(false, true), final = reelDocButtons(false, false), script = reelDocButtons(true, true);
    const ok = ["re-import", "re-export"].every((id) => scene.includes(`id="${id}"`)) && final.includes('id="re-export"') && ![scene, final, script].some((h) => h.includes('id="re-tpl"'));
    return ok || [scene, final].join(" | ");
  });
  await check("a video's page starts with its tabs, and Compile and its warnings are in the Timeline tab", async () => {
    const r = (S.reels || []).find((x) => x.project_id);
    if (!r) return true;   // no video in this install
    const was = RE.btab;
    RE.btab = "scenes"; go(r.project_id, r.id);
    for (let i = 0; i < 30 && !$("#main > nav.re-btabs"); i++) await wait(100);
    const main = $("#main"), first = main.firstElementChild, tools = $(".tl-tools", main);
    const ok = !!first && first.matches("nav.sub-nav.re-btabs") && !!tools && !!$("#re-warn", tools) && !!($("#build", tools) || $("#start-making", tools));
    const why = { first: first?.className, tools: !!tools };
    RE.btab = was; go("home"); await wait(200);
    return ok || JSON.stringify(why);
  });

  // ---- Workshop pages: a window opens inside the page, not as a pop-up, and the list comes back when it closes
  await check("on a Workshop page a window opens in the page's section (not a pop-up) and goes back when it closes; a window from outside the page stays a pop-up", async () => {
    const id = TOOL_ADDONS.map(([a]) => a).find((a) => installed(a) && ADDONS[a]?.page);
    if (!id) return true;   // no Workshop add-on in this install
    go("addon", id); await wait(400);
    const pane = $("#ws-pane"), nav = $("#main > .ws-tabs");
    if (!pane || !nav) { go("home"); await wait(200); return JSON.stringify({ pane: !!pane, nav: !!nav }); }
    const back = stand(["refresh"], [async () => {}]);
    try {
      WS.fromPage = true;   // as after a click on the page's own button
      modal("<h2>Selftest window</h2><p>Hello</p>", null, { nodirty: true }); await wait(50);
      const m = $("#modal"), inPage = pane.contains(m) && m.open && m.classList.contains("ws-inline") && $("#main").classList.contains("ws-busy");
      m.close();
      for (let i = 0; i < 20 && m.parentElement !== document.body; i++) await wait(50);   // its "close" event puts it back
      const pane2 = $("#ws-pane") || pane;
      const why = { parent: m.parentElement?.id || m.parentElement?.tagName, cls: m.className, open: m.open, hidden: pane2.hidden, busy: $("#main").classList.contains("ws-busy") };
      const gone = m.parentElement === document.body && !m.classList.contains("ws-inline") && pane2.hidden && !$("#main").classList.contains("ws-busy");
      WS.fromPage = false;   // from the top bar (Site Settings…) or the command palette: still a pop-up
      modal("<h2>Selftest pop-up</h2>", null, { nodirty: true }); await wait(50);
      const popup = m.open && m.parentElement === document.body && !m.classList.contains("ws-inline");
      m.close(); await wait(50);
      return (inPage && gone && popup) || JSON.stringify({ inPage, gone, popup, why });
    } finally { back(); if ($("#modal").open) $("#modal").close(); go("home"); await wait(200); }
  });
}
