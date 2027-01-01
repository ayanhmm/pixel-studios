// ------------------------------------------------------------ Publishing: an add-on (user-additional-features/publishing/,
// with a folder per platform in its user-accessible-dashboards/). The studio keeps each platform's name, its accounts'
// names and what was posted; everything else about posting is the add-on's, and fills the places below.
const NO_PUBLISH = "Publishing cannot connect. Ask the administrator.";
const PUBLISH_DOES = "Publishing sends your finished videos to your Instagram accounts and YouTube channels from the studio: you connect accounts, upload or schedule each video and see how posts are doing. What you've saved, and what was posted, stays on record meanwhile.";
const pubThere = (pl) => installed("publishing") && (!pl || installed("publishing-" + pl));
const publishing = () => pubThere() ? addOn("publishing") : null;   // its page part (null while missing, or loading)
const platformPage = (pl) => publishing() && pubThere(pl) ? addOn("publishing-" + pl) : null;   // a platform's
// What a place about publishing says while its add-on isn't there; pl names the platform where the place doesn't.
const noPublish = (pl = "") => `<div class="muted no-publish" style="font-size:var(--size-small)">${pl ? `${PLAT[pl].name}: ` : ""}${NO_PUBLISH}</div>`;
// A whole page that needs it: head, then the message and what publishing does.
function noPublishPage(head, pl) {
  $("#main").innerHTML = head + `<div class="card">${pubThere(pl) ? `<div class="empty">Loading…</div>`   // (its script is on the way)
    : `<div class="no-agent"><p><b>${NO_PUBLISH}</b></p><p class="muted">${PUBLISH_DOES}</p></div>`}</div>`;
}
function renderDashPage(pl) {
  if (platformPage(pl)) return publishing().dashboard(pl);
  noPublishPage(`<div class="card dash-head"><h2 class="row" style="gap:8px">${platformIcon(pl, 24)} ${PLAT[pl].name}</h2></div>`, pl);
}
// A project page's "Publishes to": its accounts (the add-on's buttons), and what's missing.
const publishesTo = (p) => !pubThere() ? noPublish()
  : (publishing()?.projectAccounts(p) || "") + PLATFORMS().filter((pl) => !pubThere(pl)).map((pl) => noPublish(pl)).join("");
// Posts scheduled earlier that came due without their publishing add-on were marked failed: an alert says so too.
function unsentAlerts() {
  if (!S.addons) return [];
  const missed = PLATFORMS().filter((pl) => !pubThere(pl)).flatMap((pl) => S.reels.flatMap((r) => recsOf(r, pl)
    .filter(([, x]) => x.state === "failed" && String(x.error).startsWith("Scheduled for ") && x.error.endsWith(NO_PUBLISH)).map(([acc]) => ({ r, acc }))));
  if (!missed.length) return [];
  const { r } = missed[0];
  return [{ cls: "bad", key: `unsent:${missed.map((m) => m.r.id + m.acc).join()}`, actions: [["Show", "show"]],
    html: `<b>${missed.length === 1 ? "A scheduled post didn't" : `${missed.length} scheduled posts didn't`} go out.</b> ${NO_PUBLISH}`,
    on: { show: () => { Object.assign(RE, { reel: r.id, sel: "", btab: "publish" }); go(r.project_id, r.id); } } }];
}

