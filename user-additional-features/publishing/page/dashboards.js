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
  newest: [sortName("newest"), (a, b) => (b.created || "").localeCompare(a.created || "")],
  posted: ["Recently posted", (a, b) => (b._x.posted_at || "").localeCompare(a._x.posted_at || "")],
  views: ["Most views", (a, b) => (b._x.stats?.views ?? -1) - (a._x.stats?.views ?? -1)],
  likes: ["Most likes", (a, b) => (b._x.stats?.likes ?? -1) - (a._x.stats?.likes ?? -1)],
  comments: ["Most comments", (a, b) => (b._x.stats?.comments ?? -1) - (a._x.stats?.comments ?? -1)],
  title: [sortName("title"), (a, b) => a.title.localeCompare(b.title)],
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
  const key = "dash" + pl, c = cardControls(key, DASH_SORTS, DASH_FILTERS, list, titleAndProject, projectPick(key), { keep: inProject(key), placeholder: "Search titles…", filterLabel: "Status" });
  const pg = pageOf(key, c.list, prefs[key + "focus"]), bar = pageBar(key, pg, c.list.length);
  const linkedProjects = S.projects.filter((p) => (p.accounts?.[pl] || []).includes(acc));
  $("#main").innerHTML = head + `
    <div class="card">
      <div class="row" style="gap:18px">
        ${totals.map(([l, v]) => `<div><div style="font-size:var(--size-big);font-weight:600">${num(v)}</div><div class="muted" style="font-size:var(--size-small)">total ${l.toLowerCase()}</div></div>`).join("")}
        <div><div style="font-size:var(--size-big);font-weight:600">${posted.length}</div><div class="muted" style="font-size:var(--size-small)">posted</div></div>
      </div>
    </div>
    ${accountCard(pl, a, linkedProjects)}
    <div class="muted" style="font-size:var(--size-small);margin:-4px 0 12px">${P.note}</div>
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
      <div class="muted" style="font-size:var(--size-tiny);margin-top:4px">Noticed ${esc(fmtDate(a.problem.at))}. ${esc(a.problem.detail || "")}</div></div>`;
  return platformPage(pl).warning?.(a) || "";
}

function accountCard(pl, a, linkedProjects) {
  const P = platformPage(pl);
  const projectBoxes = S.projects.length ? `<div class="row" style="gap:6px;margin-top:6px">${S.projects.map((p) => `<label class="check proj-link" style="margin:0">
      <input type="checkbox" data-proj-link="${esc(p.id)}" ${(p.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${avatar(p, 16)} ${esc(p.name)}</label>`).join("")}</div>`
    : `<div class="muted" style="font-size:var(--size-small)">No projects yet.</div>`;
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

