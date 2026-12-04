// Publishing (the publishing add-on's pages): the dashboards, accounts, uploading, scheduling and stats, and the posting
// places on a video, a project and in Edit project. What differs between platforms is in each one's own page part
// (user-accessible-dashboards/<platform>/page/, ADDONS["publishing-<platform>"]). The studio's page calls both through
// publishing() and platformPage(); its accounts, posting history, pop-ups, cards and helpers are the studio's.
const whenText = (iso) => { const d = new Date(iso); return isNaN(d) ? iso : d.toLocaleString([], { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }); };
const platformsHere = () => PLATFORMS().filter(platformPage);
function selectedAccount(pl) {   // the account a dashboard shows (remembered)
  const want = prefs["dashacc" + pl];
  return accountOf(pl, want) ? want : accountsOf(pl)[0]?.id || "";
}
function accDot(a) {
  const c = a.problem ? "var(--bad)" : a.expires_soon ? "var(--warn)" : a.connected ? "var(--ok)" : "var(--muted)";
  return `<span class="dot" style="display:inline-block;background:${c}" title="${a.problem ? "needs reconnecting" : a.expires_soon ? "token expires soon" : a.connected ? "connected" : "not connected"}"></span>`;
}
function openDash(pl, acc, focusReel) {
  if (acc) prefs["dashacc" + pl] = acc;
  if (focusReel) prefs["dash" + pl + "focus"] = focusReel;
  savePrefs();
  go("dash-" + pl);
}

// ------------------------------------------------------------ the left menu's Dashboards
function dashMeta(p) {
  const accs = accountsOf(p);
  const ready = S.reels.reduce((n, r) => n + recsOf(r, p).filter(([, x]) => ["ready", "failed"].includes(x.state)).length, 0);
  const posted = S.reels.reduce((n, r) => n + recsOf(r, p).filter(([, x]) => x.state === "posted").length, 0);
  const word = platformPage(p).noun;
  if (!accs.length) return `no ${word}s yet`;
  const count = `${accs.length} ${word}${accs.length === 1 ? "" : "s"}`;
  if (accs.some((a) => a.problem)) return `⚠ reconnect needed · ${count} · ${ready} to post`;
  if (accs.some((a) => a.expires_soon)) return `⚠ token expires soon · ${count}`;
  return `${count} · ${ready} to post · ${posted} posted`;
}
function toPostText() {
  const n = platformsHere().reduce((k, p) => k + S.reels.reduce((m, r) => m + recsOf(r, p).filter(([, x]) => ["ready", "failed"].includes(x.state)).length, 0), 0);
  return n ? `${n} to post` : "";
}

// ------------------------------------------------------------ Dashboards: one per platform, an account menu at the top
const DASH_SORTS = {
  newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  posted: ["Recently posted", (a, b) => (b._x.posted_at || "").localeCompare(a._x.posted_at || "")],
  views: ["Most views", (a, b) => (b._x.stats?.views ?? -1) - (a._x.stats?.views ?? -1)],
  likes: ["Most likes", (a, b) => (b._x.stats?.likes ?? -1) - (a._x.stats?.likes ?? -1)],
  comments: ["Most comments", (a, b) => (b._x.stats?.comments ?? -1) - (a._x.stats?.comments ?? -1)],
  title: ["Title A–Z", (a, b) => a.title.localeCompare(b.title)],
};
const DASH_FILTERS = {
  todo: ["To post", (r) => ["ready", "failed"].includes(r._x.state)], posted: ["Posted", (r) => r._x.state === "posted"],
  uploading: ["Uploading", (r) => r._x.state === "uploading"], failed: ["Failed", (r) => r._x.state === "failed"],
  notready: ["Not built yet", (r) => r._x.state === "not ready"], unsuitable: ["Not suitable", (r) => r._x.state === "not suitable"],
  all: ["All", () => true],
};

