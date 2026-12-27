// ------------------------------------------------------------ The player and sliders of the Equaliser and the sound effect maker (2026-12-25)
// (owner: their UI "can be improved very much") One big play button and the sound's own wave: press anywhere on the wave to jump there.
// The same player and the same sliders in both windows; the waves are the voice studio's (vsPeaks and vsDraw, studio/takes.js).
const SD_PLAY = `<svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path d="M8 5v14l12-7z" fill="currentColor" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round"/></svg>`;
const SD_PAUSE = `<svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path d="M7 5h3.500v14H7zM13.500 5H17v14h-3.500z" fill="currentColor"/></svg>`;
const sdTime = (s) => { const t = Math.max(0, Number(s) || 0); return t < 10 ? t.toFixed(1) + " s" : `${Math.floor(t / 60)}:${String(Math.floor(t % 60)).padStart(2, "0")}`; };
const SD_LONGEST = 900;   // seconds: a longer sound plays with a plain line (reading its whole wave would fill the memory)
const sdPlayerHtml = (cls = "") => `<div class="sd-player"><button type="button" class="sd-play ${cls}" aria-label="Play" data-tip="Play or pause">${SD_PLAY}</button>
  <canvas class="sd-wave" role="slider" tabindex="0" aria-label="Where it is playing" aria-valuemin="0" data-tip="Press to jump there"></canvas><span class="sd-time"></span><audio preload="metadata" hidden></audio></div>`;
// Wires the player in root. onPlay() runs before it plays (false: don't). Returns {au, load(url, seconds, play), clear(words)}.
function sdPlayer(root, onPlay = null) {
  const box = $(".sd-player", root), au = $("audio", box), btn = $(".sd-play", box), cv = $(".sd-wave", box), time = $(".sd-time", box);
  let peaks = [], url = "", words = "", raf = 0, known = 0;
  const length = () => Number.isFinite(au.duration) && au.duration > 0 ? au.duration : known;
  const draw = () => {
    if (!cv.isConnected) return;
    vsDraw(cv, peaks.length ? peaks : url ? new Array(240).fill(0.04) : [], 0, 1, url && length() ? au.currentTime / length() : -1);
    time.textContent = url ? `${sdTime(au.currentTime)} / ${sdTime(length())}` : words;
    cv.setAttribute("aria-valuemax", length().toFixed(1)); cv.setAttribute("aria-valuenow", au.currentTime.toFixed(1));
  };
  const tick = () => { draw(); raf = !au.paused && cv.isConnected ? requestAnimationFrame(tick) : 0; };
  const look = () => { const on = !au.paused; btn.innerHTML = on ? SD_PAUSE : SD_PLAY; btn.setAttribute("aria-label", on ? "Pause" : "Play"); if (on && !raf) tick(); else draw(); };
  const jump = (t) => { if (url) { au.currentTime = Math.max(0, Math.min(length(), t)); draw(); } };
  btn.onclick = async () => { if (!au.paused) return au.pause(); if (onPlay && await onPlay() === false) return; if (url) au.play().catch(() => {}); };
  cv.onpointerdown = (e) => { const r = cv.getBoundingClientRect(), to = (x) => jump((x - r.left) / r.width * length()); to(e.clientX); cv.setPointerCapture?.(e.pointerId); cv.onpointermove = (m) => to(m.clientX); };
  cv.onpointerup = cv.onpointercancel = () => { cv.onpointermove = null; };
  cv.onkeydown = (e) => { const step = { ArrowLeft: -1, ArrowRight: 1 }[e.key]; if (step) { e.preventDefault(); jump(au.currentTime + step * Math.max(0.1, length() / 20)); } };
  ["play", "pause", "ended", "loadedmetadata", "seeked"].forEach((n) => au.addEventListener(n, look));
  new ResizeObserver(draw).observe(cv);
  return { au, clear: (say = "") => { au.pause(); url = ""; peaks = []; words = say; btn.disabled = true; draw(); },
    load: (to, seconds, play = false) => {
      url = to; known = Number(seconds) || 0; peaks = []; btn.disabled = false; au.src = to; draw();
      if (known <= SD_LONGEST) vsPeaks(to).then((p) => { if (url === to) { peaks = p; draw(); } });
      if (play) au.play().catch(() => {});
    } };
}

