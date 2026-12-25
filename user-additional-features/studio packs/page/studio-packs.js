// Studio packs (2026-12-24, owner): the Studio packs page (Workshop menu): packs of things made by the studio's authors, imported
// into your own cards with one click (Showcase), and a Create pack tab that turns your own cards into a pack. What a pack can hold
// and how each kind is exported and imported is in pack-kinds.js. Importing calls the studio's own routes (the same as pressing
// Create), so names and limits are checked in one place, then tags the card so its source says "studio pack".
// Names start with rm. Its server part is /api/studio-packs (server/web/StudioPacksRoutes.java).
(() => {
  const RM = { kopen: {}, audio: null, tab: "browse", packs: null, problems: [], open: "", pack: null, pick: new Set(), err: "",
    mk: { mine: false, pick: new Set(), name: "", about: "", by: "", tags: "", open: {}, busy: false } };
  const rmApi = (method, path, body) => spkApi(method, "studio-packs/" + path, body);
  const countsText = (p) => SPK_ORDER.map((k) => [SPK_KINDS[k].label, (p.items || []).filter((i) => i.kind === k).length]).filter((x) => x[1]).map(([l, n]) => `${n} ${l.toLowerCase()}`).join(" · ") || "empty";
  // how much of a pack you already have: none | some | all (by title, as each card is matched)
  const rmState = (p) => { const n = (p.items || []).length, h = (p.items || []).filter((i) => spkHave(i.kind, i.title)).length; return !n || !h ? "none" : h === n ? "all" : "some"; };
  const STATE = { none: "Not imported", some: "Partly imported", all: "Imported" };
  const rmTabs = () => tabBar([["browse", "Showcase"], ["make", "Create pack"]], RM.tab, { attr: "rmtab", cls: "sub-nav ws-tabs rm-tabs", label: "Studio packs sections" });
  const tagLine = (xs) => (xs || []).map((t) => `<span class="badge">${esc(t)}</span>`).join(" ");
  const parseTags = (txt) => [...new Set(String(txt).split(",").map((t) => t.trim().toLowerCase()).filter(Boolean))].slice(0, 12);

  // (2026-12-24, owner) each part has its own address: /addon/studio-packs (Showcase), /addon/studio-packs/create (Create pack),
  // /addon/studio-packs/<pack id> (one pack). The page is drawn from the address, so Back and a pasted link work.
  const rmSub = () => decodeURIComponent(location.pathname.split("/")[3] || "");
  function rmGo(sub, replace = false) {
    const to = "/addon/studio-packs" + (sub ? "/" + encodeURIComponent(sub) : "");
    if (location.pathname !== to) history[replace ? "replaceState" : "pushState"](null, "", to);
    window.scrollTo(0, 0); rmPage();
  }
  function rmPage() {
    if (RM.audio && rmSub() !== RM.open) { RM.audio.pause(); RM.audio = null; }   // a sound stops when the page goes elsewhere
    const sub = rmSub();
    RM.tab = sub === "create" ? "make" : "browse";
    if (RM.tab === "make") { RM.open = ""; return rmMakeDraw(); }
    if (sub) {
      if (RM.open !== sub) {
        RM.open = sub; RM.pack = null; RM.pick = new Set(); rmOpenDraw();
        rmApi("GET", "packs/" + encodeURIComponent(sub)).then((p) => { if (RM.open === sub) { RM.pack = p; rmOpenDraw(); } },
          (e) => { toast(e.message); RM.open = ""; rmGo("", true); });
        return;
      }
      return rmOpenDraw();
    }
    RM.open = "";
    rmBrowseDraw();
    // asked again each time the page is drawn (a pack may have been added by hand); drawn again only when it changed
    rmApi("GET", "packs").then((d) => { const was = JSON.stringify([RM.packs, RM.problems]); RM.packs = d.packs; RM.problems = d.problems || []; RM.err = ""; return was !== JSON.stringify([RM.packs, RM.problems]); },
      (e) => { RM.err = e.message; if (!RM.packs) RM.packs = []; return true; }).then((changed) => { if (changed && !RM.open && RM.tab === "browse") rmBrowseDraw(); });
  }
  // Auto-pilot's workflows aren't in the page's state: asked for when the page is opened, and drawn again when they changed
  const rmWorkflows = () => spkWfLoad().then((changed) => { if (changed && location.pathname.startsWith("/addon/studio-packs")) RM.tab === "make" ? $("#rm-name") && rmMakeKeep() : RM.open ? RM.pack && rmOpenDraw() : RM.packs && rmBrowseDraw(); });
  const rmMakeKeep = () => { rmKeep(); rmMakeDraw(); };
  const rmWireTabs = () => $$("[data-rmtab]").forEach((b) => b.onclick = () => rmGo(b.dataset.rmtab === "make" ? "create" : ""));

  // Filters: "Theme: History" (every pack under it) and "History › Mughal India" (one sub-theme)
  const rmThemeFilters = () => { const f = {}, tops = new Set(), subs = new Set();
    for (const p of RM.packs || []) { if (!p.theme) continue; tops.add(p.theme.split(" › ")[0]); subs.add(p.theme); }
    for (const t of [...tops].sort()) f["th:" + t] = ["Theme: " + t, (p) => (p.theme || "").split(" › ")[0] === t];
    for (const t of [...subs].sort()) if (t.includes(" › ")) f["th:" + t] = ["    " + t, (p) => p.theme === t];
    return f; };

  // ---------------------------------------------------------------- showcase
  function rmBrowseDraw() {
    // (2026-12-24, owner) laid out like the other Workshop pages: search, Filters (how much you have), Sort, Contents, and a Create button
    const mk = (p) => `<div class="tp-card rm-pack" data-rm-open="${esc(p.id)}" tabindex="0" role="button" aria-label="Open the pack ${esc(p.name)}">
      <div class="tp-card-body"><div class="row between" style="gap:6px;align-items:flex-start"><b class="tp-name grow">${esc(p.name)}</b><span class="badge ${rmState(p) === "all" ? "ready" : ""}" data-ct="status">${STATE[rmState(p)]}</span></div>
        ${p.theme ? `<div class="muted" style="font-size:12px" data-ct="theme">🗂 ${esc(p.theme)}</div>` : ""}
        <div class="muted tp-note" data-ct="desc">${esc(p.description || "")}</div>
        <div class="muted rm-counts" data-ct="counts">${esc(countsText(p))}</div>
        ${(p.tags || []).length ? `<div class="ct-wrap" data-ct="tags">${tagLine(p.tags)}</div>` : ""}
        <div class="rm-lic muted" data-ct="licence" data-tip="${esc(p.licence || "")}">${esc(short(p.licence || "", 70))}${p.by ? ` · by ${esc(p.by)}` : ""}</div>
        ${typeof ctWhen === "function" ? ctWhen({ created: p.made }) : ""}</div></div>`;
    // (2026-12-24, owner) packs go by theme: kept in theme order, and the Filters menu has each theme (all its packs) and each sub-theme
    RM.packs = (RM.packs || []).slice().sort((a, b) => (a.theme || "~").localeCompare(b.theme || "~") || a.name.localeCompare(b.name));
    const list = workshopCards("studio-packs", RM.packs || [], { card: mk,
      fields: [["status", "Imported or not"], ["theme", "Theme"], ["desc", "Description"], ["counts", "What is in it"], ["tags", "Tags"], ["licence", "Licence and maker"]],
      filters: { all: ["All", () => true], ...rmThemeFilters(), none: ["Not imported", (p) => rmState(p) === "none"], some: ["Partly imported", (p) => rmState(p) === "some"], all2: ["Imported", (p) => rmState(p) === "all"] },
      textOf: (p) => [p.name, p.theme, p.description, p.by, ...(p.tags || []), ...SPK_ORDER.map((k) => (p.items || []).some((i) => i.kind === k) ? SPK_KINDS[k].label : "")].filter(Boolean).join(" "),
      empty: "No packs here yet: ＋ Create pack.", placeholder: "Search packs, tags, kinds…" });
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold rm-home"><div class="row between"><h2 style="margin:0">📦 Studio packs</h2>
        <button type="button" id="rm-create" data-tip="Make a pack from your own cards">＋ Create pack</button></div>
      <div class="muted" style="font-size:12px;margin:4px 0 8px">Pictures (with their accuracy scores), movements, templates, drawing-desk shapes, sounds, captions, guides, creation styles, agent instructions and Auto-pilot workflows made by the studio's authors, ready to use. Open a pack, tick what you want and import it: each one becomes your own card, tagged “studio pack”, to change or delete as you like. Nothing is overwritten, and what you already have is marked.</div>
      ${RM.err ? `<div class="err">${esc(RM.err)}</div>` : ""}
      ${RM.packs ? list.html : `<div class="muted">Loading…</div>`}
      ${(RM.problems || []).map((t) => `<div class="muted" style="font-size:12px">${esc(t)}</div>`).join("")}</div>`;
    rmWireTabs();
    if (RM.packs) list.wire(rmBrowseDraw);
    $("#rm-create").onclick = () => rmGo("create");
    const home = $(".rm-home");
    const open = (el) => { const id = el?.dataset.rmOpen; if (id) rmGo(id); };
    home.addEventListener("click", (e) => { if (!e.target.closest("button, a, input, select, details")) open(e.target.closest("[data-rm-open]")); });
    home.addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target.matches?.("[data-rm-open]")) { e.preventDefault(); open(e.target); } });
  }
  function rmOpenDraw() {
    const p = RM.pack;
    if (!p) { $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><div class="muted">Loading…</div></div>`; rmWireTabs(); return; }
    const items = p.items || [], canTake = (it) => !spkHave(it.kind, it.title) && !SPK_KINDS[it.kind]?.blocked?.(), fresh = items.map((it, i) => [it, i]).filter(([it]) => canTake(it));
    // (2026-12-24, owner) each kind is a drop-down, and each item a card that shows what it is (no eye to press): pictures and shapes drawn,
    // sounds with a play button, text cards with their first lines
    const clip = (x, n) => { x = String(x || "").replace(/\s+/g, " ").trim(); return x.length > n ? x.slice(0, n) + "…" : x; };
    const shown = (it) => { const d = it.data || {};
      if (it.kind === "images") return `<div class="rm-pv">${spkSvgImg(d.svg, 110)}</div>`;
      if (it.kind === "shapes") return `<div class="rm-pv">${((d.categories || [])[0]?.shapes || []).slice(0, 4).map((x) => spkSvgImg(x.svg, 52)).join("")}</div>`;
      if (it.kind === "sounds") return `<div class="rm-pv"><button type="button" class="ghost small" data-rm-play="${items.indexOf(it)}" aria-label="Play ${esc(it.title)}">▶ Play</button></div>`;
      if (it.kind === "movements") return `<div class="rm-text">${esc(clip(d.description, 140) || `${(d.steps || []).length} steps`)}<div class="muted">${(d.steps || []).length} step${(d.steps || []).length === 1 ? "" : "s"}${d.once ? " · plays once" : ""}</div></div>`;
      if (SPK_KINDS[it.kind]?.shown) return `<div class="rm-text">${SPK_KINDS[it.kind].shown(d)}</div>`;
      if (it.kind === "templates") return `<div class="rm-text">${esc(clip(d.note, 160) || "A scene template")}</div>`;
      return `<div class="rm-text">${esc(clip(d.text, 170))}</div>`; };
    const row = ([it, i]) => { const have = spkHave(it.kind, it.title), off = SPK_KINDS[it.kind]?.blocked?.();
      return `<label class="rm-card ${have ? "have" : ""}"><input type="checkbox" data-rm-i="${i}" ${RM.pick.has(i) ? "checked" : ""} ${have || off ? "disabled" : ""} aria-label="Import ${esc(it.title)}">
        ${shown(it)}<b>${esc(it.title)}</b>${it.group ? `<span class="muted" style="font-size:12px">${esc(it.group)}</span>` : ""}${(it.tags || []).length ? `<span>${tagLine((it.tags || []).slice(0, 3))}</span>` : ""}${have ? `<span class="badge">you have it</span>` : ""}</label>`; };
    const kindBox = (k) => { const xs = items.map((it, i) => [it, i]).filter(([it]) => it.kind === k); if (!xs.length) return "";
      const K = SPK_KINDS[k], newN = xs.filter(([it]) => !spkHave(k, it.title)).length, ticked = xs.filter(([, i]) => RM.pick.has(i)).length;
      return `<details class="rm-kind" data-k="${k}" ${RM.kopen[k] ? "open" : ""}><summary>${K.icon} ${esc(K.label)} <span class="muted">${xs.length} · ${newN} new${ticked ? ` · ${ticked} ticked` : ""}</span></summary>
        ${K.blocked?.() ? `<div class="muted" style="font-size:12px;margin:6px 0">${esc(K.blocked())}</div>` : ""}
        <div class="row" style="gap:6px;margin:6px 0"><button type="button" class="ghost small" data-rm-kt="${k}" ${newN && !K.blocked?.() ? "" : "disabled"}>Tick all new</button><button type="button" class="ghost small" data-rm-kc="${k}" ${ticked ? "" : "disabled"}>Clear</button></div>
        <div class="rm-grid">${xs.map(row).join("")}</div></details>`; };
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><div class="row between"><div class="row" style="gap:8px;align-items:center"><button type="button" class="ghost small icon-only" id="rm-back" data-tip="Back to the showcase" aria-label="Back to the showcase">←</button><h2 style="margin:0" data-own-title>${esc(p.name)}</h2><span class="badge ${rmState(p) === "all" ? "ready" : ""}">${STATE[rmState(p)]}</span></div>
        <span class="muted">${esc(countsText(p))}</span></div>
      ${p.description ? `<p class="muted">${esc(p.description)}</p>` : ""}
      <div class="muted" style="font-size:12px">${esc(p.licence || "")}${p.by ? ` · by ${esc(p.by)}` : ""}${p.credits ? ` · ${esc(p.credits)}` : ""}</div>
      <div class="row" style="gap:6px;align-items:center;margin-top:6px;flex-wrap:wrap"><span class="muted" style="font-size:12px">Tags:</span>${tagLine(p.tags) || `<span class="muted" style="font-size:12px">none</span>`}<button type="button" class="ghost small" id="rm-retag" data-tip="Change this pack's tags (they help you find it in the showcase)">✎ Edit tags</button></div>
      ${SPK_ORDER.map(kindBox).join("")}
      <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap"><button type="button" class="ghost" id="rm-all" ${fresh.length ? "" : "disabled"}>Tick all new</button>
        <button type="button" id="rm-go" ${RM.pick.size ? "" : "disabled"}>⤓ Import ${RM.pick.size || ""} ticked</button>
        <span class="muted" style="font-size:12px;align-self:center">${fresh.length ? `${fresh.length} of ${items.length} are new to you.` : rmState(p) === "all" ? "You have all of these already." : "Nothing here can be imported now."} Agent instructions come in switched on, as with samples.</span></div></div>`;
    rmWireTabs();
    $("#rm-back").onclick = () => rmGo("");
    $$("[data-rm-i]").forEach((c) => c.onchange = () => { c.checked ? RM.pick.add(+c.dataset.rmI) : RM.pick.delete(+c.dataset.rmI); rmOpenDraw(); });
    $$(".rm-kind").forEach((d) => d.ontoggle = () => { RM.kopen[d.dataset.k] = d.open; });
    $$("[data-rm-kt]").forEach((b) => b.onclick = () => { items.forEach((it, i) => { if (it.kind === b.dataset.rmKt && canTake(it)) RM.pick.add(i); }); rmOpenDraw(); });
    $$("[data-rm-kc]").forEach((b) => b.onclick = () => { items.forEach((it, i) => { if (it.kind === b.dataset.rmKc) RM.pick.delete(i); }); rmOpenDraw(); });
    $$("[data-rm-play]").forEach((b) => b.onclick = async (e) => { e.preventDefault(); e.stopPropagation();
      try { RM.audio?.pause(); const it = items[+b.dataset.rmPlay], f = await rmApi("GET", `packs/${encodeURIComponent(p.id)}/files/${encodeURIComponent(it.data.file)}`);
        RM.audio = new Audio("data:audio/mpeg;base64," + f.base64); RM.audio.play(); } catch (err) { toast(err.message); } });
    $("#rm-all").onclick = () => { fresh.forEach(([, i]) => RM.pick.add(i)); rmOpenDraw(); };
    $("#rm-go").onclick = () => rmImport(p);
    $("#rm-retag").onclick = async () => { const t = prompt("Tags for this pack, separated by commas (at most 12):", (p.tags || []).join(", ")); if (t === null) return;
      try { const d = await rmApi("POST", `packs/${encodeURIComponent(p.id)}/tags`, { tags: parseTags(t) }); p.tags = d.tags; RM.packs = null; rmOpenDraw(); } catch (e) { toast(e.message); } };
  }
  async function rmImport(p) {
    const go = $("#rm-go"); go.disabled = true; go.textContent = "Importing…";
    let done = 0; const failed = [], ids = {};   // ids: a movement's or guide's old id → its new one, for the templates and workflows that use it
    // a workflow brings the pack's guides its steps read, when you haven't got them
    for (const i of [...RM.pick]) if (p.items[i].kind === "workflows") for (const g of spkGd(p.items[i].data)) { const at = p.items.findIndex((x) => x.kind === "guides" && x.ref === g); if (at >= 0 && !spkHave("guides", p.items[at].title)) RM.pick.add(at); }
    for (const i of [...RM.pick].sort((a, b) => SPK_ORDER.indexOf(p.items[a].kind) - SPK_ORDER.indexOf(p.items[b].kind) || a - b)) {
      const it = p.items[i], k = SPK_KINDS[it.kind], lib = LIBS[it.kind];
      try {
        if (k.lib) {
          if (!lib) throw new Error(`this studio has no “${it.kind}” cards`);
          const made = await spkApi("POST", lib.api, { ...it.data, by: `studio pack: ${p.name}`, ...(it.kind === "instructions" ? { enabled: true } : {}) });
          if (it.kind === "guides" && it.ref && made?.id) ids[it.ref] = made.id;
        } else { const nid = await k.make(it, p, ids); if (it.kind === "movements" && it.ref) ids[it.ref] = nid; }
        done++;
      } catch (e) { failed.push(`${it.title}: ${e.message}`); }
    }
    RM.pick = new Set();
    toast(`${done} card${done === 1 ? "" : "s"} imported${failed.length ? `, ${failed.length} not` : ""}. Each is tagged “${SPK_TAG}”.`);
    if (failed.length) alert(`Not imported:\n${failed.join("\n")}`);
    await refresh(true); await spkWfLoad();
    rmOpenDraw();
  }

  // ---------------------------------------------------------------- create a pack
  const rmAll = (k) => { const K = SPK_KINDS[k]; return K.lib ? (LIBS[k]?.items() || []).filter((x) => !x.project).map((x) => ({ id: x.id, title: x.title || x.header || "(untitled)", group: x.group || x.header || "", tags: [], card: x })) : K.cards(); };
  const rmCards = (k) => rmAll(k).filter((c) => !spkWhy(k, c));   // only your own work is offered
  const rmNot = (k) => rmAll(k).length - rmCards(k).length;     // …and how many were left out for that
  const rmKeep = () => { const m = RM.mk; m.name = $("#rm-name").value; m.about = $("#rm-about").value; m.by = $("#rm-by").value; m.tags = $("#rm-tags").value; m.theme = $("#rm-theme").value; };
  function rmMakeDraw() {
    const m = RM.mk;
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><h2>Create a pack</h2>
      <p class="muted">Tick your own cards to put in a pack, in this studio's <b>studio packs</b> folder. Put in only what you made yourself: nothing taken from someone else's work, and no private details. Cards that came from a studio pack are not offered again. Templates bring the movements they use, and workflows the guides their steps read (not which models you chose).</p>
      <label>Pack name <input id="rm-name" maxlength="60" value="${esc(m.name)}" placeholder="e.g. Mythology writing guides"></label>
      <label>What is in it <textarea id="rm-about" rows="2" maxlength="400" placeholder="One or two lines: who it is for and what it helps with">${esc(m.about)}</textarea></label>
      <div class="row" style="gap:12px;flex-wrap:wrap"><label class="grow">Made by <input id="rm-by" maxlength="60" value="${esc(m.by)}" placeholder="Your name or studio"></label>
        <label class="grow">Theme (e.g. History › Mughal India) <input id="rm-theme" maxlength="82" value="${esc(m.theme || "")}" placeholder="Theme › Sub-theme"></label>
        <label class="grow">Tags, separated by commas <input id="rm-tags" maxlength="200" value="${esc(m.tags)}" placeholder="e.g. mythology, starter"></label></div>
      ${SPK_ORDER.map((k) => { const xs = rmCards(k), K = SPK_KINDS[k]; return `<details class="rm-kind" ${m.open[k] ? "open" : ""} data-k="${k}"><summary>${K.icon} ${esc(K.label)} <span class="muted">${xs.filter((x) => m.pick.has(k + ":" + x.id)).length} of ${xs.length} ticked</span></summary>
        ${rmNot(k) ? `<div class="muted" style="font-size:12px;margin:4px 0">${rmNot(k)} not listed: they are not your own work (from an online library, a sample or another pack), or they come with the studio. ${esc(SPK_RULE)}</div>` : ""}${xs.length ? `<div class="row" style="gap:6px;margin:4px 0"><button type="button" class="ghost small" data-rm-allk="${k}">Tick all</button><button type="button" class="ghost small" data-rm-nonek="${k}">Clear</button></div>${xs.map((x) => `<label class="rm-item"><input type="checkbox" data-rm-c="${k}:${esc(x.id)}" ${m.pick.has(k + ":" + x.id) ? "checked" : ""}> <span class="grow"><b>${esc(x.title)}</b> <span class="muted">${esc(x.group)}</span></span></label>`).join("")}` : `<div class="muted">You have none to share here.</div>`}</details>`; }).join("")}
      <label class="check" style="margin-top:12px"><input type="checkbox" id="rm-mine" ${m.mine ? "checked" : ""}> I made these myself, or with my own Auto-pilot or MCP tools, and I may share them.</label>
      <div class="row" style="gap:8px;margin-top:12px"><button type="button" id="rm-make" ${m.pick.size && m.name.trim() && m.mine && !m.busy ? "" : "disabled"}>📦 Create the pack (${m.pick.size} card${m.pick.size === 1 ? "" : "s"})</button></div></div>`;
    rmWireTabs();
    const keep = rmKeep;
    $("#rm-name").oninput = () => { keep(); $("#rm-make").disabled = !(m.pick.size && m.name.trim() && m.mine && !m.busy); };
    $("#rm-mine").onchange = (e) => { m.mine = e.target.checked; keep(); $("#rm-make").disabled = !(m.pick.size && m.name.trim() && m.mine && !m.busy); };
    ["#rm-about", "#rm-by", "#rm-tags", "#rm-theme"].forEach((s) => $(s).oninput = keep);
    $$(".rm-kind").forEach((d) => d.ontoggle = () => { m.open[d.dataset.k] = d.open; });
    $$("[data-rm-c]").forEach((c) => c.onchange = () => { keep(); c.checked ? m.pick.add(c.dataset.rmC) : m.pick.delete(c.dataset.rmC); rmMakeDraw(); });
    $$("[data-rm-allk]").forEach((b) => b.onclick = () => { keep(); rmCards(b.dataset.rmAllk).forEach((x) => m.pick.add(b.dataset.rmAllk + ":" + x.id)); rmMakeDraw(); });
    $$("[data-rm-nonek]").forEach((b) => b.onclick = () => { keep(); [...m.pick].filter((x) => x.startsWith(b.dataset.rmNonek + ":")).forEach((x) => m.pick.delete(x)); rmMakeDraw(); });
    $("#rm-make").onclick = () => rmMake();
  }
  async function rmMake() {
    const m = RM.mk; let made = false; m.busy = true; $("#rm-make").disabled = true; $("#rm-make").textContent = "Creating…";
    try {
      const picked = [...m.pick].map((key) => { const [k, ...r] = key.split(":"), id = r.join(":"); return { k, c: rmCards(k).find((y) => y.id === id) }; }).filter((x) => x.c);
      const notMine = picked.map((x) => [x, spkWhy(x.k, x.c)]).filter(([, w]) => w);   // checked again here: only your own work goes in a pack
      if (notMine.length) throw new Error(`${notMine.map(([x, w]) => `“${x.c.title}” (${w})`).slice(0, 5).join("; ")} can't go in a pack. ${SPK_RULE}`);
      if (!m.mine) throw new Error("Tick that you made these yourself. " + SPK_RULE);
      const have = new Set(picked.map((x) => x.k + ":" + x.c.id));
      for (const x of [...picked]) for (const id of await SPK_KINDS[x.k].needs?.(x.c) || []) {   // the movements a template uses, and the guides a workflow's steps read, go along
        const k = id.startsWith("gd-") ? "guides" : "movements", c = rmCards(k).find((y) => y.id === id); if (c && !have.has(k + ":" + id)) { have.add(k + ":" + id); picked.push({ k, c }); } }
      const items = [];
      for (const { k, c } of picked) {
        items.push(await spkItem(k, c));
      }
      const body = { name: m.name, description: m.about, by: m.by, theme: m.theme || "", tags: parseTags(m.tags), items };
      try { await rmApi("POST", "packs", body); }
      catch (e) { if (!/already a pack/.test(e.message) || !confirm(e.message + "\n\nReplace it with these cards?")) throw e; await rmApi("POST", "packs", { ...body, replace: true }); }
      toast(`The pack “${m.name}” is made (${items.length} cards). It is in the Showcase.`);
      Object.assign(m, { pick: new Set(), name: "", about: "", tags: "", theme: "", mine: false }); RM.packs = null; made = true;
    } catch (e) { toast(e.message); }
    m.busy = false; made ? rmGo("") : rmPage();
  }

  ADDONS["studio-packs"] = { page: () => { rmPage(); rmWorkflows(); if (typeof a11y === "function") a11y($("#main")); } };   // a Workshop page (left menu → Workshop), /addon/studio-packs
})();