// ------------------------------------------------------------ rendering
const PAGES = ["addon", "home", "workshop", "projects", "dashboards", "all", "compiling", "render-sites", "bg-sites", "bg-video", "score-video", "score-audio", "ai-agents", "semantic-index", "ideas", "instructions", "library", "hashtags", "captions", "inbox", "watermarks", "thumbnails", "templates", "template", "template-editor", "cap-sites", "score-sites", "audio", "images", "clip-sites", "help-clipping", "help-instagram", "help-ideas", "help-inbox", "help-templates", "help-drawing-desk", "help-catalog", "help-local", "sites", "dash-instagram", "dash-youtube", "help", "help-agents"];
// The guides (⚙ ▾ → How to use) are a page of their own, without the left menu. The ← in the top bar goes to the
// intro page everywhere else; on the guides it goes back to the page you were on before opening them.
const isGuide = (pg) => pg === "help" || pg.startsWith("help-");
let lastPage = "/home";
// ← in the top bar goes back to the page you were on (like the browser's Back); on the first page you opened, to the intro page.
const TRAIL = [];
function topBack() {
  const guide = isGuide(view.page), b = $("#top-back");
  document.body.classList.toggle("guide-mode", guide);
  b.hidden = !guide;   // the Back button (bottom of the left rail) shows on the guides only (2026-12-17)
  if (!guide) lastPage = location.pathname;
  const here = location.pathname;
  if (TRAIL.at(-1) !== here) { if (TRAIL.at(-2) === here) TRAIL.pop(); else TRAIL.push(here); }
  const prev = TRAIL.at(-2);
  b.setAttribute("href", prev || "/intro");
  b.dataset.tip = prev ? "Back to the page you were on" : "Back to the intro page";
  b.setAttribute("aria-label", b.dataset.tip);
}
$("#top-back").addEventListener("click", (e) => {
  if (!TRAIL.at(-2)) return;   // nothing before: the link goes to the intro page
  e.preventDefault(); e.stopPropagation();
  history.back();
}, true);
let shownPath = null, shownPage = null;
// (2026-12-30) What closes when another page opens: small boxes that float over the page (menus, name labels, long lists). A box that
// lives outside #main isn't thrown out with the page, so its file adds what closes it here.
const PAGE_LEFT = new Set();
function resetFolds() {   // a new page: every section closed again
  for (const k in FOLD_STATE) delete FOLD_STATE[k];
  KEEP_OPEN.clear(); openDetails.clear(); openMarks.clear();
  for (const k in SEARCH) delete SEARCH[k];
  for (const k in SEARCH_DONE) delete SEARCH_DONE[k];
  addOn("agent-autopilot")?.reset();
}
// (2026-12-30) An address with no page says so: /my-project/my-video (names, not ids) opened Home without a word, and its ?make=all never ran.
// Once for an address, and not for one that was right before (a project or video deleted while it was open).
const ADDRESS_TOLD = new Set();
function tellWrongAddress() {
  const at = location.pathname, page = PAGES.includes(view.page), project = !page && projectOf(view.page);
  if (at === "/" || ADDRESS_TOLD.has(at)) return;
  ADDRESS_TOLD.add(at);
  if (page || project && (!view.reelId || reelOf(view.reelId))) return;
  toast(`Nothing at ${at}, so this is ${project ? "its project" : "Home"}. Addresses use ids: copy one from Projects.`);
}
function render() {
  tellWrongAddress();
  if (!PAGES.includes(view.page) && !projectOf(view.page)) view.page = "home";
  if (location.pathname !== shownPath) { shownPath = location.pathname; resetFolds(); }
  const page = [view.page, view.reelId, view.ws].join(" ");
  if (page !== shownPage) { shownPage = page; PAGE_LEFT.forEach((f) => f()); }
  topBack();
  if (typeof XF === "object") XF.round++;   // (2026-12-21) a new drawing of the page: the lists it puts in pages are noted again (ui/menu-options.js)
  if (tipFor && !tipFor.isConnected) hideTip();
  renderPage();
  foldCards();
  lazyMedia();
  keepOpen();
  subTabs();
  libButtons($("#main"));
  AFTER_RENDER.forEach((f) => f());
}
// (2026-12-08) things outside the page that show what it shows (a scene's template pop-up hosting its BG and pictures)
const AFTER_RENDER = new Set();
// Sub-tabs (2026-11-29): the sections of a video's tabs (Setup, Branding, Components, Publish) and of a project's tabs
// (Default settings…) show as a row of small tabs, like a scene's BG tab (Picture, Video): one section at a time,
// the one you picked kept per tab (SUBTAB). The section stays a <details> underneath (open = shown), so what reacts to
// opening one (Crop & watermark draws the crop box) still works.
const SUBTAB = {};
function subTabs() {
  const groups = [...$$("#main .re-vbody > .re-sec"), ...$$("#main .pj-pane")];
  groups.forEach((g) => {
    const secs = [...g.querySelectorAll(":scope > details.pd-sec[id]")];
    if (secs.length < 2 || g.querySelector(":scope > .sub-tabs")) return;
    const key = g.classList.contains("pj-pane") ? "pj:" + g.dataset.pj : "re:" + RE.btab;
    let on = secs.some((d) => d.id === SUBTAB[key]) ? SUBTAB[key] : (secs.find((d) => d.open) || secs[0]).id;
    const label = (d) => { const sm = d.querySelector(":scope > summary").cloneNode(true); sm.querySelectorAll(".ep-hint, .help-i, .help").forEach((x) => x.remove()); return sm.textContent.replace(/\s+/g, " ").trim(); };
    const hint = (d) => d.querySelector(":scope > summary .ep-hint")?.textContent.trim() || "";
    const nav = document.createElement("div");
    nav.className = "sub-tabs"; nav.setAttribute("role", "tablist");
    nav.innerHTML = secs.map((d) => `<button type="button" role="tab" class="tog small sub-tab" data-sub="${esc(d.id)}" aria-pressed="${d.id === on}" aria-selected="${d.id === on}" ${hint(d) ? `data-tip="${esc(hint(d))}"` : ""}>${esc(label(d))}</button>`).join("");
    g.classList.add("subtabbed");
    secs[0].before(nav);
    const apply = () => secs.forEach((d) => {
      const sel = d.id === on;
      d.hidden = !sel;
      if (sel !== d.open) d.open = sel;
    });
    apply();
    nav.addEventListener("click", (e) => {
      const b = e.target.closest("[data-sub]");
      if (!b || b.dataset.sub === on) return;
      on = SUBTAB[key] = b.dataset.sub;
      $$("[data-sub]", nav).forEach((x) => { x.setAttribute("aria-pressed", String(x === b)); x.setAttribute("aria-selected", String(x === b)); });
      apply();
    });
  });
}