function accountMenu(pl, acc) {
  const P = platformPage(pl);
  return `<div class="acct-menu" role="tablist" aria-label="${PLAT[pl].name} accounts">
    ${accountsOf(pl).map((x) => `<button class="acct-tab ${x.id === acc ? "on" : ""}" role="tab" data-acct="${esc(x.id)}" title="${esc(x.handle || x.label)}">
      ${accDot(x)} ${esc(x.label)}</button>`).join("")}
    <button class="acct-tab add" id="acct-add">＋ Add ${P.noun}</button>
    ${P.menuButtons?.() || ""}
  </div>`;
}

function renderDash(pl) {
  const P = platformPage(pl), name = PLAT[pl].name;
  const acc = selectedAccount(pl), a = accountOf(pl, acc);
  const head = `<div class="card dash-head">
      <div class="row between"><h2 class="row" style="gap:8px">${platformIcon(pl, 24)} ${name}</h2>
        ${a ? `<button class="ghost small" id="d-refresh">Refresh stats</button>` : ""}</div>
      ${accountMenu(pl, acc)}
    </div>`;
  if (!a) {
    $("#main").innerHTML = head + `<div class="card"><h3>No ${name} ${P.noun}s yet</h3>
      <div class="muted" style="margin-top:6px">Add as many as you like. Each project then chooses which of them its videos go to (Edit project → Publish to).</div>
      ${P.emptyNote?.() || ""}
      <div class="row" style="margin-top:12px"><button id="acct-add2">＋ Add ${P.one}</button></div></div>`;
    wireDashMenu(pl);
    $("#acct-add2").onclick = () => P.add();
    return;
  }
  const list = S.reels.filter((r) => (r.publish[pl] || {})[acc]).map((r) => ({ ...r, _x: r.publish[pl][acc] }));
  const posted = list.filter((r) => r._x.state === "posted");
  const totals = P.stats.map(([k, l]) => [l, posted.reduce((n, r) => n + (Number(r._x.stats?.[k]) || 0), 0)]);
  const key = "dash" + pl, c = cardControls(key, DASH_SORTS, DASH_FILTERS, list, titleAndProject, projectPick(key), { keep: inProject(key), placeholder: "Search titles…" });
  const pg = pageOf(key, c.list, prefs[key + "focus"]), bar = pageBar(key, pg, c.list.length);
  const linkedProjects = S.projects.filter((p) => (p.accounts?.[pl] || []).includes(acc));
  $("#main").innerHTML = head + `
    <div class="card">
      <div class="row" style="gap:18px">
        ${totals.map(([l, v]) => `<div><div style="font-size:20px;font-weight:600">${num(v)}</div><div class="muted" style="font-size:12px">total ${l.toLowerCase()}</div></div>`).join("")}
        <div><div style="font-size:20px;font-weight:600">${posted.length}</div><div class="muted" style="font-size:12px">posted</div></div>
      </div>
    </div>
    ${accountCard(pl, a, linkedProjects)}
    <div class="muted" style="font-size:12px;margin:-4px 0 12px">${P.note}</div>
    ${linkedProjects.length ? c.html : ""}
    ${!linkedProjects.length && !list.length ? `<div class="empty">No project publishes to ${esc(a.label)} yet. Tick it under <b>Publish to</b> in a project (Edit project), or use the boxes above.</div>`
      : pg.items.length ? `<div data-pg-anchor="${esc(key)}">${bar}${pg.items.map((r) => dashRow(pl, acc, r)).join("")}${bar}</div>` : `<div class="empty">Nothing here.</div>`}`;
  if (linkedProjects.length) c.wire(() => { delete PG[key]; render(); });   // a new filter, search or order starts at page 1
  wirePageBars($("#main"), () => render());
  wireDashMenu(pl);
  wireAccountCard(pl, a);
  $("#d-refresh").onclick = async (e) => {
    e.target.disabled = true; e.target.textContent = "Fetching…";
    const res = await call("POST", `publish/${pl}/${acc}/stats`).catch(() => null);
    if (res) toast(`Stats updated for ${res.updated}`);
    else if (e.target.isConnected) { e.target.disabled = false; e.target.textContent = "Refresh stats"; }   // (code review 2026-12-02 #34) it failed: try again
  };
  $$("[data-row]").forEach((row) => wireDashRow(pl, acc, reelOf(row.dataset.row), row));
  const focus = prefs["dash" + pl + "focus"];
  if (focus) { prefs["dash" + pl + "focus"] = ""; savePrefs(); $(`[data-row="${focus}"]`)?.scrollIntoView({ block: "center" }); }
}

