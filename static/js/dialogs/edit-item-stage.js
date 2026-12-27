// ------------------------------------------------------------ ✎ Edit: the thing itself, on the left of its pop-up (2026-12-26)
// A picture on squares (so a see-through one shows), a sound with one big play button and a line to move along, a video with its
// own player. A sound or a video loads only when it is played. Under it, its facts in two columns. Used by dialogs/edit-item.js.
const clockOf = (s) => `${Math.floor((s || 0) / 60)}:${String(Math.floor((s || 0) % 60)).padStart(2, "0")}`;
function mediaStage(kind, x) {
  if (kind === "images") return `<div class="me-stage"><img class="me-pic" src="/${esc(x.url)}" alt="${esc(x.name)}"></div>`;
  if (kind === "videos") return `<div class="me-stage is-video"><video class="me-video" src="${esc(vidUrl(x))}" ${vidPoster(x) ? `poster="${esc(vidPoster(x))}"` : ""} preload="none" controls loop playsinline aria-label="${esc(x.name)}"></video></div>`;
  return `<div class="me-stage is-sound"><span class="me-kind">${lineIcon(x.kind === "voice" ? "mic" : x.kind === "effect" ? "sound" : "music", 30)}</span>
    <button type="button" class="me-play" aria-label="Play">▶</button>
    <div class="me-line"><input type="range" class="me-at" min="0" max="1000" value="0" aria-label="Where in the sound" data-nodirty><div class="row between muted"><span class="me-now">0:00</span><span>${clockOf(x.duration)}</span></div></div>
    <audio class="me-audio" src="${esc(audUrl(x))}" preload="none"></audio></div>`;
}
function mediaFacts(kind, x) {
  const rows = [["Kind", kind === "audio" ? audKind(x)[1] : kind === "videos" ? "Video" : x.scene3d ? "3D scene" : x.model ? "3D model" : (x.rig || []).length ? "Drawing with parts" : { svg: "Drawing", lottie: "Animation" }[x.kind] || "Picture"],
    ["Length", x.duration && kind !== "images" ? `${secs(x.duration)} s` : ""], ["Shape", x.width && x.height ? `${x.width} × ${x.height}` : ""], ["Quality", kind === "videos" ? vqName(x.quality) : ""], ["Size", x.size ? fmtBytes(x.size) : ""],
    ["Added", x.created ? fmtDate(x.created) : ""], ["Licence", x.license ? x.license_name || String(x.license).toUpperCase() : ""], ["Cut from", x.parent ? mediaOf("images", x.parent)?.name || "its picture" : ""]].filter(([, v]) => v);
  return `<dl class="me-facts">${rows.map(([k, v]) => `<div><dt>${k}</dt><dd>${esc(v)}</dd></div>`).join("")}</dl>
    ${x.landing ? `<a href="${safeHref(x.landing)}" target="_blank" rel="noopener" class="small me-page">The page it came from ↗</a>` : ""}
    ${x.credit ? `<div class="me-credits"><b>Credit line</b><span class="muted">${esc(x.credit)}</span><button type="button" class="ghost small me-credit">Copy</button></div>` : ""}`;
}
function wireMediaStage(root, kind) {
  if (kind !== "audio") return;
  const au = $(".me-audio", root), b = $(".me-play", root), at = $(".me-at", root), now = $(".me-now", root), long = () => au.duration || 0;
  b.onclick = () => { if (au.paused) { listenStop(); au.play().catch(() => toast("Couldn't play it")); } else au.pause(); };
  au.onplay = () => { b.textContent = "⏸"; b.setAttribute("aria-label", "Pause"); };
  au.onpause = () => { b.textContent = "▶"; b.setAttribute("aria-label", "Play"); };
  au.ontimeupdate = () => { if (long()) at.value = au.currentTime / long() * 1000; now.textContent = clockOf(au.currentTime); };
  at.oninput = () => { const go = () => { au.currentTime = at.value / 1000 * long(); }; if (long()) go(); else { au.addEventListener("loadedmetadata", go, { once: true }); au.load(); } };
}
