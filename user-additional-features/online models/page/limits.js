// ---- (2027-01-01) The Limits box on an online model's Settings tab: how many requests a minute, what to do at the daily
// limit, when the daily limit resets (also shown in his own zone), which connections share the limit, Save, Back to default,
// and the service's limits page. The connection's config gives the defaults; what he saves is kept in user-data and wins,
// at once, also for lines already waiting (GET/POST/DELETE /api/limits/<id>). The studio never changes his number: after a
// refusal it slows down by itself and only suggests a lower one here.
const omLimitsBox = () => `<fieldset class="om-limits"><legend>Limits</legend><div class="om-lim-body muted">Loading…</div></fieldset>`;
const OM_ZONES = ["America/Los_Angeles", "America/New_York", "UTC", "Europe/London", "Europe/Berlin", "Asia/Kolkata", "Asia/Singapore", "Asia/Tokyo", "Australia/Sydney"];
/** The next reset in his own zone ("1:30 PM"), from the moment the server worked out. */
const omLimitsLocal = (ms) => ms ? new Date(ms).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }) : "";
function omLimitsForm(x, v) {
  const e = v.effective || {}, d = v.default || {}, own = Object.keys(v.own || {}).length > 0, r = e.resets || {};
  const others = omMine().filter((y) => y.id !== x.id), shared = e.shared_with || [];
  const zones = [...new Set([r.zone, ...OM_ZONES].filter(Boolean))];
  const refused = v.refused ? `<p class="om-lim-said">${esc(x.company || x.name)} refused a request at ${esc(String(v.refused.at))} a minute, so the studio is going slower by itself.${v.refused.suggest ? ` Try ${esc(String(v.refused.suggest))} a minute.` : ""} Your number stays as you set it.</p>` : "";
  return `${refused}<div class="om-lim-grid">
      <label for="om-lim-pm">Requests a minute</label><input id="om-lim-pm" type="number" min="0" step="1" inputmode="numeric" value="${e.per_minute ?? ""}" placeholder="one at a time">
      <label for="om-lim-at">At the daily limit</label><select id="om-lim-at"><option value="wait" ${e.at_daily !== "stop" ? "selected" : ""}>Wait and carry on</option><option value="stop" ${e.at_daily === "stop" ? "selected" : ""}>Stop and tell me</option></select>
      <label for="om-lim-time">Daily limit resets at</label><span class="row om-lim-reset-row"><input id="om-lim-time" type="time" value="${esc(r.time || "")}"><select id="om-lim-zone" aria-label="Time zone of the reset"><option value="">no daily reset</option>${zones.map((z) => `<option ${z === r.zone ? "selected" : ""}>${esc(z)}</option>`).join("")}</select>${v.next_reset_ms ? `<span class="muted om-small">${esc(omLimitsLocal(v.next_reset_ms))} in your time</span>` : ""}</span>
      ${others.length ? `<span class="om-lim-lab">Shares its limit with</span><span class="om-lim-shared">${others.map((y) => `<label class="row"><input type="checkbox" value="${esc(y.id)}" ${shared.includes(y.id) ? "checked" : ""}>${esc(y.name)}</label>`).join("")}</span>` : ""}
    </div>
    <p class="muted om-small">${own ? "Your own limits: they win over the default." : "The default for this connection."}${d.per_minute ? ` The default is ${esc(String(d.per_minute))} a minute.` : " With no number, it sends one request at a time."}</p>
    <div class="row om-go-row"><button type="button" class="small om-lim-save">Save</button>${own ? `<button type="button" class="ghost small om-lim-reset">Back to default</button>` : ""}${v.limits_at ? `<a href="${esc(v.limits_at)}" target="_blank" rel="noopener">Its limits page ↗</a>` : ""}</div>`;
}
function omLimitsWire(root, x) {
  const box = $(".om-limits .om-lim-body", root);
  if (!box) return;
  const path = `limits/${encodeURIComponent(x.id)}`;
  const draw = async () => {
    const v = await call("GET", path).catch(() => null);
    if (!v) { box.textContent = "Its limits couldn't be read."; return; }
    box.classList.remove("muted");
    box.innerHTML = omLimitsForm(x, v);
    $(".om-lim-save", box).onclick = () => {
      const pm = $("#om-lim-pm", box).value, time = $("#om-lim-time", box).value, zone = $("#om-lim-zone", box).value;
      const body = { at_daily: $("#om-lim-at", box).value, shared_with: [...box.querySelectorAll(".om-lim-shared input:checked")].map((c) => c.value) };
      if (pm !== "") body.per_minute = Number(pm);
      if (time && zone) body.resets = { time, zone };
      call("POST", path, body).then(() => { toast("Limits saved: waiting lines use them now"); draw(); }).catch(() => {});
    };
    const rs = $(".om-lim-reset", box);
    if (rs) rs.onclick = () => call("DELETE", path).then(() => { toast("Back to the default limits"); draw(); }).catch(() => {});
  };
  draw();
}