function wireDashMenu(pl) {
  const P = platformPage(pl);
  $$("[data-acct]").forEach((b) => b.onclick = () => { prefs["dashacc" + pl] = b.dataset.acct; savePrefs(); render(); });
  $("#acct-add").onclick = () => P.add();
  P.wireMenu?.();
}

function connBadge(a) {
  if (a.problem) return `<span class="badge error">needs reconnecting</span>`;
  if (a.connected && a.expires_soon) return `<span class="badge waiting">expires soon</span>`;
  return a.connected ? `<span class="badge ready">connected${a.handle ? " · " + esc(a.handle) : ""}</span>` : `<span class="badge">not connected</span>`;
}

function connProblem(pl, a) {
  if (a.problem) return `<div class="alert bad" style="margin:10px 0 0">
      <b>${esc(a.label)}: sign-in expired.</b> ${esc(a.problem.message)}
      <div class="muted" style="font-size:11px;margin-top:4px">Noticed ${esc(fmtDate(a.problem.at))}. ${esc(a.problem.detail || "")}</div></div>`;
  return platformPage(pl).warning?.(a) || "";
}

function accountCard(pl, a, linkedProjects) {
  const P = platformPage(pl);
  const projectBoxes = S.projects.length ? `<div class="row" style="gap:6px;margin-top:6px">${S.projects.map((p) => `<label class="check proj-link" style="margin:0">
      <input type="checkbox" data-proj-link="${esc(p.id)}" ${(p.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${avatar(p, 16)} ${esc(p.name)}</label>`).join("")}</div>`
    : `<div class="muted" style="font-size:12px">No projects yet.</div>`;
  return `<div class="card" id="conn">
    <div class="row between"><h3 class="row" style="gap:8px">${accDot(a)} ${esc(a.label)}</h3>${connBadge(a)}</div>
    ${connProblem(pl, a)}
    <label>Projects that publish here</label>${projectBoxes}
    <details><summary class="muted" style="cursor:pointer;margin-top:10px">${P.cardSummary}</summary>
      <label>Name in the studio (optional)</label><input id="acc-name" value="${esc(a.name)}" placeholder="${esc(a.handle || "")}">
      ${P.cardFields(a)}
      <div class="row" style="margin-top:10px">
        <button id="acc-save">${P.saveLabel}</button>
        ${P.cardButtons?.() || ""}
        ${a.connected ? `<button class="ghost" id="acc-test">Test</button>` : ""}
        <span class="grow"></span><button class="danger" id="acc-remove">Remove ${P.noun}</button>
      </div>
    </details></div>`;
}

const projectLinks = (p) => Object.fromEntries(PLATFORMS().map((pl) => [pl, [...(p.accounts?.[pl] || [])]]));
function wireAccountCard(pl, a) {
  const P = platformPage(pl), base = `accounts/${pl}/${a.id}`;
  $$("[data-proj-link]").forEach((cb) => cb.onchange = async () => {
    const p = projectOf(cb.dataset.projLink);
    const links = projectLinks(p);
    links[pl] = cb.checked ? [...links[pl].filter((x) => x !== a.id), a.id] : links[pl].filter((x) => x !== a.id);
    await editStep(`${p.name} ${cb.checked ? "now publishes to" : "no longer publishes to"} ${a.label}`, "projects", { id: p.id, accounts: links },
      { id: p.id, accounts: projectLinks(p) })
      .then(() => toast(`${p.name} ${cb.checked ? "now publishes to" : "no longer publishes to"} ${a.label}`)).catch(() => {});
  });
  $("#acc-save").onclick = async () => {
    const body = { name: $("#acc-name").value };
    P.saveBody?.(body);
    const r = await call("POST", base, body).catch(() => null);
    if (r) toast(r.username ? `Connected as @${r.username}` : "Saved");
  };
  P.wireCard?.(base);
  $("#acc-test")?.addEventListener("click", () => call("POST", `${base}/test`).then(() => toast(`${a.label}: sign-in works`)).catch(() => {}));
  $("#acc-remove").onclick = async () => {
    if (!confirm(`Remove ${a.label} from the studio? ${P.removeNote} Projects stop publishing to it; videos already posted stay posted.`)) return;
    await call("DELETE", base).then(() => { prefs["dashacc" + pl] = ""; savePrefs(); toast("Removed"); }).catch(() => {});
  };
}

function statsLine(pl, x) {
  if (x.state !== "posted") return "";
  const st = x.stats || {}, P = platformPage(pl);
  if (!st.fetched) return `<div class="muted" style="font-size:12px;margin-top:6px">No stats yet: press <b>Stats</b>.</div>`;
  const cells = P.stats.map(([k, l]) => `<div><b>${num(st[k])}</b> <span class="muted">${l}</span></div>`).join("");
  const more = P.statsMore?.(st) || {};
  return `<div class="row" style="gap:14px;font-size:12px;margin-top:6px">${cells}${more.cell || ""}</div>
    <div class="muted" style="font-size:11px;margin-top:2px">Updated ${esc(fmtDate(st.fetched))}${more.info || ""}</div>
    ${more.below || ""}`;
}

function detailsEditor(pl, r) {
  const d = reelFull(r.id, openDetails.has(pl + r._x.account + r.id))?.publish?.[pl]?.[r._x.account]?.details;
  if (!d) return `<div class="muted" style="font-size:12px;margin-top:6px">Loading…</div>`;
  return platformPage(pl).editor(d);
}

function dashRow(pl, acc, r) {
  const x = r._x, p = reelProject(r), a = accountOf(pl, acc), P = platformPage(pl), name = PLAT[pl].name;
  const ready = r.clips.filter((c) => c.status === "ready").length;
  const key = pl + acc + r.id;
  const canEdit = x.state !== "posted" && x.state !== "uploading";
  return `<div class="card gen" data-row="${esc(r.id)}">${thumb(r)}
    <div class="grow">
      <div class="row between"><h3>${esc(r.title)}</h3>
        <span class="row">${r.phase === "ready" ? P.badge?.(r) || "" : ""}${stateBadge(x.state, x.state === "uploading" ? x.status : x.state)}</span></div>
      <div class="muted" style="font-size:12px;margin-top:2px">${avatar(p, 16)}
        ${esc(p?.name || "?")} · ${esc(FORMATS[r.final_format || r.format])}${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}${x.posted_at ? ` · posted ${esc(fmtDate(x.posted_at))}` : ""}</div>
      ${x.why_not ? `<div class="muted" style="font-size:12px;margin-top:4px">${esc(x.why_not)}</div>` : ""}
      ${x.state === "posted" ? "" : noMarkNote(r)}
      ${x.state === "not ready" ? `<div class="muted" style="font-size:12px;margin-top:4px">${r.phase === "script" ? "Still a script." : r.no_watermark && installed("watermarks") ? "Rebuild it first." : r.final_stale ? "Clips changed since the last build." : `${ready} of ${r.clips.length} clips ready; not built yet.`}</div>` : ""}
      ${x.state === "not linked" ? `<div class="muted" style="font-size:12px;margin-top:4px">Its project no longer publishes to ${esc(a?.label || "this account")}.</div>` : ""}
      ${x.error && x.state !== "posted" ? `<div class="err">${esc(x.error)}</div>` : ""}
      ${a?.problem && ["ready", "failed"].includes(x.state) ? `<div class="err">${esc(a.label)} needs reconnecting before this can be uploaded. <a href="#" class="d-reconnect">Reconnect</a></div>` : ""}
      ${x.schedule && x.state === "scheduled" ? `<div class="sched-line">⏰ Scheduled for <b>${esc(whenText(x.schedule.at))}</b>. Pixel Studios posts it then, so keep it running (a post more than 15 minutes late is never sent).
        ${r.phase !== "ready" ? `<span class="err">Build it before then, or it won't go out.</span>` : ""} <a href="#" class="d-unsched">Cancel</a></div>` : ""}
      ${P.scheduleLine?.(x) || ""}
      ${x.thumbnail_error ? `<div class="muted" style="font-size:12px">${esc(x.thumbnail_error)}</div>` : ""}
      ${statsLine(pl, x)}
      ${canEdit && x.state !== "not linked" ? `<details class="d-box" ${openDetails.has(key) ? "open" : ""}><summary style="cursor:pointer;font-size:12px;margin-top:8px">Edit ${P.editLabel} for this ${P.noun}</summary>
        ${detailsEditor(pl, r)}<button class="ghost small d-reset" style="margin-top:8px">Reset to the project's template</button></details>` : ""}
      <div class="row" style="margin-top:8px">
        ${["ready", "failed"].includes(x.state) ? `<button class="small d-upload">${x.state === "failed" ? "Try again" : `Upload to ${esc(a?.label || name)}`}</button>` : ""}
        ${["ready", "failed", "not ready"].includes(x.state) && r.phase !== "script" ? `<button class="ghost small d-sched">⏰ Schedule…</button>` : ""}
        ${x.state === "not ready" && r.phase !== "script" && ready ? `<button class="ghost small d-build">Build</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-stats">Stats</button>` : ""}
        ${x.permalink || x.url ? `<a href="${safeHref(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:12px">View on ${name} ↗</a>` : ""}
        <button class="ghost small d-open">Open video</button>
        ${["ready", "failed", "not ready", "not suitable"].includes(x.state) ? `<button class="ghost small d-mark" data-tip="Posted it there yourself? Mark it as posted">Mark as posted</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-forget" title="If you deleted it on ${name}, or it was marked by mistake">${x.manual ? "Mark as not posted" : "Deleted there? Allow posting again"}</button>` : ""}
      </div>
      <div class="sched-form" hidden>
        <label class="b-range">Post on <input type="datetime-local" class="s-at"></label>
        ${P.scheduleChoice(r)}
        <span class="row" style="gap:6px"><button type="button" class="small s-go">Schedule</button><button type="button" class="ghost small s-cancel">Cancel</button></span>
      </div>
    </div></div>`;
}

function wireDashRow(pl, acc, r, row) {
  const base = `reels/${r.id}/publish/${pl}/${acc}`, x0 = r._x;
  const a = accountOf(pl, acc), P = platformPage(pl), name = PLAT[pl].name;
  $(".d-open", row).onclick = () => go(r.project_id, r.id);
  $(".d-reconnect", row)?.addEventListener("click", (e) => { e.preventDefault(); reconnect(pl, acc); });
  $(".d-build", row)?.addEventListener("click", () => call("POST", `reels/${r.id}/build`).then(() => toast("Built")).catch(() => {}));
  $(".d-stats", row)?.addEventListener("click", () => call("POST", `${base}/stats`).then(() => toast("Stats updated")).catch(() => {}));
  $(".d-forget", row)?.addEventListener("click", () => confirm(`Only do this if the post is gone from ${a?.label || name} (or was marked by mistake). Forget it here so it can be posted again?`) && call("POST", `${base}/forget`));
  $(".d-mark", row)?.addEventListener("click", () => markPosted(r, pl, acc, true));
  const box = $(".d-box", row);
  box?.addEventListener("toggle", () => {
    if (box.open) { openDetails.add(pl + acc + r.id); if (!REELS_FULL.has(r.id)) loadFull("reels", r.id, REELS_FULL); }
    else openDetails.delete(pl + acc + r.id);
  });
  $$(".d-field", row).forEach((f) => f.onchange = () => edit(base, { [f.dataset.k]: f.type === "checkbox" ? f.checked : f.value }));
  $(".d-reset", row)?.addEventListener("click", () => edit(base, { reset: true }));
  $(".d-sched", row)?.addEventListener("click", () => {
    const f = $(".sched-form", row);
    f.hidden = !f.hidden;
    const d = new Date(Date.now() + 60 * 60 * 1000); d.setMinutes(0, 0, 0); d.setHours(d.getHours() + 1);
    const local = new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
    if (!$(".s-at", f).value) $(".s-at", f).value = local;
  });
  $(".s-cancel", row)?.addEventListener("click", () => { $(".sched-form", row).hidden = true; });
  $(".s-go", row)?.addEventListener("click", async () => {
    const v = $(".s-at", row).value;
    if (!v) return toast("Pick a day and time.");
    const at = new Date(v).toISOString(), mode = $(`input[name="s-mode-${CSS.escape(r.id)}"]:checked`, row)?.value || "studio";
    const ask = [r.no_watermark && `⚠ ${r.no_watermark}`, P.scheduleAsk?.(r, a, at, mode)].filter(Boolean).join("\n\n");
    if (ask && !confirm(ask)) return;
    await act(`Scheduled “${short(r.title)}” for ${a?.label || name} on ${whenText(at)}`, () => call("POST", `${base}/schedule`, { at, mode }),
      () => call("POST", `${base}/schedule`, { cancel: true }), pagePath())
      .then(() => toast(P.scheduledSay?.(mode) || `Scheduled for ${whenText(at)}`)).catch(() => {});
  });
  $(".d-unsched", row)?.addEventListener("click", (e) => { e.preventDefault();
    const was = x0.schedule;
    act(`Cancelled the schedule of “${short(r.title)}”`, () => call("POST", `${base}/schedule`, { cancel: true }), () => call("POST", `${base}/schedule`, { at: was.at, mode: was.mode }), pagePath()).catch(() => {});
  });
  $(".d-upload", row)?.addEventListener("click", async () => {
    if (!confirm(`${r.no_watermark ? `⚠ ${r.no_watermark}\n\n` : ""}Upload "${r.title}" to ${a?.label || name} now (${P.uploadWhat(r, r._x.details)})?`)) return;
    await call("POST", `${base}/upload`).then(() => toast("Uploading…")).catch(() => {});
  });
}

// ------------------------------------------------------------ sign-ins: alerts, reconnecting, checking
function reconnect(pl, acc) {
  openDash(pl, acc);
  setTimeout(() => {
    $("#conn details")?.setAttribute("open", "");
    $("#conn")?.scrollIntoView({ block: "center" });
    $(platformPage(pl)?.focus)?.focus();
  }, 150);
}

async function checkConnections() {
  toast("Checking your sign-ins…");
  const r = await call("POST", "connections/check").catch(() => null);
  if (!r) return;
  const words = Object.entries(r.result).filter(([, v]) => v !== "not connected")
    .map(([id, v]) => `${accLabel(PLATFORMS().find((pl) => accountOf(pl, id)) || "", id)}: ${v}`);
  toast(words.length ? words.join(" · ") : "Nothing is connected yet.");
}

function signInAlerts() {
  return platformsHere().flatMap((pl) => accountsOf(pl).flatMap((c) => {
    const on = { reconnect: () => reconnect(pl, c.id), check: checkConnections };
    if (c.problem) return [{ cls: "bad", key: `${c.id}:${c.problem.at}`, on,
      html: `<b>${PLAT[pl].name} · ${esc(c.label)} needs reconnecting.</b> ${esc(c.problem.message)}`, actions: [["Reconnect", "reconnect"], ["Check again", "check"]] }];
    const soon = platformPage(pl).alert?.(c);   // (Instagram: the token expires soon)
    return soon ? [{ ...soon, on }] : [];
  }));
}

// ------------------------------------------------------------ the posting places on a video and a project
// A video's Publish tab: one platform's accounts.
function videoRows(r, pl) {
  const recs = recsOf(r, pl), P = platformPage(pl);
  if (!recs.length) return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <span class="muted" style="font-size:12px">${PLAT[pl].name}: this project isn't linked to any ${P.noun} (Edit project → Publish to).</span></div>`;
  return recs.map(([acc, x]) => postRow(r, pl, acc, x, `${P.badge?.(r) || ""}
      <button class="ghost small" data-dash="${pl}" data-acc="${esc(acc)}">Open in dashboard</button>`,
    x.why_not ? `<div class="muted" style="font-size:12px">${esc(x.why_not)}</div>` : "")).join("");
}
function wireVideo(r) {
  $$("[data-dash]").forEach((b) => b.onclick = () => { prefs["dash" + b.dataset.dash + "filter"] = "all"; openDash(b.dataset.dash, b.dataset.acc, r.id); });
}
// A project page's "Publishes to".
const projectAccounts = (p) => `<div class="row" style="gap:6px">${platformsHere().flatMap((pl) => (p.accounts?.[pl] || []).filter((id) => accountOf(pl, id)).map((id) =>
    `<button class="ghost small" data-pdash="${pl}" data-acc="${esc(id)}">${platformIcon(pl, 14)} ${esc(accLabel(pl, id))}</button>`)).join("")
    || `<span class="muted">No accounts yet: choose them in <b>Edit project → Publish to</b>.</span>`}</div>`;
function wireProject() { $$("[data-pdash]").forEach((b) => b.onclick = () => openDash(b.dataset.pdash, b.dataset.acc)); }

// Edit project → Publish to: the accounts this project's videos may go to.
function accountPicks(st) {
  return `<div class="muted" style="font-size:12px">This project's videos can be uploaded only to the accounts ticked here.</div>
    ${PLATFORMS().map((pl) => `<div class="row" style="gap:6px;margin-top:6px">${platformIcon(pl, 16)} <b style="width:70px">${PLAT[pl].name}</b>
      ${!platformPage(pl) ? `<span class="muted" style="font-size:12px">${pubThere(pl) ? "Loading…" : NO_PUBLISH}</span>`
        : accountsOf(pl).length ? accountsOf(pl).map((a) => `<label class="check proj-link" style="margin:0"><input type="checkbox" name="acc_${pl}" value="${esc(a.id)}"
        ${(st.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${esc(a.label)}</label>`).join("")
        : `<span class="muted" style="font-size:12px">No ${platformPage(pl).noun}s yet (Dashboards → ${PLAT[pl].name} → Add)</span>`}</div>`).join("")}`;
}
// Saving Edit project: the ticked accounts; a platform whose boxes aren't shown keeps the ones it had.
function collectAccounts(body, fd, st) {
  body.accounts = Object.fromEntries(PLATFORMS().map((pl) => [pl, platformPage(pl) ? fd.getAll("acc_" + pl) : (st.accounts?.[pl] || []).filter((id) => accountOf(pl, id))]));
  PLATFORMS().forEach((pl) => delete body["acc_" + pl]);
}

ADDONS["publishing"] = {
  dashboard: renderDash, meta: dashMeta, toPost: toPostText, alerts: signInAlerts,
  videoRows, wireVideo, projectAccounts, wireProject, accountPicks, collectAccounts,
};
renderAlerts();   // sign-ins that need attention (the page may not be drawn again until something changes)
