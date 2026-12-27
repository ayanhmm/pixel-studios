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
  return `<div class="sp-sec api-test"><div class="row" style="gap:6px"><b>Test</b>${help("Asks the API a small question (its Test address: a short search) to check it answers, how fast, and what it sends back. Nothing is saved but the result. Free APIs can be busy or change: if it fails, try again later, or check its address.")}
      <span class="grow"></span><button type="button" class="small api-test-go">▶ Test</button></div>
    <div class="muted" style="font-size:var(--size-small);margin-top:4px">Asks: <code>${esc(x.test || x.url)}</code>${x.test_body ? " (a POST)" : ""}</div>
    <div class="api-test-out" style="margin-top:6px">${t ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge ${t.ok ? "ready" : "error"}">${t.ok ? "works" : "problem"}</span>
        <span class="muted" style="font-size:var(--size-small)">${esc(fmtWhen(t.at))} · ${t.status ? `answered ${t.status}` : "no answer"} · ${t.ms} ms${t.bytes != null ? ` · ${t.bytes} bytes` : ""}${t.type ? ` · ${esc(t.type.split(";")[0])}` : ""}</span></div>
      ${t.error ? `<div class="err" style="font-size:var(--size-small);margin-top:4px">${esc(t.error)}</div>` : ""}
      ${t.preview ? `<pre class="api-test-pre">${esc(t.preview)}</pre>` : ""}` : `<span class="muted" style="font-size:var(--size-small)">Not tested yet.</span>`}</div></div>`;
}
// An open site pop-up keeps its count of uses current (a download arrived, or an hour or day went by).
function liveSitePop() {
  const root = $("#modal[open] .site-pop");
  const x = root && siteOf(root.dataset.site);
  if (!x) return;
  $(".sp-used", root).textContent = limitText(x);
  $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`;
  const box = $(".sp-set", root);
  if (box && document.activeElement !== box) box.value = Number(x.used) || 0;
}
function siteModal(x) {
  const used = S.projects.filter((s) => s.site === x.id), l = x.limit || { count: 0, per: "day" }, ld = x.limit_default || { count: 0, per: "day" };
  const marks = ["video", "clipping", "render"].includes(siteKind(x));
  modal(`<div class="site-pop" data-site="${esc(x.id)}">
    <div class="row" style="gap:14px;align-items:center">
      ${x.local ? `<span class="sp-icon">${siteIcon(x, 64)}</span>` : `<label class="sp-icon" data-tip="Change its icon (a picture of yours)">${siteIcon(x, 64)}<input type="file" class="sp-icon-file" accept="image/*,.heic" hidden></label>`}
      <div class="grow"><h2 style="margin:0">${esc(x.name)}</h2>
        <div class="row" style="gap:6px;margin-top:4px"><span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span>${x.custom ? `<span class="badge">yours</span>` : ""}
          ${x.icon_own ? `<button type="button" class="ghost small sp-icon-reset" data-tip="Use its own logo again">↺ icon</button>` : ""}</div></div>
      ${x.local ? "" : `<a href="${safeHref(x.url)}" target="_blank" rel="noopener" class="ghost-btn small">Open ↗</a>`}
    </div>
    ${x.note ? `<p class="muted" style="margin:10px 0 0">${esc(x.note)}</p>` : ""}
    ${x.type === "api" ? apiTestBox(x) : ""}
    ${x.local ? `<div class="sp-sec muted" style="font-size:var(--size-small)">🖥 On this Mac. If its videos carry a mark (a logo, an intro or end card), set where and when below: new projects on it start with a crop that cuts the areas away, and the marked parts of each clip are trimmed, just as for a video site.</div>` : ""}
    ${x.local ? "" : `<div class="sp-sec">${usageNotesBox(x)}</div>`}
    <div class="sp-sec" ${x.local ? "hidden" : ""}><div class="row" style="gap:6px"><b>Limit</b>${help(`How many you can make on ${x.name} before stopping, so you know when to switch sites. Counted from what arrives from it (videos, captioned versions, pictures); − / + correct the count for things made outside the studio. The default is an estimate from its free plan${ld.note ? ` (${ld.note})` : ""}; change it if you pay for more. 0 = no limit.`)}</div>
      <div class="row" style="gap:8px;margin-top:6px"><input type="number" class="sp-count" min="0" max="10000" step="1" value="${Number(l.count) || 0}" style="width:80px"> per
        <select class="sp-per" style="width:auto">${Object.entries(PERIODS).map(([k, v]) => `<option value="${k}" ${k === (l.per || "day") ? "selected" : ""}>${v.replace(/^an? /, "")}</option>`).join("")}</select>
        <button type="button" class="small sp-save" data-save disabled>Save</button>
        ${x.limit_own ? `<button type="button" class="ghost small sp-default" data-tip="Back to the default: ${esc(Number(ld.count) ? `${ld.count} ${PERIODS[ld.per]}` : "no limit")}">Use the default</button>` : ""}</div>
      <div class="row" style="gap:8px;margin-top:6px"><span class="sp-used ${atLimit(x) ? "err" : "muted"}" style="font-size:var(--size-note)">${esc(limitText(x))}</span>
        <button type="button" class="ghost small icon-only sp-minus" data-tip="One fewer" aria-label="One fewer">−</button><button type="button" class="ghost small icon-only sp-plus" data-tip="I made one elsewhere" aria-label="One more">+</button></div>
      <div class="row" style="gap:8px;margin-top:6px" data-nodirty><label class="b-range">Already used ${({ hour: "in the last hour", day: "today", week: "in the last 7 days", month: "this month" })[l.count ? l.per || "day" : "day"]}
        <input type="number" class="sp-set" min="0" max="10000" step="1" value="${Number(x.used) || 0}" style="width:70px"></label>
        <button type="button" class="ghost small sp-setgo" data-tip="Count this many as used, for uses the studio didn't see (made on another device, or before you started)">Set</button></div></div>
    <div class="sp-sec muted" style="font-size:var(--size-small)" ${x.local || x.type === "api" ? "hidden" : ""}>Downloads recognised from: ${x.match_domains.map(esc).join(", ")}${used.length ? `<br>Used by: ${used.map((s) => `<a href="/${esc(s.id)}">${esc(s.name)}</a>`).join(", ")}` : ""}</div>
    ${marks ? `<div class="sp-sec">${marksEditor(x)}</div>` : ""}
    <div class="row window-buttons">
      ${x.custom ? `<button type="button" class="ghost sp-edit">Edit</button>` : ""}
      ${marks ? `<button type="button" class="ghost sp-make">Make a project</button>` : ""}
      <button value="cancel" formnovalidate>Close</button></div></div>`, () => {});
  const root = $("#modal-body"), page = addr(connPageOf(x));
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
  const usage = (add) => quietCall("POST", `sites/${encodeURIComponent(x.id)}/usage`, { add }).then((d) => {
    x.used = d.used; $(".sp-set", root).value = d.used; $(".sp-used", root).textContent = limitText(x); $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`; refresh(true);
  }).catch(() => {});
  $(".sp-minus", root).onclick = () => usage(-1);
  $(".sp-setgo", root).onclick = () => {
    const n = Math.max(0, Math.round(Number($(".sp-set", root).value) || 0)), was = Number(x.used) || 0;
    act(`Set how much of “${x.name}” is used to ${n}`, () => quietCall("POST", `sites/${encodeURIComponent(x.id)}/usage`, { set: n }).then((d) => {
      x.used = d.used; $(".sp-used", root).textContent = limitText(x); $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`; refresh(true);
    }), () => call("POST", `sites/${encodeURIComponent(x.id)}/usage`, { set: was })).then(() => toast(`${x.name}: ${limitText(x)}`)).catch(() => {});
  };
  $(".sp-plus", root).onclick = () => usage(1);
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