// Previews (video frames) and pictures load only once they're near the screen.
const mediaWatch = "IntersectionObserver" in window ? new IntersectionObserver((seen) => seen.forEach((e) => {
  if (!e.isIntersecting) return;
  const el = e.target;
  mediaWatch.unobserve(el);
  if (el.tagName === "VIDEO") el.preload = "metadata";
  el.src = el.dataset.src;
  el.removeAttribute("data-src");
}), { rootMargin: "300px" }) : null;
function lazyMedia() {
  $$("#main [data-src]").forEach((el) => mediaWatch ? mediaWatch.observe(el) : (el.src = el.dataset.src));
}
function renderPage() {
  if (!PAGES.includes(view.page) && !projectOf(view.page)) view.page = "home";
  renderSidebar();
  if (view.page === "help") return renderDocs("human");
  if (view.page === "help-agents") return renderDocs("agents");
  if (view.page === "help-instagram") {   // the guide is the Instagram add-on's
    if (platformPage("instagram")) return renderDocs("instagram");
    docsShown = "";
    return noPublishPage(guideTabs("instagram"), "instagram");
  }
  if (view.page === "help-ideas") return renderDocs("ideas");
  if (view.page === "help-inbox") return renderDocs("inbox");
  if (view.page === "help-templates") return renderDocs("templates");
  if (view.page === "help-drawing-desk") return renderDocs("drawing");
  if (view.page === "help-local") return renderDocs("local");
  if (view.page === "help-catalog") return renderDocs("catalog");
  if (view.page === "help-clipping") return renderDocs("clipping");
  docsShown = "";
  if (view.page === "home") return renderHome();
  if (view.page === "workshop") return renderWorkshopPage();   // (2026-12-25) every tool as a card
  if (view.page === "projects") return renderProjectsPage();
  if (view.page === "dashboards") return renderDashboardsPage();
  if (view.page === "all") { const r = renderAll(); videosTabs(); return r; }
  if (view.page === "compiling") { const r = renderCompiling(); videosTabs(); return r; }
  if (ADDON_PAGES[view.page]) return ADDON_PAGES[view.page].render();   // a page an add-on added (addOnPage)
  if (view.page === "addon") return renderAddOnPage(view.reelId);   // (2026-12-03) an add-on's own page: /addon/<id>
  if (view.page === "ideas") return renderIdeas();
  if (view.page === "instructions") return renderInstructions();
  if (view.page === "library" || view.page === "hashtags") return renderLibrary("hashtags");
  if (view.page === "captions") return renderLibrary("caption");
  if (view.page === "inbox") return renderInbox();
  if (view.page === "watermarks") return renderWatermarks();
  if (view.page === "thumbnails") return renderThumbnails();
  if (view.page === "templates") return renderTemplates();
  if (view.page === "template") return renderTemplatePage(view.reelId || "new");
  if (view.page === "template-editor") return renderTemplateEditorHome();   // (2026-12-21) Workshop → Template editor's Overview
  if (CONN_PAGE[view.page]?.render) return CONN_PAGE[view.page].render();   // a Connections section an add-on added (addOnConnGroup)
  if (CONN_PAGE[view.page]) return renderSites(CONN_PAGE[view.page].kind, CONN_PAGE[view.page].medium);   // Connections
  if (view.page === "dash-instagram") return renderDashPage("instagram");
  if (view.page === "dash-youtube") return renderDashPage("youtube");
  const reel = reelOf(view.reelId);
  if (reel) renderReel(reel);
  else if (projectOf(view.page)) renderProject(projectOf(view.page));
  else $("#main").innerHTML = `<div class="empty">Create a project to start: pick a site from <a href="/sites">the catalog</a>.</div>`;
}

