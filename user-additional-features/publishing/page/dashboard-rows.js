// One video's row on a dashboard: its numbers, details and actions.
function statsLine(pl, x) {
  if (x.state !== "posted") return "";
  const st = x.stats || {}, P = platformPage(pl);
  if (!st.fetched) return `<div class="muted" style="font-size:var(--size-small);margin-top:6px">No stats yet: press <b>Stats</b>.</div>`;
  const cells = P.stats.map(([k, l]) => `<div><b>${num(st[k])}</b> <span class="muted">${l}</span></div>`).join("");
  const more = P.statsMore?.(st) || {};
  return `<div class="row" style="gap:14px;font-size:var(--size-small);margin-top:6px">${cells}${more.cell || ""}</div>
    <div class="muted" style="font-size:var(--size-tiny);margin-top:2px">Updated ${esc(fmtDate(st.fetched))}${more.info || ""}</div>
    ${more.below || ""}`;
}

function detailsEditor(pl, r) {
  const d = reelFull(r.id, openDetails.has(pl + r._x.account + r.id))?.publish?.[pl]?.[r._x.account]?.details;
  if (!d) return `<div class="muted" style="font-size:var(--size-small);margin-top:6px">Loading…</div>`;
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
      <div class="muted" style="font-size:var(--size-small);margin-top:2px">${avatar(p, 16)}
        ${esc(p?.name || "?")} · ${esc(FORMATS[r.final_format || r.format])}${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}${x.posted_at ? ` · posted ${esc(fmtDate(x.posted_at))}` : ""}</div>
      ${x.why_not ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">${esc(x.why_not)}</div>` : ""}
      ${x.state === "posted" ? "" : noMarkNote(r)}
      ${x.state === "not ready" ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">${r.phase === "script" ? "Still a script." : r.no_watermark && installed("watermarks") ? "Rebuild it first." : r.final_stale ? "Clips changed since the last build." : `${ready} of ${r.clips.length} clips ready; not built yet.`}</div>` : ""}
      ${x.state === "not linked" ? `<div class="muted" style="font-size:var(--size-small);margin-top:4px">Its project no longer publishes to ${esc(a?.label || "this account")}.</div>` : ""}
      ${x.error && x.state !== "posted" ? `<div class="err">${esc(x.error)}</div>` : ""}
      ${a?.problem && ["ready", "failed"].includes(x.state) ? `<div class="err">${esc(a.label)} needs reconnecting before this can be uploaded. <a href="#" class="d-reconnect">Reconnect</a></div>` : ""}
      ${x.schedule && x.state === "scheduled" ? `<div class="sched-line">⏰ Scheduled for <b>${esc(whenText(x.schedule.at))}</b>. Pixel Studios posts it then, so keep it running (a post more than 15 minutes late is never sent).
        ${r.phase !== "ready" ? `<span class="err">Build it before then, or it won't go out.</span>` : ""} <a href="#" class="d-unsched">Cancel</a></div>` : ""}
      ${P.scheduleLine?.(x) || ""}
      ${x.thumbnail_error ? `<div class="muted" style="font-size:var(--size-small)">${esc(x.thumbnail_error)}</div>` : ""}
      ${statsLine(pl, x)}
      ${canEdit && x.state !== "not linked" ? `<details class="d-box" ${openDetails.has(key) ? "open" : ""}><summary style="cursor:pointer;font-size:var(--size-small);margin-top:8px">Edit ${P.editLabel} for this ${P.noun}</summary>
        ${detailsEditor(pl, r)}<button class="ghost small d-reset" style="margin-top:8px">Reset to the project's template</button></details>` : ""}
      <div class="row" style="margin-top:8px">
        ${["ready", "failed"].includes(x.state) ? `<button class="small d-upload">${x.state === "failed" ? "Try again" : `Upload to ${esc(a?.label || name)}`}</button>` : ""}
        ${["ready", "failed", "not ready"].includes(x.state) && r.phase !== "script" ? `<button class="ghost small d-sched">⏰ Schedule…</button>` : ""}
        ${x.state === "not ready" && r.phase !== "script" && ready ? `<button class="ghost small d-build">Build</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-stats">Stats</button>` : ""}
        ${x.permalink || x.url ? `<a href="${safeHref(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:var(--size-small)">View on ${name} ↗</a>` : ""}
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

