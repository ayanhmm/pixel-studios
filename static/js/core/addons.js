// ---- Add-ons (2026-12-03, owner): bigger tools in Pixel Studios/user-additional-features/<folder>, used when their
// folder is there (the studio reads them at start). Each one's page part registers what it offers in ADDONS; a button
// for one that isn't installed says to contact the app administrator (2026-12-03, owner).
const ADDONS = {};   // id → what its page part offers, once its scripts have loaded
const ADDON_INFO = {
  "voice-studio": { name: "Voice studio", folder: "voice studio", what: "record and edit voiceovers (takes, cleaning, voice changes, autotune, sound effects), make music beds and sound effects from recipes, edit any voice, and put a voice card's effects on the voices it makes" },
  "drawing-desk": { name: "Drawing desk", folder: "drawing desk", what: "draw and change SVG pictures layer by layer (characters with moving parts, objects, scenes), build characters from skeletons, add expressions, draw variants" },
  "3d-player": { name: "3D player", folder: "3d player", what: "play 3D characters (.glb files) in scenes: add a model as a picture, place and time it, move it with the studio's movements, make it talk and blink" },
  "movement-maker": { name: "Pixel Studios 3D movements maker", folder: "3d player/user-accessible-features/movement maker", what: "make 3D movements from sliders (wave, sit, walk, pose it yourself…), or fit a clip file onto a 3D character" },
  "prop-maker": { name: "Pixel Studios 3D props maker", folder: "3d player/user-accessible-features/prop maker", what: "make 3D props from sliders or from basic shapes" },
  "sculta-prop-maker": { name: "Sculta prop maker", folder: "3d player/user-accessible-features/sculta prop maker", what: "make 3D props with Sculta, with real hollows and cut-outs" },
  "3d-characters": { name: "Pixel Studios 3D character maker", folder: "3d player/user-accessible-features/3d characters", what: "build 3D characters (body, face, outfit) from sliders, and keep each as a model the 3D player plays" },
  "blocky-characters": { name: "Blocky character maker", folder: "3d player/user-accessible-features/blocky characters", what: "build blocky-world style characters of our own design (a person, a four-legged animal, a stalker) from colours or a skin of your own, and smooth toy-style people with drawn faces, 3D hair, hats and clothes, put your own pictures on their clothes and body (custom characters), and keep each as a model the 3D player plays" },
  "basic-world": { name: "World maker", folder: "3d player/user-accessible-features/basic world", what: "build smooth 3D lands of our own design (a meadow, a forest, a beach, mountains, with a house, a village, a castle or a city) as pictures to use behind a scene, walk around them in 3D, stand your characters in them and record a camera flight as a background video" },
  "blocky-world": { name: "Blocky world maker", folder: "3d player/user-accessible-features/blocky world", what: "build blocky-world style lands of our own design (meadow, forest, desert, snow; day or night; four camera angles) as pictures to use behind a scene (and walk around them in 3D, stand characters in them and record a camera flight as a background video), and blocky props (trees, a house, a chest, a campfire…) as 3D things" },
  "3d-words": { name: "3D words", folder: "3d player/user-accessible-features/3d words", what: "write words in five 3D fonts (blocks, bubble, carved, neon, movie title), in any language, and keep them as 3D things for your scenes and lands" },
  "3d-scenes": { name: "3D scene maker", folder: "3d player/user-accessible-features/3d scenes", what: "stand your 3D characters in a town, give them steps (walk, talk, wave), set the camera's shots and cuts, and use it all as a scene's background" },
  "cover-maker": { name: "Cover maker", folder: "cover maker", what: "make a video's thumbnail from its own frames, characters and title, laid out by cover templates (built in or your own), and save it as the video's thumbnail (undo brings the old one back)" },
  "explainer-blocks": { name: "Smart overlays", folder: "explainer blocks", what: "quizzes, timelines, charts, comic panels, maps and Manim maths clips drawn into a scene and timed to its moments (its words, its start), set per scene in its template editor → Blocks → 📊 Smart overlays, and listed in Catalog → Templates → Smart overlays" },
  "locally-hosted-models": { name: "Locally hosted models", folder: "locally hosted models", what: "add tools and models that run on this Mac (voices, word timing, a scene renderer, picture makers, scorers, background removers) to Connections, start, stop and test them, and use the hosts that come with the app" },
  "online-models": { name: "Online models", folder: "online models", what: "connect models that run at a company's own computers with your key (Google Gemini voices), try them, and pick them on a voice card" },
  "motion-effects": { name: "Motion effects", folder: "motion effects", what: "letters that come in one by one, lines drawn on like a pen, shapes that melt into other shapes, and curves that text and cast members travel along, picked in a block's Settings tab" },
  "video-styles": { name: "Video styles", folder: "video styles", what: "whole looks for scenes, like Silent Film, Pixel Art or Whiteboard Explainer, picked in the template editor under Camera → Video style, for a template or one scene" },
  "film-editor": { name: "Film editor", folder: "film editor", what: "edit a finished video on a timeline (post production): trim, split, move, fade and speed up its scenes, voices, sound effects and music, then export it as the Final video" },
  "watermarks": { name: "Watermarks", folder: "watermarks", what: "make watermarks (a picture or a line of text, in your font and colour) and put them on videos, with the crop box (the watermark maker; 2026-12-19: also a tab of the film editor)" },
  "studio-packs": { name: "Studio packs", folder: "studio packs", what: "packs of guides, creation styles and agent instructions made by the studio's authors, imported into your own cards with one click (Workshop → Studio packs), and a Create pack tool to turn your own cards into a pack" },
  "dev-test-studio": { name: "Dev test studio", folder: "dev test studio", what: "keep test cases for the studio itself (short steps an AI agent, or you, can follow to check that a part still works), in folders, with the results of every run; opened from Site Settings → Developer tools" },
  "audio-bridge": { name: "Audio bridge", folder: "audio bridge", what: "find a song's beats, check and change them by ear (Library → Audio → Edit → Beats), and cut a video's scenes to them (2026-12-30)", timeline: { title: "Change scenes on the beat", hint: "Audio bridge" } },
  "semantic-search": { name: "Semantic search", folder: "semantic search", what: "search the Catalog by what things mean, not only by the words in their names (“rain on a roof” finds a sound named “storm patter”), through an embedder chosen in Connections → AI agents → Semantic index; Auto-pilot's Catalog search uses it too" },
};
const addOn = (id) => ADDONS[id] || null;
// (2026-12-09, owner: an add-on's screens and connections live in the add-on) what an add-on's page part adds to the
// studio's menus itself, so nothing of it is in this file: a page with a left-menu entry after Compiling, and a group of
// sections in Connections. Called when its script loads; the page on screen is looked up again (its address may be one
// of them). Without the add-on they simply aren't there.
const ADDON_PAGES = {};   // page id → {label, icon (an /addons/… address or a built-in icon's name), render()}
function addOnPage(id, { label, icon, render }) {
  ADDON_PAGES[id] = { label, icon, render };
  if (!PAGES.includes(id)) PAGES.push(id);
  addOnReparse();
}
// [group, label, icon, [[page, address, label, kind, medium, icon, {render(), list()}]]]: list() gives the cards counted on its tabs
// A group the studio already has (2026-12-13: AI agents, which the studio lists itself for its Semantic index tab) gets
// the add-on's sections in front of its own.
function addOnConnGroup([g, gl, gic, subs]) {
  const had = CONN_GROUPS.find(([x]) => x === g);
  if (had) { if (subs.some(([pg]) => CONN_PAGE[pg])) return; had[3].unshift(...subs); } else CONN_GROUPS.push([g, gl, gic, subs]);
  for (const [pg, sub, l, kind, medium, ic, fns = {}] of subs) {
    CONN_PAGE[pg] = { group: g, groupLabel: gl, groupIcon: gic, sub, label: l, kind, medium, icon: ic, render: fns.render, list: fns.list };
    CONN_ADDR[pg] = `${g}/${sub}`; ADDR_CONN[`${g}/${sub}`] = pg;
    if (!PAGES.includes(pg)) PAGES.push(pg);
    CATALOG_TABS.push([pg, `${gl}: ${l}`, ic, () => connSites(pg).length]);
  }
  addOnReparse();
}
// (2026-12-12) a tab an add-on adds to Catalog → Templates, after Template blocks (the motion effects'):
// key (its address: /catalog/<key>) → {icon, label, count(), render(), line (its line icon in the rail, else "effects")}
const TPL_ADDON_TABS = {};
function addOnTplTab(key, tab) { TPL_ADDON_TABS[key] = tab; addOnReparse(); }
function addOnReparse() { const v = parseHash(); if (v.page !== view.page || v.reelId !== view.reelId) view = v; }
// (2026-12-13, the owner: smart overlays) what add-ons add to a scene, asked of every add-on in ADDONS: sceneSettings(r, c)
// → settings added to the scene's (its own data, pictures as addresses); sceneReady(parts) → awaited before a scene is
// made (files it needs, loaded once); and sceneLayer(ctx), drawn with the scene (scene-render/context.js). An add-on that
// goes wrong leaves the scene as it was.
const addOnsEach = (fn) => Object.entries(ADDONS).map(([id, a]) => { try { return fn(a); } catch (e) { console.warn(`Add-on ${id}:`, e); return null; } });
const sceneAddOnSettings = (r, c) => Object.assign({}, ...addOnsEach((a) => a.sceneSettings?.(r, c)).filter(Boolean));
const sceneAddOnsReady = (parts) => Promise.all(addOnsEach((a) => a.sceneReady?.(parts)).map((p) => Promise.resolve(p).catch(() => null)));
// (2026-12-30) a short note an add-on puts on a Library card, asked of every add-on: cardNote(kind, item) → words or "".
const addOnCardNotes = (kind, x) => addOnsEach((a) => a.cardNote?.(kind, x)).filter(Boolean).map((t) => `<span class="addon-note"> · ${esc(t)}</span>`).join("");
const installed = (id) => (S.addons || []).some((a) => a.id === id && !a.problem);
const ADDON_ASK = "Contact the app administrator to get it.";   // (2026-12-03, owner) what a missing add-on says: no folders or commands
function needAddOn(id) {   // what it offers, or null after a pop-up saying who to ask for it
  if (ADDONS[id]) return ADDONS[id];
  const i = ADDON_INFO[id] || { name: id, folder: id, what: "" }, there = (S.addons || []).find((x) => x.id === id);
  const byYou = !there && (S.addons_off_by_you || []).includes(id);
  modal(`<h2>${esc(i.name)} isn't ${there ? "ready" : "installed"}</h2>
    <div class="muted" style="font-size:var(--size-note);margin:8px 0">${esc(i.name)} is an add-on: ${esc(i.what)}.</div>
    <div style="font-size:var(--size-note)">${there ? "It's there but can't start yet. " : ""}${ADDON_ASK}</div>
    ${byYou ? `<div class="ff-byyou" style="font-size:var(--size-note);margin-top:6px">You turned it off in Site Settings → Developer tools → Feature flags.</div>` : ""}
    <div class="row window-buttons">${byYou ? `<button type="button" class="ghost" data-open-flags>🚩 Feature flags…</button>` : ""}<button value="cancel" formnovalidate>OK</button></div>`, () => {}, { nodirty: true, popup: true });
  // (2026-12-21, owner) an add-on the person switched off still opens this box (no disappearing features), saying it was them
  const b = byYou && $("[data-open-flags]"); if (b) b.onclick = () => { $("#modal").close(); siteSettings({ group: "flags" }); };
  return null;
}
// An add-on's own page (/addon/<id>; ?alone=1 shows it without the studio's menus: how an add-on opens on its own)
// (2026-12-19, owner) an add-on whose page lives elsewhere, shown at /addon/<id> too (the watermark maker: a tab of the film editor,
// the same page as Branding → Watermarks). Answers the function that draws it, or null without the add-on.
const ADDON_PAGE_ALIAS = { watermarks: () => (addOn("watermarks")?.list ? () => { const was = view.reelId; view.reelId = ""; try { renderWatermarks(); } finally { view.reelId = was; } } : null) };
const ADDON_DRAW = { id: "" };
// true when the page `id` was left (or another drawn) while it waited: it must not write into the page that is there now
const addOnDrawStale = (id) => !(view.page === "addon" && view.reelId === id && ADDON_DRAW.id === id);
function renderAddOnPage(id) {
  const a = addOn(id), i = ADDON_INFO[id] || { name: id, folder: id, what: "" };
  if (a?.page) {   // (2026-12-20) a page drawn after a wait (the cover maker loads its templates first) gets its section tabs then
    ADDON_DRAW.id = id;   // (2026-12-25) the page being drawn; a page that waits before it draws asks addOnDrawStale(id) after the wait
    const got = a.page($("#main"));
    if (got?.then) got.then(() => { if (view.page === "addon" && view.reelId === id) workshopSections(); }).catch(() => {});
    return got;
  }
  const alias = ADDON_PAGE_ALIAS[id]?.();
  if (alias) return alias();
  // (review 2026-12-23) three different things, not two: not installed; still loading; or installed and used from
  // inside another page (the 3D player's movements and props makers), which said "It's loading…" for ever.
  const here = (S.addons || []).some((x) => x.id === id);
  const say = !here ? `${esc(i.name)} (an add-on) isn't installed. ${ADDON_ASK}${(S.addons_off_by_you || []).includes(id) ? " You turned it off in Site Settings → Developer tools → Feature flags." : ""}`
    : !ADDON_LOAD.ready ? "It's loading…"
    : `${esc(i.name)} doesn't have a page of its own: it's used from inside the page it belongs to, which you open from the Workshop.`;
  $("#main").innerHTML = `<div class="card"><h2>${esc(i.name)}</h2><div class="muted">${say}</div></div>`;
}
if (new URLSearchParams(location.search).get("alone")) document.documentElement.classList.add("alone");   // (an add-on on its own)
const ADDON_LOAD = { done: false };
function loadAddOns() {   // once: each installed add-on's styles and scripts (after the studio's own)
  if (ADDON_LOAD.done || !S.addons) return;
  ADDON_LOAD.done = true;
  // scripts run in this order (a folder's own before the add-ons inside it); the page is drawn again once, when the
  // last one has loaded (or failed), not after each (code review 2026-12-15 #15)
  const ons = S.addons.filter((a) => !a.problem);
  let left = ons.reduce((n, a) => n + (a.scripts || []).length, 0);
  // (review 2026-12-23) ready = every add-on script has loaded (or failed). done only says loading began, so a page
  // that found no add-on to draw could not tell "not here yet" from "this one has no page of its own".
  if (!left) ADDON_LOAD.ready = true;
  const one = () => { if (--left === 0) { ADDON_LOAD.ready = true; render(); } };
  for (const a of ons) {
    (a.styles || []).forEach((href) => document.head.append(Object.assign(document.createElement("link"), { rel: "stylesheet", href })));
    (a.scripts || []).forEach((src) => document.body.append(Object.assign(document.createElement("script"), { src, async: false, onload: one, onerror: one })));
  }
}
// (review 2026-12-23) One at a time: refresh had no record of a call already running, so the 2 s poll (state/undo.js)
// and the refresh after each call() both fetched the outline at once — on the first load, twice in full. A caller that
// asks while one is running waits for it, except force, which must see its own change and so starts a fresh one after.
function refresh(force = false) {
  if (!refresh.running) {
    refresh.running = doRefresh(force).finally(() => { refresh.running = null; });
    return refresh.running;
  }
  if (!force) return refresh.running;   // the poll is happy with the answer already on its way
  // forced: the caller has just changed something and must see it, so one more pass once this one is done (only ever one waiting)
  refresh.queued ||= refresh.running.then(() => { refresh.queued = null; return refresh(true); },
    () => { refresh.queued = null; return refresh(true); });
  return refresh.queued;
}
async function doRefresh(force = false) {
  if (!refresh.measuring) { refresh.measuring = true; setTimeout(() => measureLibrary(), 6000); }   // pictures not measured (or cropped) yet, in the background
  let d;
  try {
    const r = await fetch("/api/outline?since=" + REV);   // force = redraw even while typing (after your own action)
    if (!r.ok) throw new Error("outline " + r.status);
    d = await r.json();
  } catch (e) {
    // (review 2026-12-23) Only the fetch counts as "the studio isn't answering". This used to wrap the drawing below
    // too, so any error in a page or an add-on told the owner the studio had stopped and to start it again, which never
    // helped: the studio was running all along.
    if (!S.offline) { S.offline = true; renderAlerts(); }
    return;
  }
  try {
    if (S.offline) { S.offline = false; renderAlerts(); }
    if (d.same) { if (force) render(); return; }
    REV = d.rev;
    const byId = new Map(d.full ? [] : S.reels.map((x) => [x.id, x]));
    for (const x of d.reels) {
      byId.set(x.id, x);
      if (REELS_FULL.has(x.id)) staleReel(x.id);   // it changed: its full copy is out of date
    }
    if (d.full) for (const id of [...REELS_FULL.keys()]) staleReel(id);
    const { reels, reel_ids, rev, full, ...rest } = d;
    // (review 2026-12-23) full says the studio sent the base again; without it only the live parts came (the sites with
    // how much of each is used, and the config block), so the rest of what the page holds is kept as it is.
    const { site_used, ...keep } = rest;
    S = { ...(full ? {} : S), ...keep, reels: reel_ids.map((id) => byId.get(id)).filter(Boolean) };
    // how much of each site is used is counted per request, so it comes on its own and goes onto the sites we hold
    if (site_used) S.sites = (S.sites || []).map((x) => (x.id in site_used ? { ...x, used: site_used[x.id] } : x));
    loadAddOns();
    for (const id of [...IDEAS_FULL.keys()]) {   // an idea that changed or went away drops its full copy
      const i = S.ideas.find((x) => x.id === id);
      if (!i || i.updated !== IDEAS_FULL.get(id).updated) IDEAS_FULL.delete(id);
    }
    ideaHits = null;
    liveSitePop();
    renderAlerts();
    renderSaveState();
    if (typeof devToolsApply === "function") devToolsApply();   // (2026-12-24) Developer tools follow the flag the studio sent (dev/dev-tools.js)
    if (!typing() || force) render(); else refresh.pending = true;   // don't wipe what the user is typing
  } catch (e) {   // a fault in the page or an add-on: say so plainly instead of blaming the studio
    console.error("Pixel Studios: drawing the page failed", e);
    showError("Something in the page went wrong, so it may not be up to date. Reload the page (⌘R); if it keeps happening, say what you were doing.",
      { method: "render", path: location.pathname, status: "page error", answer: String(e && e.stack || e) });
  }
}

