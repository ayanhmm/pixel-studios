// ---- Site Settings → Developer tools → Feature flags (2026-12-21, owner): one on/off slider for each add-on, and for each feature inside an
// add-on (an add-on in a "user-accessible-…" folder), indented under it. Off works as if the add-on's folder weren't there:
// its pages and buttons open the "contact the administrator" box, with a line saying it was turned off here. (2026-12-24, owner)
// A switch takes effect at once on the server (it answers or stops answering that add-on); the page on screen changes when it
// is reloaded, so a small bar offers "Reload now". Switches that can't be turned on:
// an add-on that isn't installed, one marked false in configs/features/feature-flags.json, and one turned off in
// server.json's "addons". The person's own switches are kept in user-data/settings/feature-flags.json (web/FeatureFlagRoutes).
const FF = { rows: null, features: [], restart: false, failed: "", open: new Set() };   // open: the add-ons whose features are showing (2026-12-24: each add-on folds)
const FF_HELP = "Feature flags turn add-ons, and the features inside them, on or off. Off works as if the add-on's folder weren't there: "
  + "its pages and buttons say to contact the administrator, and mention that you turned it off here. Turning off an add-on turns off "
  + "the features inside it too. Work an add-on already began (a running Auto-pilot chat or workflow, a schedule) is not stopped by turning it off: it goes on until the studio restarts, but nothing new starts. A change takes effect at once; reload the page (the bar that appears offers it) to see the buttons and pages appear or disappear. "
  + "A switch that can't be moved is off for good here: the add-on isn't installed, or the administrator marked it false in the "
  + "file configs/features/feature-flags.json (or turned it off in server.json). That file lists every add-on with true or false. "
  + "Under \"Built into the studio\" are parts of the studio itself that the administrator can allow, like Develop app: "
  + "they stay off unless that file's \"features\" list marks them true.";
async function ffLoad() {
  try { const got = await call("GET", "feature-flags"); FF.rows = got.addons || []; FF.features = got.features || []; FF.restart = !!got.restart; FF.failed = ""; }
  catch (e) { FF.rows = []; FF.features = []; FF.failed = e.message || "Couldn't read the feature flags."; }
}
// why a switch can't move, in a few words (null when it can)
const ffWhyLocked = (r) => (!r.present ? "Not installed here" : r.locked ? "Off for good: marked false by the administrator"
  : r.install_off ? "Off for good: turned off in server.json" : null);
