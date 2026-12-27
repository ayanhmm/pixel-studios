// ------------------------------------------------------------ Video sites
// ---- Connections: every site as a small portrait card; click one to open it as a pop-up (details, limit, icon, watermark).
const PERIODS = { hour: "an hour", day: "a day", week: "a week", month: "a month" };
const siteIcon = (x, size = 40) => x?.icon ? `<img class="site-icon" src="${esc(x.icon)}" alt="" style="width:${size}px;height:${size}px">`
  : `<span class="site-icon letter" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.45)}px">${esc(([...(x?.name || "?")][0] || "?").toUpperCase())}</span>`;
const limitOf = (x) => x?.limit && Number(x.limit.count) > 0 ? x.limit : null;
const limitText = (x) => { const l = limitOf(x); return l ? `${x.used || 0} of ${l.count} ${l.per === "hour" ? "this hour" : l.per === "day" ? "today" : l.per === "week" ? "this week" : "this month"}` : "no limit set"; };
const atLimit = (x) => { const l = limitOf(x); return !!l && (x.used || 0) >= l.count; };
// Before making something on a website: at its limit it asks first (false: don't). openSite: its window, one per site.
const okAtLimit = (site) => !atLimit(site) || confirm(`${site.name}: ${limitText(site)}, which is its limit. Make another anyway?`);
// (code review 2026-12-08 #46) its tab gets no hold on the studio (no opener); tab: one opened at the click (tabNow), filled now
const openSite = (site, tab = tabNow("pixelstudios-" + site.id)) => tab.go(site.url);
function siteCard(x) {
  const l = limitOf(x), pct = l ? Math.min(100, (x.used || 0) / l.count * 100) : 0;
  return `<button type="button" class="site-tile ${atLimit(x) ? "full" : ""}" data-site-tile="${esc(x.id)}" data-tip="${esc(x.note || x.name)}">
    ${siteIcon(x, 44)}
    <span class="st-name">${esc(x.name)}</span>
    <span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span>${x.custom ? `<span class="badge">yours</span>` : ""}
    ${x.type === "api" ? `<span class="st-used ${x.last_test ? (x.last_test.ok ? "" : "err") : "muted"}">${x.last_test ? (x.last_test.ok ? `✓ answered in ${x.last_test.ms} ms` : "✕ didn't answer: open it to see") : "not tested yet"}</span>`
      : l ? `<span class="st-meter" aria-label="${esc(limitText(x))}"><i style="width:${pct}%"></i></span><span class="st-used">${esc(limitText(x))}</span>` : `<span class="st-used muted">no limit</span>`}
  </button>`;
}
// An open API's Test (its pop-up): asks its Test address and shows what came back, like a local model's Test.
function apiTestBox(x) {
  const t = x.last_test;
  return `<div class="api-test"><div class="sp-h"><b>Test</b>${help("Asks the API a small question (its Test address: a short search) to check it answers, how fast, and what it sends back. Nothing is saved but the result. Free APIs can be busy or change: if it fails, try again later, or check its address.")}
      <span class="grow"></span><button type="button" class="small api-test-go">▶ Test</button></div>
    <div class="muted" style="font-size:var(--size-small);margin-top:4px">Asks: <code>${esc(x.test || x.url)}</code>${x.test_body ? " (a POST)" : ""}</div>
    <div class="api-test-out" style="margin-top:6px">${t ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge ${t.ok ? "ready" : "error"}">${t.ok ? "works" : "problem"}</span>
        <span class="muted" style="font-size:var(--size-small)">${esc(fmtWhen(t.at))} · ${t.status ? `answered ${t.status}` : "no answer"} · ${t.ms} ms${t.bytes != null ? ` · ${t.bytes} bytes` : ""}${t.type ? ` · ${esc(t.type.split(";")[0])}` : ""}</span></div>
      ${t.error ? `<div class="err" style="font-size:var(--size-small);margin-top:4px">${esc(t.error)}</div>` : ""}
      ${t.preview ? `<pre class="api-test-pre">${esc(t.preview)}</pre>` : ""}` : `<span class="muted" style="font-size:var(--size-small)">Not tested yet.</span>`}</div></div>`;
}
// How much of its limit is used, in its pop-up: the words, the bar and the number between − and +.
function showSiteUse(root, x) {
  const l = limitOf(x), box = $(".sp-set", root);
  $(".sp-used", root).textContent = limitText(x);
  $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : l ? "" : "muted"}`;
  $(".sp-meter", root).hidden = !l; $(".sp-meter", root).classList.toggle("full", atLimit(x));
  $(".sp-meter i", root).style.width = `${l ? Math.min(100, (x.used || 0) / l.count * 100) : 0}%`;
  if (document.activeElement !== box) box.value = Number(x.used) || 0;
}
// An open site pop-up keeps its count of uses current (a download arrived, or an hour or day went by).
function liveSitePop() {
  const root = $("#modal[open] .site-pop"), x = root && siteOf(root.dataset.site);
  if (x) showSiteUse(root, x);
}
// Its limit: how much is used (with a bar), what was made since, and the most it lets you make.
function siteLimitBox(x) {
  const l = x.limit || { count: 0, per: "day" }, ld = x.limit_default || { count: 0, per: "day" }, since = { hour: "in the last hour", day: "today", week: "in the last 7 days", month: "this month" };
  return `<section class="sp-box" ${x.local ? "hidden" : ""}><div class="sp-h"><b>Limit</b>${help(`How many you can make on ${x.name} before stopping, so you know when to switch sites. Counted from what arrives from it (videos, captioned versions, pictures); − and + correct the count for things made outside the studio, or type the number. The default is an estimate from its free plan${ld.note ? ` (${ld.note})` : ""}; change it if you pay for more. Empty or 0 = no limit.`)}
        <span class="grow"></span><span class="sp-used"></span></div>
      <span class="st-meter sp-meter"><i></i></span>
      <div class="sp-fields"><div class="sp-f" data-nodirty><span>Made ${since[l.count ? l.per || "day" : "day"]}</span>
          <span class="sp-step"><button type="button" class="sp-minus" data-tip="One fewer" aria-label="One fewer">−</button><input type="number" class="sp-set" min="0" max="10000" step="1" aria-label="Made ${since[l.count ? l.per || "day" : "day"]}"><button type="button" class="sp-plus" data-tip="I made one elsewhere" aria-label="One more">+</button></span></div>
        <div class="sp-f"><span>The most you can make</span>
          <span class="row sp-most"><input type="number" class="sp-count" min="0" max="10000" step="1" value="${Number(l.count) || ""}" placeholder="No limit" aria-label="The most you can make"> a
            <select class="sp-per" aria-label="In how long">${Object.entries(PERIODS).map(([k, v]) => `<option value="${k}" ${k === (l.per || "day") ? "selected" : ""}>${v.replace(/^an? /, "")}</option>`).join("")}</select></span></div></div>
      <div class="row sp-keep"><button type="button" class="small sp-save" data-save disabled>Save limit</button>
        ${x.limit_own ? `<button type="button" class="ghost small sp-default" data-tip="Back to the default: ${esc(Number(ld.count) ? `${ld.count} ${PERIODS[ld.per]}` : "no limit")}">Use the default</button>` : ""}</div></section>`;
}
function siteModal(x) {
  const used = S.projects.filter((s) => s.site === x.id), l = x.limit || { count: 0, per: "day" };
  const marks = ["video", "clipping", "render"].includes(siteKind(x)), marked = (x.watermarks || []).length || (x.times || []).length || Object.values(x.watermarks_by_shape || {}).some((a) => a.length);
  const more = (icon, name, state, inside) => `<details class="sp-more"><summary>${folderPic(icon, "", 16)}<b>${name}</b><span class="grow"></span><span class="muted">${state}</span></summary><div class="sp-in">${inside}</div></details>`;
  modal(`<div class="site-pop" data-site="${esc(x.id)}">
    <header class="sp-top">
      ${x.local ? `<span class="sp-icon">${siteIcon(x, 64)}</span>` : `<label class="sp-icon" data-tip="Change its icon (a picture of yours)">${siteIcon(x, 64)}<input type="file" class="sp-icon-file" accept="image/*,.heic" hidden></label>`}
      <div class="grow"><h2>${esc(x.name)}</h2>
        <div class="row sp-tags"><span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span>${x.custom ? `<span class="badge">yours</span>` : ""}
          ${x.icon_own ? `<button type="button" class="ghost small sp-icon-reset" data-tip="Use its own logo again">↺ icon</button>` : ""}</div></div>
      ${x.local ? "" : `<a href="${safeHref(x.url)}" target="_blank" rel="noopener" class="sp-open">Open ↗</a>`}
    </header>
    ${x.note ? `<p class="muted sp-about">${esc(x.note)}</p>` : ""}
    ${x.local ? `<section class="sp-box muted sp-small">On this Mac. If its videos carry a mark (a logo, an intro or end card), set where and when below: new projects on it start with a crop that cuts the areas away, and the marked parts of each clip are trimmed, just as for a video site.</section>` : ""}
    ${x.type === "api" ? `<section class="sp-box">${apiTestBox(x)}</section>` : ""}
    ${siteLimitBox(x)}
    ${x.local ? "" : `<section class="sp-box">${usageNotesBox(x)}</section>`}
    ${marks ? more("watermark", "Its watermark", marked ? "marked" : "not marked", marksEditor(x)) : ""}
    ${x.local || x.type === "api" ? "" : more("filmstrip", "Projects and downloads", used.length ? "in use" : "not used yet", `${used.length ? `<div class="row sp-uses">${used.map((s) => `<a href="/${esc(s.id)}">${avatar(s, 20)}<span>${esc(s.name)}</span></a>`).join("")}</div>` : ""}
      <div class="muted sp-small">Downloads are recognised from ${x.match_domains.map(esc).join(", ")}</div>`)}
    <div class="row window-buttons">
      ${x.custom ? `<button type="button" class="ghost sp-edit">Edit</button>` : ""}
      ${marks ? `<button type="button" class="ghost sp-make">Make a project</button>` : ""}
      <button value="cancel" formnovalidate>Close</button></div></div>`, () => {}, { cls: "site-win" });
  const root = $("#modal-body"), page = addr(connPageOf(x));
  showSiteUse(root, x);
  usageNotesWire(root, x, (text) => call("POST", `sites/${encodeURIComponent(x.id)}/notes`, { usage_notes: text }));
  const lim = () => ({ count: Math.max(0, Math.round(Number($(".sp-count", root).value) || 0)), per: $(".sp-per", root).value });
  root.addEventListener("input", (e) => { if (e.target.closest(".sp-count, .sp-per")) $(".sp-save", root).disabled = false; });
  $(".sp-per", root).onchange = () => { $(".sp-save", root).disabled = false; };
  const was = x.limit_own ? { count: Number(l.count), per: l.per } : { reset: true };
  $(".sp-save", root).onclick = () => act(`Set the limit of “${x.name}” to ${lim().count || "none"}${lim().count ? " " + PERIODS[lim().per] : ""}`,
    () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, lim()), () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, was), page)
    .then(() => { $("#modal").close(); toast("Limit saved"); }).catch(() => {});
  $(".sp-default", root)?.addEventListener("click", () => act(`Set the limit of “${x.name}” back to the default`, () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, { reset: true }),
    () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, was), page).then(() => $("#modal").close()).catch(() => {}));
  const count = (body) => call("POST", `sites/${encodeURIComponent(x.id)}/usage`, body).then((d) => { x.used = d.used; showSiteUse(root, x); });
  $(".sp-minus", root).onclick = () => count({ add: -1 }).catch(() => {});
  $(".sp-plus", root).onclick = () => count({ add: 1 }).catch(() => {});
  const made = $(".sp-set", root);   // a number typed here is kept once you leave the box or press Enter
  made.onchange = () => {
    const n = Math.max(0, Math.round(Number(made.value) || 0)), was = Number(x.used) || 0;
    if (n === was) { made.value = was; return; }
    act(`Set how much of “${x.name}” is used to ${n}`, () => count({ set: n }), () => call("POST", `sites/${encodeURIComponent(x.id)}/usage`, { set: was })).then(() => toast(`${x.name}: ${limitText(x)}`)).catch(() => {});
  };
  made.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); e.stopPropagation(); made.blur(); } };
  onFiles($(".sp-icon-file", root), async ([f]) => {   // (a model on this Mac has no icon to change)
    if (!f) return;
    if (!await upload(`sites/${encodeURIComponent(x.id)}/icon`, f).then(() => true, () => false)) return;   // (code review 2026-12-08 #46) a failed upload says why (its error) and nothing else
    $("#modal").close(); toast(`New icon for ${x.name}`);
  });
  $(".sp-icon-reset", root)?.addEventListener("click", async () => { await call("DELETE", `sites/${encodeURIComponent(x.id)}/icon`).catch(() => null); $("#modal").close(); });
  $(".sp-edit", root)?.addEventListener("click", () => { $("#modal").close(); editSite(x); });
  root.addEventListener("click", async (e) => {   // an open API's ▶ Test (its box is drawn again with the result)
    const b = e.target.closest(".api-test-go");
    if (!b) return;
    b.disabled = true; b.textContent = "Testing…";
    const t = await call("POST", `sites/${x.id}/test`).catch(() => null);
    b.disabled = false; b.textContent = "▶ Test";
    if (!t) return;
    $(".api-test", root).outerHTML = apiTestBox({ ...x, last_test: t });
    toast(t.ok ? `${x.name} answered in ${t.ms} ms` : `${x.name}: ${t.error || "no answer"}`);
  });
  $(".sp-make", root)?.addEventListener("click", () => { $("#modal").close(); editProject(null, x.id); });
  const ed = $(".mark-ed", root);
  if (ed) wireMarks(ed);
}

