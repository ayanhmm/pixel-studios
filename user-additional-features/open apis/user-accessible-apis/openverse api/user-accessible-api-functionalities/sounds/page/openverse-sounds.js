// Openverse sounds: the search box under ＋ Add → Online libraries (an open API of its own, 2026-12-03).
// ---- Openverse (openverseApi in its addresses.json): free, openly licensed music, sound effects and ambience. The studio
// searches and downloads (the page never talks to Openverse); saved files go into your audio with their licence and
// credit. Only licences that allow commercial use and changes are shown unless you tick "all licences".
const OV = { q: "", category: "", length: "", all: false, page: 1, results: null, busy: false, error: "", count: 0, pages: 0, source: "", exclude: "", ext: "", ltype: false, related: "" };
function openverseBox() {
  return `<div class="card" id="ov-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Openverse: free music &amp; sounds</h3>${help("Openverse is WordPress's free search of over 800,000 openly licensed audio files: music, sound effects, ambience. No account, no limit in the studio (Openverse itself allows a limited number of searches an hour). Press ▶ to listen; Save puts it in your audio with its licence and credit. By default only CC0, Public Domain and CC BY are shown: they allow monetised videos and changes. CC BY needs its credit line in your caption or description (it's kept with the file: Copy credit). Openverse asks you to double-check each licence on the source page (↗).")}</div></div>
    <div class="ov-ctl">${ovControls()}</div><div class="ov-res">${ovResults()}</div></div>`;
}
const ovControls = () => `<div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
    <input type="search" class="ov-q" value="${esc(OV.q)}" placeholder="e.g. temple bells, calm flute, whoosh" style="flex:1;min-width:200px" data-nodirty>
    <select class="ov-cat" style="width:auto"><option value="">Everything</option><option value="music" ${OV.category === "music" ? "selected" : ""}>Music</option><option value="sound_effect" ${OV.category === "sound_effect" ? "selected" : ""}>Sound effects</option></select>
    <select class="ov-len" style="width:auto"><option value="">Any length</option><option value="short" ${OV.length === "short" ? "selected" : ""}>Short (under 30 s)</option><option value="medium" ${OV.length === "medium" ? "selected" : ""}>Medium (30 s–2 min)</option><option value="long" ${OV.length === "long" ? "selected" : ""}>Long (over 2 min)</option></select>
    <label class="check" style="margin:0" data-tip="Also show licences with limits (non-commercial, no changes, share-alike). They're marked, and saving one asks first."><input type="checkbox" class="ov-all" ${OV.all ? "checked" : ""}> All licences</label>
    <button type="button" class="ov-go">Search</button></div>
  <details class="clip-prompt src-more"><summary>More filters${moreCount([OV.source, OV.exclude, OV.ext, OV.ltype])}</summary>
    <div class="src-grid">
      <label>From</label><span class="row" style="gap:6px;flex-wrap:wrap"><select class="ov-src" style="width:auto">${[["", "Any source"], ["jamendo", "Jamendo (music)"], ["freesound", "Freesound (sound effects)"], ["wikimedia_audio", "Wikimedia"]].map(([k, l]) => `<option value="${k}" ${OV.source === k ? "selected" : ""}>${l}</option>`).join("")}${OV.source && !["jamendo", "freesound", "wikimedia_audio"].includes(OV.source) ? `<option selected>${esc(OV.source)}</option>` : ""}</select>
        <input class="ov-ex" placeholder="leave out sources, e.g. freesound" value="${esc(OV.exclude)}" style="flex:1;min-width:150px"></span>
      <label>File type</label><select class="ov-ext" style="width:auto">${[["", "Any"], ["mp3", "MP3"], ["wav", "WAV"], ["ogg", "OGG"], ["flac", "FLAC"]].map(([k, l]) => `<option value="${k}" ${OV.ext === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label>Use</label><label class="check" style="margin:0" data-tip="Only licences that allow monetised videos and changes (matters when All licences is ticked)"><input type="checkbox" class="ov-lt" ${OV.ltype ? "checked" : ""}> commercial use and changes allowed</label>
    </div></details>`;
function ovResults() {
  const top = srcStates(OV, "Searching Openverse…");
  if (top) return top;
  if (!OV.results.length) return nothingFound(OV.all ? "" : ", or tick All licences");
  const saved = new Set((S.audio || []).map((a) => a.openverse_id).filter(Boolean));
  return `${srcRelated(OV, "ov")}
    <div class="muted" style="font-size:12px;margin:8px 0">${OV.related ? `${OV.results.length} like it` : `${OV.count} found · page ${OV.page} of ${OV.pages || 1}`}</div>
    ${OV.results.map((x) => `<div class="ov-row" data-ov="${esc(x.id)}">
      <button type="button" class="ghost small icon-only ov-play" data-tip="Listen" aria-label="Listen">▶</button>
      <div class="grow" style="min-width:0"><div class="ov-title">${esc(x.title)}</div>
        <div class="muted" style="font-size:12px">${x.creator ? `by ${esc(x.creator)} · ` : ""}${secs(x.duration)} s · ${esc(x.category ? x.category.replace("_", " ") : "audio")} · ${esc(x.source || "")}
          ${x.landing ? ` · <a href="${safeHref(x.landing)}" target="_blank" rel="noopener">source ↗</a>` : ""} · <a href="#" class="ov-like" data-tip="Find more like this one">more like this</a></div>
        ${(x.genres || []).length || (x.tags || []).length ? `<div class="ov-tags">${[...(x.genres || []).map((g) => `<span class="tag-chip small">${esc(g)}</span>`), ...(x.tags || []).slice(0, 5).map((t) => `<span class="tag-chip small muted-chip">${esc(t.name)}</span>`)].join("")}</div>` : ""}
        ${x.warning ? `<div class="au-warn">⚠ ${esc(x.warning)}</div>` : ""}</div>
      ${srcLicence(x, x.license_url || "#", x.safe ? (x.license === "by" ? "Fine for monetised videos; credit the creator" : "Fine for monetised videos, no credit needed") : "Has limits: check before using", licenceCode(x))}
      ${srcSave(saved.has(x.id), "ov")}</div>`).join("")}
    ${srcPager("ov", OV.page > 1, OV.page < (OV.pages || 1))}`;
}
function wireOpenverse() {
  const box = $("#ov-box");
  if (!box) return;
  sourceSearch({ st: OV, box, pre: "ov", draw: ovResults, paging: "page", url: "/api/openverse/search",
    read: () => { OV.q = $(".ov-q", box).value.trim(); OV.category = $(".ov-cat", box).value; OV.length = $(".ov-len", box).value; OV.all = $(".ov-all", box).checked;
      Object.assign(OV, { source: $(".ov-src", box).value, exclude: $(".ov-ex", box).value.trim(), ext: $(".ov-ext", box).value, ltype: $(".ov-lt", box).checked, related: "" }); },
    params: (page) => ({ q: OV.q, page: String(page), ...(OV.category ? { category: OV.category } : {}), ...(OV.length ? { length: OV.length } : {}), ...(OV.all ? { all: "1" } : {}),
      ...(OV.source ? { source: OV.source } : {}), ...(OV.exclude ? { excluded_source: OV.exclude.replace(/\s+/g, "") } : {}), ...(OV.ext ? { extension: OV.ext } : {}), ...(OV.ltype ? { license_type: "commercial,modification" } : {}) }),
    take: (d) => ({ results: d.results, count: d.count, pages: d.pages }),
    like: { url: "/api/openverse/related", name: "Openverse", query: (x) => ({ kind: "audio", id: x.id }) },
    card: [".ov-row", (row) => OV.results.find((y) => y.id === row.dataset.ov), (row, x) => {
      // one preview at a time, streamed from the source only when you press it
      $(".ov-play", row).onclick = (e) => playToggle("ov:" + x.id, x.preview, { btn: e.currentTarget, group: $$(".ov-play", box), fail: "Couldn't play it here; open its source page ↗" });
    }],
    save: { ask: (x) => `“${x.title}” is ${licenceCode(x)}: ${x.warning}\n\nSave it anyway? Only if you've checked it's fine for how you'll use it.`,
      send: (x) => call("POST", "openverse/save", { id: x.id, q: OV.q, ...(x.safe ? {} : { allow: true }) }),
      done: (d, x) => toast(d.existing ? "Already in your audio" : `Saved “${d.audio.name}” to your audio${x.license === "by" ? " (credit line kept with it)" : ""}`) } });
}

ADDONS["openverse-sounds"] = { libraries: [
  { kind: "audio", key: "openverse", order: 1, icon: "🎵", name: "Openverse", what: "Free music and sounds", box: openverseBox, wire: wireOpenverse },
] };
