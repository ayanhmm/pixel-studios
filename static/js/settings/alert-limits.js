// ---- Site Settings → Alerts (2027-01-02, the owner: "Site Settings can change it, the value is saved in user-data, and it wins
// over the config"). Every alert limit that the alerts list lets change (configs/lists/warnings/: a limit with min and max) has a
// number box here. What the owner sets is kept in user-data/settings/settings.json as alert_limits (store/AlertLimits.java), checked
// against the list's min and max on the server (catalog/WarningList.limitError), and wins over the list on both sides (warnLimit).
const ALERT_LIMITS_HELP = "The numbers the studio's alerts go by. Leave one empty to use the studio's own value.";
const alertLimitRows = () => (LISTS_NOW().warnings?.warnings || []).flatMap((w) => Object.entries(w.limits || {})
  .filter(([, l]) => typeof l.min === "number" && typeof l.max === "number").map(([name, l]) => ({ id: w.id, alert: w.name || w.id, name, l })));
function alertLimitsHtml() {
  const rows = alertLimitRows(), mine = S.config?.alert_limits || {};
  if (!rows.length) return `<div class="ss-card"><div class="muted">No alert has a limit you can change.</div></div>`;
  const by = [...new Set(rows.map((r) => r.id))];
  return by.map((id) => { const rs = rows.filter((r) => r.id === id);
    return `<div class="ss-card"><b>${esc(rs[0].alert)}</b>${rs.map(({ name, l }) => { const own = mine[id]?.[name], step = Number.isInteger(l.min) && Number.isInteger(l.max) && Number.isInteger(l.value) ? 1 : 0.1;
      return `<div class="ss-row"><div><span>${esc(l.about || name)}</span><div class="muted" style="font-size:var(--size-small)">${esc(`${warnShow(l.min)}–${warnShow(l.max)} ${l.unit || ""}. The studio's own: ${warnShow(l.value)}.`)}</div></div>
        <span class="row" style="gap:6px"><input type="number" class="al-limit" data-alert="${esc(id)}" data-limit="${esc(name)}" min="${l.min}" max="${l.max}" step="${step}" value="${typeof own === "number" ? own : ""}" placeholder="${esc(warnShow(l.value))}" aria-label="${esc(`${rs[0].alert}: ${l.about || name}`)}" style="width:6em"><span class="muted">${esc(l.unit || "")}</span></span></div>`; }).join("")}</div>`; }).join("");
}
function alertLimitsWire(box) {
  box.addEventListener("change", async (e) => {
    const x = e.target.closest(".al-limit"); if (!x) return;
    const raw = x.value.trim(), v = raw === "" ? null : Number(raw), lo = Number(x.min), hi = Number(x.max);
    if (v !== null && !(Number.isFinite(v) && v >= lo && v <= hi)) { toast(`Give a number from ${warnShow(lo)} to ${warnShow(hi)}, or leave it empty for the studio's own.`); return; }
    try {
      await call("POST", "settings", { alert_limits: { [x.dataset.alert]: { [x.dataset.limit]: v } } });
      Object.keys(WARN_CACHE).forEach((k) => delete WARN_CACHE[k]);   // the alerts are worked out again with it
      toast(v === null ? "Back to the studio's own value" : "Saved: the alerts go by it from now on");
    } catch (err) { toast(err.message || "Not saved"); }
  });
}
SS_GROUPS.splice(SS_GROUPS.findIndex(([g]) => g === "menus") + 1, 0, ["alerts", "warn", "Alerts"]);
SS_LOOK.alerts = ["var(--warn)", "The numbers the studio's alerts go by."];
SITE_SETTINGS.push({ id: "alert-limits", group: "alerts", panel: { render: alertLimitsHtml, wire: alertLimitsWire } });
