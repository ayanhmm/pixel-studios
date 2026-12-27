// Platform wide bug fixes, seventh round (2026-12-21, the owner's 28 points): Remove all filters (the open tag list folded on mouse
// down and moved the button away), Manim clips in the explainer catalog, Templates under the video page's Setup, lists that show 10
// rows at a time, the writer's guides search box, the ⌘K box's pins and folding sections, and the rest of the round below.
import { wait } from "./helpers.js";

// the owner's browser prefs a check changes are put back after it
async function keepPrefs(names, fn) {
  const was = Object.fromEntries(names.map((n) => [n, prefs[n]]));
  try { return await fn(); } finally { names.forEach((n) => { if (was[n] === undefined) delete prefs[n]; else prefs[n] = was[n]; }); savePrefs(); }
}
// a stand-in box on the page for one check, taken off after
async function onHost(html, fn) {
  const host = document.createElement("div");
  host.innerHTML = html;
  document.body.append(host);
  try { return await fn(host); } finally { host.parentNode?.removeChild(host); }
}

export default async function (check) {
  await check("Remove all filters: a mouse press inside the Filters pop-up keeps an open Tags list open, so the button under it doesn't move away (2026-12-21)", () => onHost(
    `<div class="fx-pop"><details class="im-filter" open><summary>Tags</summary><div>red</div></details><button type="button" class="fx-x">Remove all filters</button></div><button type="button" class="fx-out">outside</button>`,
    async (host) => {
      host.querySelector(".fx-x").dispatchEvent(new MouseEvent("mousedown", { bubbles: true }));
      const kept = host.querySelector(".im-filter").open;
      host.querySelector(".fx-out").dispatchEvent(new MouseEvent("mousedown", { bubbles: true }));
      const closed = !host.querySelector(".im-filter").open;
      return (kept && closed) || JSON.stringify({ kept, closed });
    }));

  await check("Remove all filters acts on the press itself (pointer down), not only on a click that a moving row can lose (2026-12-21)", () => {
    const src = String(typeof filtersMenu === "function" ? filtersMenu : "");
    return !src || /pointerdown/.test(src) || "no pointerdown on Remove all";
  });

  await check("Smart overlays catalog: a block's preview gets its data the way a real scene does (a Manim clip's address), so the clip shows (2026-12-21)", () => {
    if (typeof xbSampleScene !== "function" || !tplOf("story-card")) return true;   // the Smart overlays add-on is absent
    const doc = xbSampleScene({ id: "selftest-block", resolve: (d) => ({ ...d, url: "/media/x.mp4" }) }, { clip: "vid-x" });
    const data = doc?.[1]?.explainers?.[0]?.data || {};
    return (data.url === "/media/x.mp4" && data.clip === "vid-x") || JSON.stringify(data);
  });

  await check("Video page: Templates sit under Setup, not Components (2026-12-21)", () => {
    const setup = String(reelStyleTab), parts = String(reelPartsTab);
    return (/cmp-tpl/.test(setup) && !/id="cmp-tpl"/.test(parts)) || "Templates not under Setup";
  });

  await check("Long lists: a list of more than 10 rows shows 10 with a thin scroll bar; its search box hides the rows that don't match (2026-12-21)", () => onHost(
    listSearch("Search") + `<div class="cap-list">` + Array.from({ length: 15 }, (_, i) => `<label style="display:block"><input type="checkbox"> row ${i} ${i % 2 ? "odd" : "even"}</label>`).join("") + `</div>`,
    async (host) => {
      const box = host.querySelector(".cap-list"), q = host.querySelector(".list-q");
      capLists(); const capped = box.classList.contains("cap10");
      // a row's step (its height and the gap to the next: the page's styles may put margins between rows), not its height alone
      const h = box.getBoundingClientRect().height, rowH = box.children[1].getBoundingClientRect().top - box.children[0].getBoundingClientRect().top;
      const tenRows = !rowH || (h > rowH * 9.5 && h < rowH * 11);
      q.value = "odd"; q.dispatchEvent(new Event("input", { bubbles: true }));
      const shown = [...box.children].filter((r) => !r.hidden).length;
      return (capped && tenRows && shown === 7) || JSON.stringify({ capped, h, rowH, shown });
    }));

  await check("Long lists: the writer's guides in Site Settings → Rules and Prompts come with a search box and a 10-row list (2026-12-21)", () => {
    if (typeof writerGuidesBox !== "function") return true;   // Auto-pilot absent, or the box is private to its page
    return (/list-q/.test(String(writerGuidesBox)) && /cap-list/.test(String(writerGuidesBox))) || "no search or cap on the guides";
  });

  await check("⌘K box: ☆ pins a row into Pinned at the top, a section's name folds it, and typing still finds rows in a folded section (2026-12-21)", () => keepPrefs(["cmdkPins", "cmdkFold"], async () => {
    prefs.cmdkPins = []; prefs.cmdkFold = [];
    openCommandPalette(); await wait(50);
    const box = $("#cmdk");
    try {
      const pin = $(".cmdk-i[data-n='1'] .cmdk-pin", box), label = pin.closest(".cmdk-i").querySelector(".cmdk-l").textContent;
      pin.click(); await wait(20);
      const top = $(".cmdk-fold", box)?.dataset.g, first = $(".cmdk-i .cmdk-l", box)?.textContent;
      const g = $$(".cmdk-fold", box).find((b) => b.dataset.g !== "Pinned")?.dataset.g;
      const before = $$(".cmdk-i", box).length;
      $(`.cmdk-fold[data-g="${CSS.escape(g)}"]`, box).click(); await wait(20);
      const folded = $$(".cmdk-i", box).length < before;
      const q = $(".cmdk-q", box); q.value = label; q.dispatchEvent(new Event("input")); await wait(20);
      const found = $$(".cmdk-i .cmdk-l", box).some((x) => x.textContent === label);
      return (top === "Pinned" && first === label && folded && found) || JSON.stringify({ top, first, label, folded, found });
    } finally { box.close(); }
  }));

  await check("Workshop → Template editor opens its own page with two tabs, Overview and Templates desk, not Catalog → Templates (2026-12-21)", () => {
    const item = { href: wsToolHref(workshopTool("template-editor")) };
    const tabs = [...new DOMParser().parseFromString(tplEditorTabs("overview"), "text/html").querySelectorAll("[data-tple]")].map((a) => a.textContent);
    return (item?.href === addr("template-editor") && tabs.join("|") === "Overview|Templates desk" && PAGES.includes("template-editor")) || JSON.stringify({ href: item?.href, tabs });
  });

  await check("Projects: New folder asks where it goes (top level or inside any folder); Rename and Delete folder sit beside it, not on each folder's row (2026-12-21)", async () => {
    const html = new DOMParser().parseFromString(`<div>${projectTree("")}</div>`, "text/html");
    const rowButtons = html.querySelectorAll(".side-folder .folder-acts, [data-folder-rename]").length;
    folderDialog(); await wait(30);
    const opts = $$("#modal-body .fd-inside option").map((o) => o.value);
    $("#modal").close();
    const folders = projectFolders();
    return (rowButtons === 0 && opts[0] === "" && folders.every((f) => opts.includes(f)) && typeof folderPickDialog === "function") || JSON.stringify({ rowButtons, opts });
  });

  await check("Projects: a folder dragged over another folder's contents goes into it; the strip at the bottom takes a sub-folder to the top level (2026-12-21)", () => onHost(
    `<details class="side-folder" data-folder="A" open><summary>A</summary><div class="side-folder-body"><div class="folder-empty">Empty</div></div></details>
     <details class="side-folder" data-folder="B" open><summary>B</summary><div class="side-folder-body"><div class="folder-empty">Empty</div></div></details><div class="drop-top">top</div>`,
    (host) => {
      const was = DRAG;
      try {
        DRAG = { type: "folder", id: "B" };
        const into = dropTarget({ target: host.querySelector('[data-folder="A"] .folder-empty'), clientY: 0 });
        const self = dropTarget({ target: host.querySelector('[data-folder="B"] .folder-empty'), clientY: 0 });
        const topNone = dropTarget({ target: host.querySelector(".drop-top"), clientY: 0 });
        DRAG = { type: "folder", id: "A/C" };
        const top = dropTarget({ target: host.querySelector(".drop-top"), clientY: 0 });
        return (into?.cls === "drop-into" && !self && !topNone && top?.cls === "drop-into") || JSON.stringify({ into: into?.cls, self: !!self, topNone: !!topNone, top: top?.cls });
      } finally { DRAG = was; }
    }));

  await check("A project's Thumbnails are a box in its Branding tab (with its own Save), not in Default settings (2026-12-21)", () => {
    const p = (S.projects || [])[0] || { id: "x", name: "x" };
    const inDefaults = /pd-tmode/.test(defaultsCard(p)), box = thumbsBox(p);
    return (!inDefaults && /pd-tmode/.test(box) && /pj-thumbs-save/.test(box)) || JSON.stringify({ inDefaults });
  });

  await check("Filters and Sort: the extra filters and orders start hidden and do nothing; shown in Site Settings, they filter and order a list (2026-12-21)", () => {
    const pg = xfPage();
    return keepPrefs(["menuShow", "xf:" + pg, "xs:" + pg], () => {
      const xs = [{ id: "a", name: "Beta", tags: ["x"] }, { id: "b", name: "alpha", tags: [] }, { id: "c", name: "Gamma", tags: ["y", "z"] }];
      delete prefs.menuShow; prefs["xf:" + pg] = { hastags: "yes" }; prefs["xs:" + pg] = "za";
      const hidden = xfList(xs).map((x) => x.id).join("");
      menuShowSet("filters", "x:hastags", true); menuShowSet("sort", "x:za", true);
      const shown = xfList(xs).map((x) => x.id).join("");
      const startsOff = !menuShown("filters", "x:letter", false) && menuShown("filters", "tags") && FX_EXTRA.length >= 8 && SX_EXTRA.length >= 6;
      return (hidden === "abc" && shown === "ca" && startsOff) || JSON.stringify({ hidden, shown, startsOff });
    });
  });

  await check("Contents: every page's menu knows the extra parts (id, last change, size…), hidden in the menu and on the cards at first (2026-12-21)", () => keepPrefs(["menuShow"], () => {
    delete prefs.menuShow;
    const fields = ctFieldsOf("images").map(([f]) => f), off = ctOff("images");
    const html = ctWhen({ id: "abc123", created: "2026-01-02", size: 2048 });
    const inMenuAtFirst = ctShownInMenu("images", "x-id"), ownInMenu = ctShownInMenu("images", "tags");
    menuShowSet("contents", "images:x-id", true);
    const inMenuAfter = ctShownInMenu("images", "x-id");
    const aspects = ctFieldsOf("aspects").map(([f]) => f), aspectsOnce = aspects.filter((f) => f === "id").length === 1 && aspects.includes("x-id");
    return (fields.includes("x-id") && fields.includes("x-size") && off["x-id"] === true && /data-ct="x-id"/.test(html) && /data-ct="x-size"/.test(html) && !inMenuAtFirst && ownInMenu && inMenuAfter && aspectsOnce)
      || JSON.stringify({ fields, off, inMenuAtFirst, ownInMenu, inMenuAfter, aspects });
  }));

  await check("Site Settings has a Page menus category with Filters, Sort and Contents, each option an On / Off switch (2026-12-21)", () => {
    const ids = ["menus-filters", "menus-sort", "menus-contents"].map((id) => SITE_SETTINGS.find((s) => s.id === id));
    const grp = SS_GROUPS.some(([g]) => g === "menus");
    const rows = ids[0] ? (ids[0].panel.render().match(/data-mk="filters"/g) || []).length : 0;
    return (grp && ids.every(Boolean) && rows === FX_BASE.length + FX_EXTRA.length) || JSON.stringify({ grp, found: ids.map(Boolean), rows });
  });

  await check("Templates desk: ⬇ Export writes the template to a file and ⬆ Import reads it back as a new template (2026-12-21)", () => {
    const st = { name: "Selftest", note: "n", instructions_own: "", slots: { bg: "plain" }, settings: { a: 1 }, needs_own: {}, cast: null, sfx: [], elements: [], bg_motion: [] };
    const data = tplExportData(st), back = tplImportParse(JSON.stringify(data));
    let bad = "";
    try { tplImportParse(JSON.stringify({ kind: "x" })); } catch (e) { bad = e.message; }
    const html = tplFileButtons();
    return (data.kind === "pixel-studios-template" && back.name === "Selftest" && back.slots.bg === "plain" && back.settings.a === 1 && bad && /tp-import/.test(html) && /tp-export/.test(html)
      && tplFileName("My Card: v2") === "my-card-v2.template.json") || JSON.stringify({ kind: data.kind, back, bad });
  });

  await check("Site Settings → Feature flags: one On / Off per add-on, features inside indented, missing or locked ones off for good, and the add-on's box says you turned it off (2026-12-21)", async () => {
    const keep = { rows: FF.rows, restart: FF.restart, failed: FF.failed }, keepOff = S.addons_off_by_you;
    try {
      Object.assign(FF, { restart: true, failed: "", rows: [
        { id: "st-a", name: "Selftest A", depth: 0, present: true, locked: false, install_off: false, user_off: false, on_now: true, on_next: true },
        { id: "st-b", name: "Selftest B", depth: 1, present: true, locked: false, install_off: false, user_off: true, on_now: true, on_next: false },
        { id: "st-c", name: "Selftest C", depth: 0, present: false, locked: true, install_off: false, user_off: false, on_now: false, on_next: false },
        { id: "st-d", name: "Selftest D", depth: 0, present: true, locked: true, install_off: false, user_off: false, on_now: false, on_next: false }] });
      const box = document.createElement("div"); box.innerHTML = ffPanelHtml();
      const cb = (id) => box.querySelector(`[data-ff="${id}"]`);
      const grp = SS_GROUPS.some(([g]) => g === "devtools") && SITE_SETTINGS.some((s) => s.id === "feature-flags" && s.group === "devtools" && s.sub === "Feature flags");
      const ok1 = cb("st-a").checked && !cb("st-a").disabled && !cb("st-b").checked && cb("st-c").disabled && cb("st-d").disabled && !cb("st-d").checked;
      const nested = box.querySelector('[data-ff-row="st-b"]').style.paddingLeft !== box.querySelector('[data-ff-row="st-a"]').style.paddingLeft;
      const help = !!box.querySelector(".help-i[data-help]"), restart = !!box.querySelector(".ff-restart");
      S.addons_off_by_you = ["st-zz"];
      needAddOn("st-zz"); await wait(50);
      const said = !!document.querySelector("#modal .ff-byyou") && !!document.querySelector("#modal [data-open-flags]");
      if ($("#modal").open) $("#modal").close();
      return (grp && ok1 && nested && help && restart && said) || JSON.stringify({ grp, ok1, nested, help, restart, said });
    } finally { Object.assign(FF, keep); S.addons_off_by_you = keepOff; }
  });

  await check("Addresses: a pop-up opened from an item's card is named by the item's id, and picked tags by their ids; old addresses with names still open (2026-12-21)", () => {
    const keep = S.tag_ids;
    try {
      const card = document.createElement("figure"); card.dataset.img = "img-0123456789abcdef";
      card.innerHTML = `<button type="button" aria-label="Edit a very long picture name that would make a long address">✎ Edit</button>`;
      const old = document.createElement("figure"); old.dataset.img = "img-0a1b2c";
      old.innerHTML = `<button type="button">✎ Edit</button>`;
      const loose = document.createElement("div"); loose.innerHTML = `<button type="button" aria-label="Add audio">＋ Add audio</button>`;
      const a = popupNameOf(card.querySelector("button")), b = popupNameOf(old.querySelector("button")), c = popupNameOf(loose.querySelector("button"));
      S.tag_ids = { blue: "tag-00112233445566aa", "big sky": "tag-ffeeddccbbaa9988" };
      const ids = urlTags(["blue", "big sky"]), back = ["tag-00112233445566aa", "nature"].map(tagFromId);
      return (a === "edit~img-0123456789abcdef" && b === "edit~img-0a1b2c" && c === "add_audio"
        && ids.join("|") === "tag-00112233445566aa|tag-ffeeddccbbaa9988" && back.join("|") === "blue|nature") || JSON.stringify({ a, b, c, ids, back });
    } finally { S.tag_ids = keep; }
  });

  await check("3D player: Contents can hide the Horizontal and Vertical angle sliders under each model (2026-12-21)", async () => {
    if (typeof PS3D !== "object" || typeof PS3D.orbit !== "function") return true;   // the 3D player isn't installed here
    const had = CARD_FIELDS["ws-3d-player"];
    if (!had) CARD_FIELDS["ws-3d-player"] = [["angles", "Horizontal and vertical angle sliders"]];   // the page registers it when opened
    const out = await keepPrefs(["cardFields"], () => onHost(`<div data-ct-page="ws-3d-player"><div class="p3-card"><div class="v" style="width:50px;height:50px"></div><div class="i"></div></div></div>`, (host) => {
      PS3D.orbit(host.querySelector(".v"), {}, () => {}, { bar: host.querySelector(".p3-card") });
      const bar = host.querySelector(".ps3d-angles");
      prefs.cardFields = { ...(prefs.cardFields || {}), "ws-3d-player": { angles: true } }; ctStyle();
      const hidden = bar && getComputedStyle(bar).display === "none";
      prefs.cardFields = { ...(prefs.cardFields || {}), "ws-3d-player": { angles: false } }; ctStyle();
      const shown = bar && getComputedStyle(bar).display !== "none";
      const listed = CARD_FIELDS["ws-3d-player"].some(([f]) => f === "angles");
      return (bar?.dataset.ct === "angles" && hidden && shown && listed) || JSON.stringify({ ct: bar?.dataset.ct, hidden, shown, listed });
    }));
    if (!had) delete CARD_FIELDS["ws-3d-player"];
    ctStyle();
    return out;
  });

  await check("Workshop pages: a window shown in the page has no × at its top right; a real pop-up keeps it (2026-12-21)", () => {
    const m = $("#modal"), x = m.querySelector(".modal-x"), had = m.classList.contains("ws-inline");
    try {
      m.classList.add("ws-inline"); const inPage = getComputedStyle(x).display;
      m.classList.remove("ws-inline"); const popup = getComputedStyle(x).display;
      return (inPage === "none" && popup !== "none") || JSON.stringify({ inPage, popup });
    } finally { m.classList.toggle("ws-inline", had); }
  });

  await check("Auto-pilot chat: new lines are added below and the place you were reading stays (2026-12-21)", () => {
    const put = ADDONS["agent-autopilot"]?.apParts?.apLogPut;
    if (!put) return true;   // the add-on isn't here
    const lg = document.createElement("div");
    lg.style.cssText = "height:100px;overflow:auto;position:fixed;left:-9999px;top:0";
    document.body.append(lg);
    try {
      const a = Array.from({ length: 40 }, (_, i) => `<div class="ap-note" style="height:20px">line ${i}</div>`).join("");
      put(lg, a, true);
      const first = lg.firstElementChild;
      lg.scrollTop = 200;
      put(lg, a + `<div class="ap-note" style="height:20px">new</div>`, false);
      const kept = lg.firstElementChild === first, n = lg.children.length, top = lg.scrollTop;
      put(lg, a.replace("line 3<", "line three<"), false);
      const rewritten = lg.firstElementChild !== first && lg.children.length === 40;
      return (kept && n === 41 && (top === 200 || lg.scrollHeight === 0) && rewritten) || JSON.stringify({ kept, n, top, rewritten });
    } finally { lg.remove(); }
  });

  await check("Auto-pilot chat box: the eye button next to ▾ hides it, as ⌘J does (2026-12-21)", () => {
    const d = $("#ap-dock");
    if (!d || d.hidden) return true;   // no chat box on this page (Auto-pilot's own page, or the add-on isn't here)
    return keepPrefs(["apDockHidden", "apDock"], async () => {
      $("#apd-open")?.click();
      await wait(60);
      const eye = $("#apd-hide");
      if (!eye) return "no eye button in the open chat box";
      eye.click();
      await wait(60);
      const hidden = prefs.apDockHidden === true && $("#ap-dock").hidden;
      return hidden || JSON.stringify({ pref: prefs.apDockHidden, hidden: $("#ap-dock").hidden });
    });
  });

  await check("Workflows → Chats: a step's open questions show in All chats and in that step's tab, a message goes first to a step that can take one now, and the log line points to the answer above (2026-12-21)", async () => {
    const parts = ADDONS["agent-autopilot"]?.wfParts; if (!parts) return "no workflow page parts";
    const WF = parts.wf(), keep = { tab: WF.chatTab, to: WF.sayTo, open: WF.openAsks };
    try {
      const steps = [{ id: "n2", name: "Write" }, { id: "n3", name: "Build" }];
      const d = { run: { nodes: { n2: { state: "done", chats: ["ch-a"] }, n3: { state: "working", chat: "ch-b", chats: ["ch-b"] } } },
        chats: { "ch-a": { asks: [] }, "ch-b": { waiting: true, asks: [{ id: "ap-1", kind: "tool", tool: "build_video", text: "build_video" }] } } };
      WF.chatTab = "combined"; WF.sayTo = "";
      const all = parts.wfAsks(d, steps), to = parts.wfSayTargets(d, steps);
      const line = parts.wfLogEntry({ kind: "approval", text: "May I build?", approval: "ap-1", wf_step: "Build" }, true);
      WF.chatTab = "n2"; const inWrite = parts.wfAsks(d, steps);
      WF.chatTab = "n3"; const inBuild = parts.wfAsks(d, steps);
      const ok = all.length === 1 && all[0].cid === "ch-b" && all[0].step === "Build" && to.length === 2 && to[0].cid === "ch-a" && WF.sayTo === "ch-a"   /* a chat that can take a message now comes first */
        && line.includes("waits for your answer above") && inWrite.length === 0 && inBuild.length === 1;
      return ok || JSON.stringify({ all, to, line, inWrite, inBuild });
    } finally { WF.chatTab = keep.tab; WF.sayTo = keep.to; WF.openAsks = keep.open; }
  });
  await check("the Build queue pop-up: a long title takes one line above its status, never a narrow column, and a redraw leaves the pressed Cancel", async () => {
    const was = BUILDS.jobs, F = window.fetch; clearTimeout(BUILDS.timer);
    const jobs = [{ video: "selftest-a", kind: "scene", clip: "c1", scene: "The coin", title: "In this town, a smell has a price ".repeat(4), state: "building", position: 1, percent: 26, now: "Making The coin on this Mac (8 s so far, about 31 s in all)" }, { video: "selftest-b", kind: "video", title: "Short", state: "queued", position: 2 }];
    window.fetch = (u, o) => (String(u).endsWith("/api/builds") ? Promise.resolve(new Response(JSON.stringify({ jobs, failed: [] }), { headers: { "Content-Type": "application/json" } })) : F(u, o));
    try {
      await buildsPoll(); document.querySelector("#btn-builds").click(); await wait(60);
      const box = document.querySelector("#modal-body .bq-list"), t = box.querySelector(".cq-title"), about = box.querySelector(".cq-about"), a = t.getBoundingClientRect(), b = about.getBoundingClientRect();
      const wide = a.width > box.clientWidth * 0.5 && a.height < 30 && b.top >= a.bottom - 1, two = box.querySelectorAll(".cq-job").length === 2, fits = box.scrollWidth <= box.clientWidth + 1;
      queueRedraw(box, compilingList()); const c = box.querySelectorAll(".cq-cancel")[1]; c.focus(); jobs[0].percent = 40; await buildsPoll();
      const kept = document.activeElement?.dataset.cq === "selftest-b" && /40%/.test(box.textContent);
      return (wide && two && fits && kept) || JSON.stringify({ wide, two, fits, kept, w: a.width, h: a.height });
    } finally { window.fetch = F; BUILDS.jobs = was; MODAL.dirty = false; document.querySelector("#modal").close(); buildsPoll(); }
  });
}
