// Sign-ins, the posting places on a video and a project, and what this add-on gives the studio's page; loaded last.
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
  if (!recs.length) return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <span class="muted" style="font-size:var(--size-small)">${PLAT[pl].name}: this project isn't linked to any ${P.noun} (Edit project → Publish to).</span></div>`;
  return recs.map(([acc, x]) => postRow(r, pl, acc, x, `${P.badge?.(r) || ""}
      <button class="ghost small" data-dash="${pl}" data-acc="${esc(acc)}">Open in dashboard</button>`,
    x.why_not ? `<div class="muted" style="font-size:var(--size-small)">${esc(x.why_not)}</div>` : "")).join("");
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
  return `<div class="muted" style="font-size:var(--size-small)">This project's videos can be uploaded only to the accounts ticked here.</div>
    ${PLATFORMS().map((pl) => `<div class="row" style="gap:6px;margin-top:6px">${platformIcon(pl, 16)} <b style="width:70px">${PLAT[pl].name}</b>
      ${!platformPage(pl) ? `<span class="muted" style="font-size:var(--size-small)">${pubThere(pl) ? "Loading…" : NO_PUBLISH}</span>`
        : accountsOf(pl).length ? accountsOf(pl).map((a) => `<label class="check proj-link" style="margin:0"><input type="checkbox" name="acc_${pl}" value="${esc(a.id)}"
        ${(st.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${esc(a.label)}</label>`).join("")
        : `<span class="muted" style="font-size:var(--size-small)">No ${platformPage(pl).noun}s yet (Dashboards → ${PLAT[pl].name} → Add)</span>`}</div>`).join("")}`;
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
