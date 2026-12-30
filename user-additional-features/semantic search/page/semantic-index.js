// ---- The semantic search add-on's page part: Site Settings → Semantic index (the panel is the studio's own; this fills
// it). Which embedder reads the Catalog, how far it has got, what waits to be read, the checks, Rebuild, and what is read.
(() => {
  const SI = { st: null, at: 0, loading: false, timer: 0, more: false };
  const onTab = () => view.page === "semantic-index";
  async function load() {
    if (SI.loading) return;
    SI.loading = true;
    try { const r = await fetch("/api/semantic-index"); if (r.ok) { SI.st = await r.json(); SI.at = Date.now(); } }
    catch { /* the studio didn't answer: the page says so on its own */ }
    finally { SI.loading = false; }
    if (typeof ssPanelsRedraw === "function") ssPanelsRedraw();
  }
  const kindWord = { images: "pictures", audio: "sounds", videos: "videos" };
  // (2026-12-16, owner) which sources it reads, and in each which fields: a box per source, a box per field
  function sourcesList(st) {
    if (!st.sources) return "";
    return `<div class="si-sources" style="margin-top:8px;display:grid;gap:6px">${st.sources.map((s) => `<div class="si-source" data-source="${esc(s.id)}" style="border:1px solid var(--line,#ddd);border-radius:var(--round-control);padding:6px 8px">
        <label class="row" style="gap:6px;align-items:center"><input type="checkbox" class="si-on" data-onoff ${s.on ? "checked" : ""}><b>${esc(s.label)}</b>${help(s.about)}
          <span class="muted" style="font-size:var(--size-small);margin-left:auto">${s.on ? (st.provider ? `${s.indexed} of ${s.total} read` : `${s.total}`) : `${s.total} · not read`}</span></label>
        ${s.on ? `<div class="row" style="gap:10px;flex-wrap:wrap;margin:4px 0 0 22px;font-size:var(--size-small)">${(s.all_fields || []).map((f) => `<label class="row" style="gap:4px"><input type="checkbox" class="si-field" value="${esc(f.id)}" ${(s.fields || []).includes(f.id) ? "checked" : ""}>${esc(f.label)}</label>`).join("")}</div>` : ""}</div>`).join("")}</div>`;
  }
  // (2026-12-29, owner) the index's own limits and its checks, in a section that starts closed
  const pick = (id, vals, now) => `<select id="${id}">${vals.map((v) => `<option value="${v}" ${v === now ? "selected" : ""}>${v}</option>`).join("")}</select>`;
  function moreSection(st) {
    return `<details class="si-more" style="margin-top:12px" ${SI.more ? "open" : ""}><summary>How the index is kept</summary>
        <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end;margin-top:8px">
          <div><label>Most index files ${help("The index is kept in small files, so one change rewrites only one of them. Their number doubles as the index grows, up to this. Lower it and the files are joined at the next save.")}</label>${pick("si-maxfiles", [64, 256, 1024], st.max_files)}</div>
          <div><label>Changes read together ${help("Changed items wait in a short list and are read by the next search by meaning. When this many wait, they are read in the background without a search.")}</label>${pick("si-todomax", [10, 25, 50, 100], st.todo_max)}</div></div>
        <label class="check" style="margin-top:10px"><input type="checkbox" role="switch" id="si-auto" ${st.auto_check === false ? "" : "checked"}> Check everything by itself when needed ${help("A full check compares every item with what was read of it and reads only what differs. It runs by itself when the index is first made, after a backup is brought back, when the embedder changes or the list of changes is lost, and after a studio update (only the lists it ships).")}</label>
        <div class="row" style="gap:10px;align-items:center;margin-top:10px"><button type="button" class="ghost small" id="si-check" ${st.ready && !st.checking ? "" : "disabled"}>Check everything now</button>
          <span class="muted" style="font-size:var(--size-small)">${st.checking ? "Checking…" : "Reads again only what changed. Rebuild forgets everything and reads it all again."}</span></div></details>`;
  }
  // (2026-12-18, owner) the settings are in Site Settings → Semantic index; the Connections tab keeps only its connection cards
  function body() {
    if (!SI.st) return `<div class="muted">Loading…</div>`;
    if (Date.now() - SI.at > 4000) load();
    const st = SI.st, ls = st.last_sync || {}, pct = st.total ? Math.round(100 * st.indexed / st.total) : 100;
    const opts = [`<option value="" ${st.provider ? "" : "selected"}>Off: search by words</option>`, ...(st.embedders || []).map((e) => `<option value="${esc(e.id)}" ${e.id === st.provider ? "selected" : ""}>🧭 ${esc(e.name)} (on this Mac)</option>`)];
    if (st.provider && !st.ready) opts.push(`<option value="${esc(st.provider)}" selected>⚠ an embedder that was removed</option>`);
    return `<div class="muted">What Catalog's <b>By meaning</b>, Auto-pilot and the AI agents use to find things by what they mean, rather than reading whole lists. ${help("Search the studio by what things mean. The embedder you choose reads the sources you turn on below (the Catalog's pictures, sounds and videos to begin with), and in each only the fields you tick, once, and again only when one changes; a deleted one is dropped. A search's words are read the same way and the closest things come first, with how close they are. Catalog's By meaning, Auto-pilot's searches and the AI agents' searches use it; a source left off is searched by words.")}</div>
        <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end;margin-top:10px">
          <div><label>Embedder ${help("The model that reads the Catalog. Add one on this Mac under Locally hosted below (role: Embedder). Online embedders come later. Each embedder keeps its own index, so switching back doesn't read everything again.")}</label><select id="si-provider">${opts.join("")}</select></div>
          <button type="button" class="ghost small" id="si-rebuild" ${st.ready ? "" : "disabled"} data-tip="Forget what was read and read everything again">↻ Rebuild</button></div>
        ${st.check_needed ? `<div class="muted" style="margin-top:8px">${esc(st.check_needed)} Searches still work; use Check everything now when it suits you.</div>` : ""}
        ${st.problem ? `<div class="err" style="margin-top:8px">⚠ The last check didn't work: ${esc(st.problem)}</div>` : ""}
        ${st.provider ? `<div style="margin-top:12px"><div class="row between"><b>${st.indexed} of ${st.total} read</b><span class="muted" style="font-size:var(--size-small)">${st.syncing ? "reading…" : st.waiting ? `${st.waiting} ${st.waiting === 1 ? "change waits" : "changes wait"} for the next search` : ls.at ? `last change ${esc(ls.at)}: ${ls.added || 0} added, ${ls.changed || 0} changed, ${ls.removed || 0} dropped` : "not read yet"}</span></div>
          <div class="si-bar" style="height:6px;border-radius:var(--round-small);background:var(--line,#ddd);margin:6px 0"><div style="height:100%;width:${pct}%;border-radius:var(--round-small);background:var(--accent,#7b4fe0)"></div></div>
          <div class="muted" style="font-size:var(--size-small)">${st.sources ? "" : Object.entries(st.by_kind || {}).map(([k, v]) => `${esc(kindWord[k] || k)}: ${v.indexed} of ${v.total}`).join(" · ")}${st.dims ? `${st.sources ? "" : " · "}${st.dims} numbers each` : ""}</div></div>`
        : `<div class="muted" style="font-size:var(--size-small);margin-top:10px">Off: searches go by words. ${(st.embedders || []).length ? "Choose an embedder above to search by meaning." : "Add an embedder under Locally hosted below, then choose it above."}</div>`}
        <div class="side-title" style="margin-top:14px">What it reads</div><div class="muted" style="font-size:var(--size-small)">${esc(st.reads || "")}</div>
        ${sourcesList(st)}
        <div class="row" style="gap:10px;flex-wrap:wrap;margin-top:10px;align-items:flex-end">
          <div><label>Lowest match ${help("Matches less alike than this aren't shown (0 to 1).")}</label><input id="si-min" type="number" min="0" max="1" step="0.05" value="${esc(st.min_score)}" style="width:80px"></div>
          <div><label>Close match ${help("From this score a match is close enough to use as it is: Auto-pilot uses it rather than making a near copy (0 to 1).")}</label><input id="si-close" type="number" min="0" max="1" step="0.05" value="${esc(st.close_score)}" style="width:80px"></div></div>
        ${moreSection(st)}`;
  }
  function wire(box) {
    const st = SI.st; if (!st) return;
    const q = (s) => box.querySelector(s);
    const save = (b) => call("POST", "semantic-index", b).then((d) => { SI.st = d; SI.at = Date.now(); ssPanelsRedraw(); }).catch(() => {});
    q("#si-provider").onchange = (e) => save({ provider: e.target.value });
    q("#si-rebuild").onclick = () => { if (confirm("Read everything turned on below again with this embedder?")) call("POST", "semantic-index/rebuild").then((d) => { SI.st = d; SI.at = Date.now(); ssPanelsRedraw(); }).catch(() => {}); };
    const scores = () => { const lo = Number(q("#si-min").value), hi = Number(q("#si-close").value); if (lo >= 0 && hi <= 1 && lo <= hi) save({ min_score: lo, close_score: hi }); else toast("Lowest match must be 0 to 1 and not above Close match."); };
    q("#si-maxfiles").onchange = (e) => save({ max_files: Number(e.target.value) });
    q("#si-todomax").onchange = (e) => save({ todo_max: Number(e.target.value) });
    q("#si-auto").onchange = (e) => save({ auto_check: e.target.checked });
    q("#si-check").onclick = () => call("POST", "semantic-index/check").then((d) => { SI.st = d; SI.at = Date.now(); ssPanelsRedraw(); }).catch(() => {});
    q(".si-more").ontoggle = (e) => { SI.more = e.target.open; };
    q("#si-min").onchange = scores; q("#si-close").onchange = scores;
    box.querySelectorAll(".si-source").forEach((sb) => {
      const id = sb.dataset.source;
      sb.querySelector(".si-on").onchange = (e) => save({ sources: { [id]: { on: e.target.checked } } });
      sb.querySelectorAll(".si-field").forEach((f) => f.onchange = () => {
        const fields = [...sb.querySelectorAll(".si-field")].filter((x) => x.checked).map((x) => x.value);
        if (!fields.length) { f.checked = true; toast("Leave at least one field ticked, or turn the whole source off."); return; }
        save({ sources: { [id]: { fields } } });
      });
    });
    clearTimeout(SI.timer);
    if (st.syncing || st.checking || (st.ready && st.indexed < st.total)) SI.timer = setTimeout(() => { SI.at = 0; if ($("[data-ss-panel=semantic-index]")) load(); }, 2500);   // while it reads, the count goes up
  }
  // the Connections tab: only the embedders on this Mac (its connection cards)
  function page() {
    $("#main").innerHTML = `<div class="card">${connLocalSection("semantic-index")}</div>`;
    pageTabs();
    connWireLocal("semantic-index");
  }
  if (typeof SITE_SETTINGS !== "undefined" && !SITE_SETTINGS.some((x) => x.id === "semantic-index")) SITE_SETTINGS.push({ id: "semantic-index", group: "semantic", when: () => installed("semantic-search"),
    panel: { load: () => { SI.at = 0; return load(); }, render: body, wire } });
  Object.assign(ADDONS["semantic-search"] ||= {}, { indexPage: page, status: () => SI.st });
  if (onTab()) render();
})();