// ---- A slider with its number box. f: {k, label, lo, hi, step, unit, scale: "log" (pitches) | "cube" (seconds: fine near nothing) |
// "lin", ends: [the words under its left and right end], opt: may be left out (a switch before its name), def: what it starts at, tip}
const SD_STEPS = 1000;
const sdTo = (f, v) => Math.round(SD_STEPS * (f.scale === "log" ? Math.log(v / f.lo) / Math.log(f.hi / f.lo) : f.scale === "cube" ? Math.cbrt((v - f.lo) / (f.hi - f.lo)) : (v - f.lo) / (f.hi - f.lo)));
const sdRound = (f, v) => { const s = f.scale === "log" && v >= 100 ? Math.max(f.step, v < 1000 ? 5 : 50) : f.step; return Math.max(f.lo, Math.min(f.hi, Number((Math.round(v / s) * s).toFixed(3)))); };
const sdFrom = (f, p) => { const x = p / SD_STEPS; return sdRound(f, f.scale === "log" ? f.lo * Math.pow(f.hi / f.lo, x) : f.lo + (f.hi - f.lo) * (f.scale === "cube" ? x ** 3 : x)); };
const sdSlider = (f, v) => {
  const none = v === undefined || v === null, off = none && f.opt, at = Number(none ? f.def : v), name = esc(f.label);
  return `<div class="sd-sl ${off ? "off" : ""}" data-f="${esc(f.k)}">
    <div class="sd-sl-top"><span class="sd-sl-name" ${f.tip ? `data-tip="${esc(f.tip)}"` : ""}>${f.opt ? `<label class="check"><input type="checkbox" role="switch" class="sd-on" ${off ? "" : "checked"}> ${name}</label>` : name}</span>
      <span class="sd-sl-num"><input type="number" class="sd-num" min="${f.lo}" max="${f.hi}" step="any" value="${at}" aria-label="${name}" ${off ? "disabled" : ""}>${f.unit ? `<span>${esc(f.unit)}</span>` : ""}</span></div>
    <input type="range" class="sd-range" min="0" max="${SD_STEPS}" value="${sdTo(f, Math.max(f.lo, Math.min(f.hi, at)))}" aria-label="${name}" ${off ? "disabled" : ""}>
    ${f.ends ? `<div class="sd-ends"><span>${esc(f.ends[0])}</span><span>${esc(f.ends[1])}</span></div>` : ""}</div>`;
};
// Wires the sliders in root: set(f, value or undefined (switched off), done) while one moves (done false) and once it is let go (true)
function sdSliders(root, fields, set) {
  $$(".sd-sl", root).forEach((el) => {
    const f = fields.find((x) => x.k === el.dataset.f), range = $(".sd-range", el), num = $(".sd-num", el), on = $(".sd-on", el);
    range.oninput = () => { const v = sdFrom(f, Number(range.value)); num.value = v; set(f, v, false); };
    range.onchange = () => set(f, sdFrom(f, Number(range.value)), true);
    num.onchange = () => { const v = Math.max(f.lo, Math.min(f.hi, num.value === "" ? f.def : f.step === 1 ? Math.round(num.value) : Number(num.value))); num.value = v; range.value = sdTo(f, v); set(f, v, true); };
    if (on) on.onchange = () => { range.disabled = num.disabled = !on.checked; el.classList.toggle("off", !on.checked); set(f, on.checked ? Number(num.value) : undefined, true); };
  });
}
// Draws a part again without taking the keyboard's place away: the same button or box in it has the focus after
function sdRedraw(host, html) {
  const all = () => $$("button, input", host), was = all().indexOf(document.activeElement);
  host.innerHTML = html;
  if (was >= 0) all()[was]?.focus({ preventScroll: true });
}
// Enter in a box puts its value in; it doesn't close the window
const sdEnter = (root) => root.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.matches("input")) { e.preventDefault(); e.target.blur(); } }, true);   // (before the pop-up's own Enter, which presses Save)
