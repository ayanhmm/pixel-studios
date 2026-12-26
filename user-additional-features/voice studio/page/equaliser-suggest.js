// ------------------------------------------------------------ Which equaliser suits these voices (2026-12-26, owner: "compare settings on the video's own voices and recommend one,
// with before/after to listen to"). The studio measures every equaliser made for a voice on the video's voices (server: EqualiserAdvice); here the best three are heard next to the voice as it is,
// all as loud as each other, and one is chosen. Nothing changes until then. use(id): called with the one chosen ("off": none).
async function equaliserSuggest({ video = "", audio = "", use }) {
  modal(`<h2>Which equaliser suits these voices?</h2><div class="es-body"><div class="muted" role="status">Listening to the voices and trying each equaliser…</div></div>`, () => true, { cls: "wide" });
  const body = $("#modal-body .es-body"), d = await call("POST", "voice-studio/eq/suggest", video ? { video } : { audio }).catch(() => null); if (!body?.isConnected) return;
  if (!d) { body.innerHTML = `<div class="muted">They couldn't be compared.</div><div class="row es-foot"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`; return; }
  const top = Math.max(d.off, ...d.tried.map((t) => t.off), 1), list = [{ id: "off", name: "As it is", off: d.off, url: d.before }, ...d.tried], width = (off) => Math.round((1 - off / (top * 1.15)) * 100);
  body.innerHTML = `<p class="es-say"><b>${d.suggested === "off" ? "No equaliser suggested" : esc(d.name)}</b> ${esc(d.about)}</p>
    <div class="es-list">${list.map((t) => `<div class="es-row ${t.id === d.suggested ? "best" : ""}" data-e="${esc(t.id)}"><button type="button" class="ghost small es-play" ${t.url ? `data-url="/${esc(t.url)}"` : "disabled"} aria-label="Hear it: ${esc(t.name)}">▶</button>
      <span class="es-name">${esc(t.name)}${t.id === d.suggested ? `<span class="badge">Suggested</span>` : ""}</span><span class="es-bar" data-tip="${t.off.toFixed(1)} dB away from clear speech"><i style="width:${width(t.off)}%"></i></span><button type="button" class="${t.id === d.suggested ? "" : "ghost"} small es-use">${t.id === "off" ? "Leave it off" : "Use it"}</button></div>`).join("")}</div>
    <div class="muted es-note">The longer the bar, the closer to clear recorded speech. It is a measurement of ${d.voices === 1 ? "the voice" : `${d.voices} voices`}, so listen before you choose: they are played equally loud.</div>
    <div class="row es-foot"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`;
  const au = new Audio(), rows = $$(".es-row", body), show = () => rows.forEach((r) => { const b = $(".es-play", r), on = !au.paused && au.dataset.e === r.dataset.e; b.textContent = on ? "❚❚" : "▶"; b.setAttribute("aria-pressed", String(on)); });
  au.onplay = au.onpause = au.onended = show;
  rows.forEach((r) => {
    $(".es-play", r).onclick = (e) => { const same = au.dataset.e === r.dataset.e, at = au.currentTime || 0; if (same && !au.paused) return au.pause(); if (!same) { const go = !au.paused || (at > 0 && !au.ended) ? at : 0; au.dataset.e = r.dataset.e; au.src = e.currentTarget.dataset.url; au.currentTime = go; } au.play().catch(() => {}); };   // (another one goes on from the same moment)
    $(".es-use", r).onclick = () => { au.pause(); closeModal(); use?.(r.dataset.e); }; });
  $("#modal").addEventListener("close", () => au.pause(), { once: true });
}
if (ADDONS["voice-studio"]) ADDONS["voice-studio"].eqSuggest = equaliserSuggest;
