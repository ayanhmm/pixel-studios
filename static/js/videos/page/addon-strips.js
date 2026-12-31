// ---- Add-on sections of a video's music (2026-12-30, owner): a general place where an add-on can put one folded section that works
// along the video's scenes and its song (the Audio bridge puts its beats strip here). Since 2026-12-31 they are inside the Clips
// editor's Video music card (videos/video-music.js), no longer under the timeline. The core names no add-on's work: an add-on whose
// page part registers ADDONS[id].timelineSection = { title, hint, label(r), draw(host, { reel }) } gets one; one listed in ADDON_INFO
// with `timeline: { title, hint }` keeps its section when it isn't installed, and it then says who to ask (no disappearing features).
// Closed at first, kept open by its id (KEEP_OPEN), and drawn only once open (lazySection), so a closed one costs nothing.
function timelineAddOns() {
  const ids = new Set([...Object.keys(ADDON_INFO).filter((id) => ADDON_INFO[id].timeline), ...Object.keys(ADDONS).filter((id) => ADDONS[id]?.timelineSection)]);
  return [...ids].sort();
}
function reelAddOnStrips(r) {
  if (!r?.clips?.length) return "";
  return timelineAddOns().map((id) => {
    const own = ADDONS[id]?.timelineSection, i = ADDON_INFO[id] || { name: id }, hint = own?.hint ?? i.timeline?.hint ?? "";
    const label = typeof own?.label === "function" ? own.label(r) : "";   // a short state, like “On”
    return `<details class="pd-sec re-strip-sec" id="re-strip-${esc(id)}"><summary>${esc(own?.title || i.timeline?.title || i.name)}${label ? ` <span class="badge">${esc(label)}</span>` : ""}${hint ? `<span class="ep-hint">${esc(hint)}</span>` : ""}</summary>
      <section class="re-strip-box">${own ? `<div class="re-strip-host" data-strip-host="${esc(id)}"></div>` : missingAddOnHtml(i.name)}</section></details>`;
  }).join("");
}
function wireAddOnStrips(r) {
  $$("#main [data-strip-host]").forEach((host) => lazySection(host.closest("details"), () => {
    const own = ADDONS[host.dataset.stripHost]?.timelineSection;
    try { own?.draw(host, { reel: r }); } catch (e) { host.innerHTML = `<div class="err">This section couldn't be drawn: ${esc(String(e.message || e))}</div>`; }
  }));
}
