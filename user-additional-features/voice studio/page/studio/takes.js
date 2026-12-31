// ---- waveforms
const vsPeaks = soundPeaks, vsDraw = drawWave;   // the studio's own waveform (static/js/ui/waveform.js)

// a take's waveform: its kept part bright, its cut line (orange) where the waveform was clicked, and where it's playing
function vsWave(box, i, at = -1) {
  const p = VS.st.pieces[i], cv = $(`.vs-take[data-i="${i}"] .vs-wave`, box);
  if (!p || !cv) return;
  vsPeaks(p.url).then((pk) => { if (!cv.isConnected) return; vsDraw(cv, pk, (p.from || 0) / p.duration, (p.to > 0 ? p.to : p.duration) / p.duration, at >= 0 ? at / p.duration : -1, VS.cursor[i] != null ? VS.cursor[i] / p.duration : -1); });
}
// ---- the takes
function vsTakes(root) {
  const ps = VS.st.pieces, box = $(".vs-takes", root);
  if (!box) return;
  const total = ps.reduce((t, p) => t + Math.max(0, (p.to > 0 ? p.to : p.duration) - (p.from || 0)) + (p.gap || 0), 0);
  $(".vs-total", root).textContent = ps.length ? `about ${secs(total)} s` : "";
  if (VS.st.sel >= ps.length) VS.st.sel = Math.max(0, ps.length - 1);
  box.innerHTML = ps.length ? ps.map((p, i) => `<div class="vs-take ${i === VS.st.sel ? "sel" : ""}" data-i="${i}">
      <span class="vs-grip" draggable="true" data-tip="Drag to reorder" aria-label="Drag to reorder" role="img">⠿</span>
      <button type="button" class="small icon-only vs-tplay" data-tip="Listen to this one (its start to its end)" aria-label="Listen">▶</button>
      <div class="vs-tmain"><div class="row" style="gap:6px"><input class="vs-tname" value="${esc(p.name || `Take ${i + 1}`)}" maxlength="40" aria-label="Its name"><span class="muted" style="font-size:var(--size-small);white-space:nowrap">${secs(p.duration)} s${p.piece ? "" : " · from the library"}</span>
          <button type="button" class="vs-tset ${i === VS.st.sel ? "on" : ""}" data-tip="Its own cleaning and voice: edit them below">${esc(vsSummary(p))}</button></div>
        <canvas class="vs-wave" height="44"></canvas>
        <div class="vs-tnums"><label>Starts <input type="number" class="vs-from" min="0" max="${secs(p.duration)}" step="any" value="${secs(p.from || 0)}"> s</label>
          <label>Ends <input type="number" class="vs-to" min="0" max="${secs(p.duration)}" step="any" value="${p.to > 0 ? secs(p.to) : ""}" placeholder="${secs(p.duration)}"> s</label>
          <label>Gap after <input type="number" class="vs-gap" min="0" max="10" step="any" value="${p.gap || ""}" placeholder="0"> s</label>
          <label>Volume <input type="number" class="vs-vol" min="0" max="300" step="any" value="${p.volume ?? 100}"> %</label></div></div>
      <div class="vs-tbtns"><button type="button" class="mini-btn vs-split" aria-label="Split it in two" data-tip="Split it in two: where you clicked its waveform (the orange line), else in the middle">✂</button><button type="button" class="mini-btn vs-up" ${i ? "" : "disabled"} aria-label="Earlier" data-tip="Earlier">↑</button><button type="button" class="mini-btn vs-down" ${i < ps.length - 1 ? "" : "disabled"} aria-label="Later" data-tip="Later">↓</button><button type="button" class="mini-btn vs-del" aria-label="Take it out" data-tip="Take it out">${ICON.cross}</button></div></div>`).join("")
    : `<div class="vs-empty"><span class="vs-empty-ic">${lineIcon("sound", 26)}</span><b>No takes yet</b><span>Press the red button and speak, or add a clip from the library. Each one lands here, ready to trim and reorder.</span></div>`;
  ps.forEach((p, i) => vsWave(box, i));
}
async function vsAddPiece(root, blob, name, filename, extra = {}) {
  const note = $(".vs-rec-state", root);
  note.textContent = "Bringing it in…";
  const d = await upload("voice-studio/piece", blob, filename).catch(() => null);
  if (!d) { note.textContent = "That didn't come in: try again."; return; }
  vsSnap();
  VS.st.pieces.push({ piece: d.id, url: "/" + d.url.split("/").map(encodeURIComponent).join("/"), duration: d.duration, name, from: 0, to: 0, gap: 0, volume: 100, ...vsNewSettings(), ...extra });
  VS.st.sel = VS.st.pieces.length - 1;
  note.textContent = `${name}: ${secs(d.duration)} s. Record another, or shape it below.`;
  vsChanged(root);   // the takes and their settings below (the new take is the one picked)
}

