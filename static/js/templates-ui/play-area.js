// ---- The play area of Catalog → Templates (2026-12-17, the owner): a list of cards beside one stage on the right.
// Pressing a card (not its ⋮) plays its sample there; pressing it again, or ⏹ Stop, stops it. Template blocks,
// Templates, Motion effects and Smart overlays all use it, so the pages look and work the same. What plays is kept
// in TP_PLAYING (a key such as "blk:<id>"), so it carries on when the page is drawn again; another page stops it.
const PLAY_BTN = `<span class="tp-card-play" aria-hidden="true">▶</span>`;   // a card's ▶ (⏹ while it plays)
const playAreaHtml = (note = "With sample pictures. Only one plays at a time.") => `<div class="tp-play card" role="region" aria-label="Play area"><div class="row between" style="gap:6px"><b class="tp-play-name">Play area</b>
      <button type="button" class="ghost small tp-play-stop" hidden data-tip="Stop it">⏹ Stop</button></div>
      <div class="tp-pv tp-play-pv"><div class="tp-stage"></div><span class="tp-pv-note">Press ▶ on a card to play it here</span></div>
      <div class="tp-play-more" hidden></div>
      <div class="muted tp-play-note" style="font-size:var(--size-small)">${esc(note)}</div></div>`;
// root: what holds the play area and its cards. wire(el, key, name, run): run(stage) plays the card's sample on the
// stage (with tplPreview); a card whose run is null has nothing to play. more(box, stage): what stands under the stage while it plays (an Audio card's sound and settings). Returns {wire, play, stop}.
function wirePlayArea(root) {
  const pa = $(".tp-play", root);
  if (!pa) return { wire: () => {}, play: () => {}, stop: () => {} };
  const stage = $(".tp-stage", pa), extra = $(".tp-play-more", pa);
  const stop = () => {
    stage._stop?.(); stage.innerHTML = ""; $(".tp-play-pv", pa).classList.remove("on"); $(".tp-play-stop", pa).hidden = true;
    $(".tp-play-name", pa).textContent = "Play area";
    $$(".tp-card.playing", root).forEach((c) => { c.classList.remove("playing"); const b = $(".tp-card-play", c); if (b) b.textContent = "▶"; });
    if (extra) { extra.hidden = true; extra.innerHTML = ""; }
    TP_PLAYING = "";
  };
  const play = (el, key, name, run, more) => {
    stop();
    run(stage);
    $(".tp-play-pv", pa).classList.add("on"); $(".tp-play-stop", pa).hidden = false; $(".tp-play-name", pa).textContent = "▶ " + name;
    el.classList.add("playing"); const b = $(".tp-card-play", el); if (b) b.textContent = "⏹";
    TP_PLAYING = key;
    if (more && extra) { extra.hidden = false; more(extra, stage); }
  };
  $(".tp-play-stop", pa).onclick = stop;
  const wire = (el, key, name, run, more = null) => {
    if (!run) return;
    const toggle = () => { hideTip(); if (el.classList.contains("playing")) stop(); else play(el, key, name, run, more); };
    el.onclick = (e) => { if (!e.target.closest(".kebab")) toggle(); };
    el.onkeydown = (e) => { if (e.target === el && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); toggle(); } };
    if (TP_PLAYING === key) play(el, key, name, run, more);
  };
  return { wire, play, stop };
}
