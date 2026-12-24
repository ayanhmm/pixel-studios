// Studio packs (2026-12-24, owner): the Studio packs page (Workshop menu): packs of things made by the studio's authors, imported
// into your own cards with one click (Showcase), and a Create pack tab that turns your own cards into a pack. What a pack can hold
// and how each kind is exported and imported is in pack-kinds.js. Importing calls the studio's own routes (the same as pressing
// Create), so names and limits are checked in one place, then tags the card so its source says "studio pack".
// Names start with rm. Its server part is /api/studio-packs (server/web/StudioPacksRoutes.java).
(() => {
  const RM = { tab: "browse", packs: null, problems: [], open: "", pack: null, pick: new Set(), status: "all", tag: "", err: "",
    mk: { pick: new Set(), name: "", about: "", by: "", tags: "", open: {}, busy: false } };
  const rmApi = (method, path, body) => spkApi(method, "studio-packs/" + path, body);
  const countsText = (p) => SPK_ORDER.map((k) => [SPK_KINDS[k].label, (p.items || []).filter((i) => i.kind === k).length]).filter((x) => x[1]).map(([l, n]) => `${n} ${l.toLowerCase()}`).join(" · ") || "empty";
  // how much of a pack you already have: none | some | all (by title, as each card is matched)
  const rmState = (p) => { const n = (p.items || []).length, h = (p.items || []).filter((i) => spkHave(i.kind, i.title)).length; return !n || !h ? "none" : h === n ? "all" : "some"; };
  const STATE = { none: "Not imported", some: "Partly imported", all: "Imported" };
  const rmTabs = () => tabBar([["browse", "Showcase"], ["make", "Create pack"]], RM.tab, { attr: "rmtab", cls: "sub-nav rm-tabs", label: "Studio packs sections" });
  const tagLine = (xs) => (xs || []).map((t) => `<span class="badge">${esc(t)}</span>`).join(" ");
  const parseTags = (txt) => [...new Set(String(txt).split(",").map((t) => t.trim().toLowerCase()).filter(Boolean))].slice(0, 12);

  function rmPage() {
    if (RM.tab === "make") return rmMakeDraw();
    if (RM.open) return rmOpenDraw();
    rmBrowseDraw();
    // asked again each time the page is drawn (a pack may have been added by hand); drawn again only when it changed
    rmApi("GET", "packs").then((d) => { const was = JSON.stringify([RM.packs, RM.problems]); RM.packs = d.packs; RM.problems = d.problems || []; RM.err = ""; return was !== JSON.stringify([RM.packs, RM.problems]); },
      (e) => { RM.err = e.message; if (!RM.packs) RM.packs = []; return true; }).then((changed) => { if (changed && !RM.open && RM.tab === "browse") rmBrowseDraw(); });
  }
  const rmWireTabs = () => $$("[data-rmtab]").forEach((b) => b.onclick = () => { RM.tab = b.dataset.rmtab; RM.open = ""; rmPage(); });

  // ---------------------------------------------------------------- showcase
  function rmBrowseDraw() {
    const all = RM.packs, ps = all && all.filter((p) => (RM.status === "all" || rmState(p) === RM.status) && (!RM.tag || (p.tags || []).includes(RM.tag)));
    const tags = [...new Set((all || []).flatMap((p) => p.tags || []))].sort();
    const chip = (attr, v, l, on) => `<button type="button" class="tog small" aria-pressed="${on}" data-${attr}="${esc(v)}">${esc(l)}</button>`;
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold rm-intro"><h2>Studio packs</h2>
      <p class="muted">Pictures (with their accuracy scores), movements, templates, drawing-desk shapes, guides, creation styles and agent instructions made by the studio's authors, ready to use. Open a pack, tick what you want and import it: each one becomes your own card, tagged “studio pack”, to change or delete as you like. Nothing is ever overwritten, and what you already have is marked.</p></div>
      ${RM.err ? `<div class="err">${esc(RM.err)}</div>` : ""}
      ${all && all.length ? `<div class="row rm-filters" style="gap:6px;flex-wrap:wrap;margin:8px 0" role="group" aria-label="Filter the packs">${chip("rm-st", "all", "All", RM.status === "all")}${Object.entries(STATE).map(([k, l]) => chip("rm-st", k, l, RM.status === k)).join("")}
        ${tags.length ? `<span class="muted" style="font-size:12px">Tags:</span>${tags.map((t) => chip("rm-tg", t, t, RM.tag === t)).join("")}` : ""}</div>` : ""}
      ${ps ? (ps.length ? `<div class="rm-packs">${ps.map((p) => `<button type="button" class="rm-pack card nofold" data-rm-open="${esc(p.id)}"><b>${esc(p.name)}</b>
          <span class="badge ${rmState(p) === "all" ? "ready" : ""}">${STATE[rmState(p)]}</span>
          <span class="muted rm-desc">${esc(p.description || "")}</span><span class="muted rm-counts">${esc(countsText(p))}</span>
          ${(p.tags || []).length ? `<span class="rm-tags">${tagLine(p.tags)}</span>` : ""}<span class="rm-lic muted" data-tip="${esc(p.licence || "")}">${esc(short(p.licence || "", 60))}</span></button>`).join("")}</div>`
        : `<div class="empty">${all.length ? "No pack matches this filter." : "No packs here yet. Make one from your own cards in the “Create pack” tab."}</div>`) : `<div class="muted">Loading…</div>`}
      ${(RM.problems || []).map((t) => `<div class="muted" style="font-size:12px">${esc(t)}</div>`).join("")}`;
    rmWireTabs();
    $$("[data-rm-open]").forEach((b) => b.onclick = () => rmOpen(b.dataset.rmOpen));
    $$("[data-rm-st]").forEach((b) => b.onclick = () => { RM.status = b.dataset.rmSt; rmBrowseDraw(); });
    $$("[data-rm-tg]").forEach((b) => b.onclick = () => { RM.tag = RM.tag === b.dataset.rmTg ? "" : b.dataset.rmTg; rmBrowseDraw(); });
  }
  async function rmOpen(id) {
    RM.open = id; RM.pack = null; RM.pick = new Set(); rmOpenDraw();
    try { RM.pack = await rmApi("GET", "packs/" + encodeURIComponent(id)); } catch (e) { toast(e.message); RM.open = ""; return rmPage(); }
    rmOpenDraw();
  }
  function rmOpenDraw() {
    const p = RM.pack;
    if (!p) { $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><div class="muted">Loading…</div></div>`; rmWireTabs(); return; }
    const items = p.items || [], fresh = items.map((it, i) => [it, i]).filter(([it]) => !spkHave(it.kind, it.title));
    const row = ([it, i]) => { const have = spkHave(it.kind, it.title);
      return `<label class="rm-item ${have ? "have" : ""}"><input type="checkbox" data-rm-i="${i}" ${RM.pick.has(i) ? "checked" : ""} ${have ? "disabled" : ""}> <span class="grow"><b>${esc(it.title)}</b> ${it.group ? `<span class="muted">· ${esc(it.group)}</span>` : ""} ${tagLine((it.tags || []).slice(0, 4))}</span> ${have ? `<span class="badge">you have it</span>` : ""}</label>`; };
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><div class="row between"><div class="row" style="gap:8px;align-items:center"><button type="button" class="ghost small icon-only" id="rm-back" data-tip="Back to the showcase" aria-label="Back to the showcase">←</button><h2 style="margin:0">${esc(p.name)}</h2><span class="badge ${rmState(p) === "all" ? "ready" : ""}">${STATE[rmState(p)]}</span></div>
        <span class="muted">${esc(countsText(p))}</span></div>
      ${p.description ? `<p class="muted">${esc(p.description)}</p>` : ""}
      <div class="muted" style="font-size:12px">${esc(p.licence || "")}${p.by ? ` · by ${esc(p.by)}` : ""}${p.credits ? ` · ${esc(p.credits)}` : ""}</div>
      <div class="row" style="gap:6px;align-items:center;margin-top:6px;flex-wrap:wrap"><span class="muted" style="font-size:12px">Tags:</span>${tagLine(p.tags) || `<span class="muted" style="font-size:12px">none</span>`}<button type="button" class="ghost small" id="rm-retag" data-tip="Change this pack's tags (they help you find it in the showcase)">✎ Edit tags</button></div>
      ${SPK_ORDER.map((k) => { const xs = items.map((it, i) => [it, i]).filter(([it]) => it.kind === k); return xs.length ? `<div class="side-title">${SPK_KINDS[k].icon} ${esc(SPK_KINDS[k].label)} <span class="muted">${xs.length}</span></div>${xs.map(row).join("")}` : ""; }).join("")}
      <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap"><button type="button" class="ghost" id="rm-all" ${fresh.length ? "" : "disabled"}>Tick all new</button>
        <button type="button" id="rm-go" ${RM.pick.size ? "" : "disabled"}>⤓ Import ${RM.pick.size || ""} ticked</button>
        <span class="muted" style="font-size:12px;align-self:center">${fresh.length ? `${fresh.length} of ${items.length} are new to you.` : "You have all of these already."} Agent instructions come in switched on, as with samples.</span></div></div>`;
    rmWireTabs();
    $("#rm-back").onclick = () => { RM.open = ""; rmPage(); };
    $$("[data-rm-i]").forEach((c) => c.onchange = () => { c.checked ? RM.pick.add(+c.dataset.rmI) : RM.pick.delete(+c.dataset.rmI); rmOpenDraw(); });
    $("#rm-all").onclick = () => { fresh.forEach(([, i]) => RM.pick.add(i)); rmOpenDraw(); };
    $("#rm-go").onclick = () => rmImport(p);
    $("#rm-retag").onclick = async () => { const t = prompt("Tags for this pack, separated by commas (at most 12):", (p.tags || []).join(", ")); if (t === null) return;
      try { const d = await rmApi("POST", `packs/${encodeURIComponent(p.id)}/tags`, { tags: parseTags(t) }); p.tags = d.tags; RM.packs = null; rmOpenDraw(); } catch (e) { toast(e.message); } };
  }
  async function rmImport(p) {
    const go = $("#rm-go"); go.disabled = true; go.textContent = "Importing…";
    let done = 0; const failed = [], ids = {};   // ids: a movement's old id → its new one, for the templates that use it
    for (const i of [...RM.pick].sort((a, b) => SPK_ORDER.indexOf(p.items[a].kind) - SPK_ORDER.indexOf(p.items[b].kind) || a - b)) {
      const it = p.items[i], k = SPK_KINDS[it.kind], lib = LIBS[it.kind];
      try {
        if (k.lib) {
          if (!lib) throw new Error(`this studio has no “${it.kind}” cards`);
          await spkApi("POST", lib.api, { ...it.data, by: `studio pack: ${p.name}`, ...(it.kind === "instructions" ? { enabled: true } : {}) });
        } else { const nid = await k.make(it, p, ids); if (it.kind === "movements" && it.ref) ids[it.ref] = nid; }
        done++;
      } catch (e) { failed.push(`${it.title}: ${e.message}`); }
    }
    RM.pick = new Set();
    toast(`${done} card${done === 1 ? "" : "s"} imported${failed.length ? `, ${failed.length} not` : ""}. Each is tagged “${SPK_TAG}”.`);
    if (failed.length) alert(`Not imported:\n${failed.join("\n")}`);
    await refresh(true);
    rmOpenDraw();
  }

  // ---------------------------------------------------------------- create a pack
  function rmCards(k) { const K = SPK_KINDS[k]; return K.lib ? (LIBS[k]?.items() || []).filter((x) => !x.project && !/^studio pack/.test(x.by || "")).map((x) => ({ id: x.id, title: x.title || x.header || "(untitled)", group: x.group || x.header || "", tags: [], card: x })) : K.cards().filter((c) => !(c.tags || []).includes("from " + SPK_TAG)); }
  function rmMakeDraw() {
    const m = RM.mk;
    $("#main").innerHTML = `${rmTabs()}<div class="card nofold"><h2>Create a pack</h2>
      <p class="muted">Tick your own cards to put in a pack, in this studio's <b>studio packs</b> folder. Put in only what you made yourself: nothing taken from someone else's work, and no private details. Cards that came from a studio pack are not offered again. Templates bring the movements they use.</p>
      <label>Pack name <input id="rm-name" maxlength="60" value="${esc(m.name)}" placeholder="e.g. Mythology writing guides"></label>
      <label>What is in it <textarea id="rm-about" rows="2" maxlength="400" placeholder="One or two lines: who it is for and what it helps with">${esc(m.about)}</textarea></label>
      <div class="row" style="gap:12px;flex-wrap:wrap"><label class="grow">Made by <input id="rm-by" maxlength="60" value="${esc(m.by)}" placeholder="Your name or studio"></label>
        <label class="grow">Tags, separated by commas <input id="rm-tags" maxlength="200" value="${esc(m.tags)}" placeholder="e.g. mythology, starter"></label></div>
      ${SPK_ORDER.map((k) => { const xs = rmCards(k), K = SPK_KINDS[k]; return `<details class="rm-kind" ${m.open[k] ? "open" : ""} data-k="${k}"><summary>${K.icon} ${esc(K.label)} <span class="muted">${xs.filter((x) => m.pick.has(k + ":" + x.id)).length} of ${xs.length} ticked</span></summary>
        ${xs.length ? `<div class="row" style="gap:6px;margin:4px 0"><button type="button" class="ghost small" data-rm-allk="${k}">Tick all</button><button type="button" class="ghost small" data-rm-nonek="${k}">Clear</button></div>${xs.map((x) => `<label class="rm-item"><input type="checkbox" data-rm-c="${k}:${esc(x.id)}" ${m.pick.has(k + ":" + x.id) ? "checked" : ""}> <span class="grow"><b>${esc(x.title)}</b> <span class="muted">${esc(x.group)}</span></span></label>`).join("")}` : `<div class="muted">You have none to share here.</div>`}</details>`; }).join("")}
      <div class="row" style="gap:8px;margin-top:12px"><button type="button" id="rm-make" ${m.pick.size && m.name.trim() && !m.busy ? "" : "disabled"}>📦 Create the pack (${m.pick.size} card${m.pick.size === 1 ? "" : "s"})</button></div></div>`;
    rmWireTabs();
    const keep = () => { m.name = $("#rm-name").value; m.about = $("#rm-about").value; m.by = $("#rm-by").value; m.tags = $("#rm-tags").value; };
    $("#rm-name").oninput = () => { keep(); $("#rm-make").disabled = !(m.pick.size && m.name.trim() && !m.busy); };
    ["#rm-about", "#rm-by", "#rm-tags"].forEach((s) => $(s).oninput = keep);
    $$(".rm-kind").forEach((d) => d.ontoggle = () => { m.open[d.dataset.k] = d.open; });
    $$("[data-rm-c]").forEach((c) => c.onchange = () => { keep(); c.checked ? m.pick.add(c.dataset.rmC) : m.pick.delete(c.dataset.rmC); rmMakeDraw(); });
    $$("[data-rm-allk]").forEach((b) => b.onclick = () => { keep(); rmCards(b.dataset.rmAllk).forEach((x) => m.pick.add(b.dataset.rmAllk + ":" + x.id)); rmMakeDraw(); });
    $$("[data-rm-nonek]").forEach((b) => b.onclick = () => { keep(); [...m.pick].filter((x) => x.startsWith(b.dataset.rmNonek + ":")).forEach((x) => m.pick.delete(x)); rmMakeDraw(); });
    $("#rm-make").onclick = () => rmMake();
  }
  async function rmMake() {
    const m = RM.mk; m.busy = true; $("#rm-make").disabled = true; $("#rm-make").textContent = "Creating…";
    try {
      const picked = [...m.pick].map((key) => { const [k, ...r] = key.split(":"), id = r.join(":"); return { k, c: rmCards(k).find((y) => y.id === id) }; }).filter((x) => x.c);
      const have = new Set(picked.map((x) => x.k + ":" + x.c.id));
      for (const x of [...picked]) for (const mv of SPK_KINDS[x.k].needs?.(x.c) || []) {   // the movements a template uses go along
        const c = rmCards("movements").find((y) => y.id === mv); if (c && !have.has("movements:" + mv)) { have.add("movements:" + mv); picked.push({ k: "movements", c }); } }
      const items = [];
      for (const { k, c } of picked) {
        const K = SPK_KINDS[k];
        if (K.lib) items.push({ kind: k, ref: c.id, title: c.title, group: c.group, data: spkDrop(Object.fromEntries(["title", "text", "group", "header", "when"].filter((f) => c.card[f] != null).map((f) => [f, c.card[f]])), []) });
        else items.push(await K.export(c));
      }
      const body = { name: m.name, description: m.about, by: m.by, tags: parseTags(m.tags), items };
      try { await rmApi("POST", "packs", body); }
      catch (e) { if (!/already a pack/.test(e.message) || !confirm(e.message + "\n\nReplace it with these cards?")) throw e; await rmApi("POST", "packs", { ...body, replace: true }); }
      toast(`The pack “${m.name}” is made (${items.length} cards). It is in the Showcase.`);
      Object.assign(m, { pick: new Set(), name: "", about: "", tags: "" }); RM.packs = null; RM.tab = "browse";
    } catch (e) { toast(e.message); }
    m.busy = false; rmPage();
  }

  ADDONS["studio-packs"] = { page: () => { rmPage(); if (typeof a11y === "function") a11y($("#main")); } };   // a Workshop page (left menu → Workshop), /addon/studio-packs
})();