function ffStateLine(r) {
  if (ffWhyLocked(r)) return ffWhyLocked(r);
  if (r.on_now === r.on_next) return r.on_now ? "" : (r.user_off ? "Turned off by you" : "Off because the add-on it sits in is off");
  return r.on_next ? "Turns on when the page is reloaded" : "Turns off when the page is reloaded";
}
// (2026-12-24, owner) after a switch moves: the server already follows it; the page on screen needs a reload to show or hide the parts
function ffReloadBar() {
  if (document.getElementById("ff-reload")) return;
  const bar = document.createElement("div");
  bar.id = "ff-reload"; bar.setAttribute("role", "status");
  bar.style.cssText = "position:fixed;right:16px;bottom:16px;z-index:10000;display:flex;gap:10px;align-items:center;padding:10px 14px;border-radius:12px;background:var(--panel2,#222);color:var(--text,#eee);border:1px solid var(--line,#555);box-shadow:0 6px 24px rgba(0,0,0,.35);font-size:13px";
  bar.innerHTML = `<span>Feature flags changed. Reload the page to see them take effect.</span><button type="button" id="ff-reload-now">Reload now</button><button type="button" class="ghost" id="ff-reload-later">Later</button>`;
  document.body.appendChild(bar);
  $("#ff-reload-now").onclick = () => location.reload();
  $("#ff-reload-later").onclick = () => bar.remove();
}
function ffRowHtml(r) {
  // a feature left on inside an add-on that is off keeps its own switch, dimmed: it works again when the add-on is back on
  const locked = !!ffWhyLocked(r), line = ffStateLine(r);
  return `<label class="ss-row ff-row" style="padding-left:${8 + 18 * (r.depth || 0)}px${!locked && !r.user_off && !r.on_next ? ";opacity:.55" : ""}" data-ff-row="${esc(r.id)}">
    <span>${r.depth ? `<span class="muted" aria-hidden="true">↳ </span>` : ""}<b>${esc(r.name || r.id)}</b>
      ${line ? `<div class="muted ff-line" style="font-size:var(--size-small)">${esc(line)}</div>` : ""}</span>
    <input type="checkbox" role="switch" data-onoff data-ff="${esc(r.id)}" ${!locked && !r.user_off ? "checked" : ""} ${locked ? "disabled" : ""}></label>`;
}
// (2026-12-24, owner) an add-on with features inside it is a fold: its own switch on the heading, its features under it (closed at first)
function ffGroupHtml({ top, kids }) {
  if (!kids.length) return ffRowHtml(top);
  const locked = !!ffWhyLocked(top), line = ffStateLine(top), on = kids.filter((k) => k.on_next).length;
  return `<details class="ff-group" data-ff-fold="${esc(top.id)}" ${FF.open.has(top.id) ? "open" : ""}>
    <summary class="ss-row ff-row" data-ff-row="${esc(top.id)}" style="${!locked && !top.user_off && !top.on_next ? "opacity:.55" : ""}">
      <span><b>${esc(top.name || top.id)}</b> <span class="muted ff-line" style="font-size:var(--size-small)">${kids.length} feature${kids.length === 1 ? "" : "s"}, ${on} on${line ? " · " + esc(line) : ""}</span></span>
      <input type="checkbox" role="switch" data-onoff data-ff="${esc(top.id)}" ${!locked && !top.user_off ? "checked" : ""} ${locked ? "disabled" : ""} aria-label="${esc(top.name || top.id)} on or off"></summary>
    ${kids.map(ffRowHtml).join("")}</details>`;
}
function ffPanelHtml() {
  if (!FF.rows) return `<div class="muted">Loading…</div>`;
  const head = `<div class="row" style="gap:6px;align-items:center;margin:4px 0 8px"><span class="muted">Off works as if it weren't installed.</span>${help(FF_HELP, { label: "What are feature flags?" })}</div>`;
  if (FF.failed) return head + `<div class="muted">${esc(FF.failed)}</div>`;
  const note = FF.restart ? `<div class="card ff-restart" style="margin:0 0 8px;font-size:var(--size-note)">Your changes take effect the next time the studio starts.</div>` : "";   // (the server now follows a switch at once: this stays for a studio that can't)
  const groups = [];   // each add-on with the features after it (rows come parent first)
  FF.rows.forEach((r) => { if (!r.depth || !groups.length) groups.push({ top: r, kids: [] }); else groups.at(-1).kids.push(r); });
  // (2026-12-24) built-in features (FeatureFlags.BUILT_IN) after the add-ons; a row has no "present", so it counts as installed
  const built = FF.features.length ? `<div class="muted ff-built" style="font-size:var(--size-small);margin:12px 0 4px">Built into the studio</div>`
    + FF.features.map((r) => ffRowHtml({ ...r, present: true })).join("") : "";
  return head + note + (groups.length ? groups.map(ffGroupHtml).join("") : `<div class="muted">No add-ons are installed.</div>`) + built;
}
function ffWire(box) {
  box.addEventListener("toggle", (e) => { const d = e.target.closest?.("[data-ff-fold]"); if (d) d.open ? FF.open.add(d.dataset.ffFold) : FF.open.delete(d.dataset.ffFold); }, true);
  box.addEventListener("change", async (e) => {
    const c = e.target.closest("[data-ff]"); if (!c) return;
    c.disabled = true;
    try {
      await call("POST", "feature-flags", { id: c.dataset.ff, on: c.checked });
      await ffLoad();
      ffReloadBar();
    } catch (err) { toast(err.message || "Couldn't change that switch"); await ffLoad(); }
    box.innerHTML = ffPanelHtml();   // drawn here: the pressed slider has the focus, which ssPanelsRedraw leaves alone
  });
}
SITE_SETTINGS.push({ id: "feature-flags", group: "devtools", sub: "Feature flags", say: "Turn add-ons, and the features inside them, on or off.", panel: { load: ffLoad, render: ffPanelHtml, wire: ffWire } });
