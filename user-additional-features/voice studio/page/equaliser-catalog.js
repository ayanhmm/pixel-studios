// ------------------------------------------------------------ Catalog → Audio → Equaliser (2026-12-29)
// (owner: "can we have another card for equaliser?") Every equaliser as a card with its curve, the ready-made ones and yours, laid out like the
// Catalog's other pages. Pressing a card plays one of your sounds through it in the play area, Original or Equalised. A card's ⋮ opens the
// Equaliser window (equaliser-window.js), where it is changed and kept; a whole video uses one in its Setup → Voice → Equaliser.
const EQC = { on: "", audio: "", original: false };
const eqcSound = () => { const all = (S.audio || []).filter((a) => !a.hidden), new1 = (xs) => [...xs].sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")))[0];
  return audioOf(EQC.audio) || new1(all.filter((a) => a.kind === "voice")) || new1(all); };
function renderEqCatalog() {
  if (!EQ.cat) eqLoad().then((d) => { if (d && catalogNow() === "equalisers") renderEqCatalog(); });
  const all = [...eqAll().filter((e) => !e.built_in), ...eqAll().filter((e) => e.built_in)];
  const found = searchedList("equalisers", all, { textOf: (e) => [e.name, e.about], tagsOf: (e) => [e.built_in ? "built in" : "yours"], nameOf: (e) => e.name || "", placeholder: "Search equalisers…" });
  const card = (e) => `<div class="tp-card eqc-card" data-eqc="${esc(e.id)}" tabindex="0" role="button" aria-label="Play a sound through ${esc(e.name)}"><div class="tp-card-body">
      <div class="row between" style="gap:4px;align-items:flex-start">${PLAY_BTN}<b class="tp-name grow">${esc(e.name)}</b>${kebab([["open", e.built_in ? "👁 Open in the Equaliser" : "✎ Edit in the Equaliser"]])}</div>
      <span class="eqc-pic">${eqPicture(e)}</span><div class="muted tp-note">${esc(e.about || "One of yours.")}</div>
      <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${e.built_in ? "" : "ready"}">${e.built_in ? "built in" : "yours"}</span></div></div></div>`;
  $("#main").innerHTML = `${catalogNav("motion")}${tplSubNav("equalisers")}
    <div class="card">${pageHead("Equaliser", help("An equaliser turns the low, middle and high parts of a sound up or down: a clearer voice, less rumble, music that leaves room for the voice. Press a card to hear one of your sounds through it on the right. To use one on a whole video, open the video and pick it in Setup → Voice → Equaliser. A card's ⋮ opens it in the Equaliser, where you can change it, keep it as your own or save a sound made with it."),
      addButton({ id: "eqc-new", tip: "Make an equaliser of your own", label: "New equaliser" }))}</div>
    <div class="tp-layout">${playList("equalisers", found, found.list.map(card))}
    <div class="tp-play card eqc-side" role="region" aria-label="Play area"><b class="tp-play-name eqc-name"></b><div class="eqc-big"></div>
      <div class="spa-sound"><span class="muted">Sound</span><div class="spa-row"><b class="spa-name eqc-sound"></b><button type="button" class="ghost small eqc-pick">Change</button></div></div>
      <div class="seg eqc-ab" role="group" aria-label="What you hear"><button type="button" class="seg-b" data-by="1">Original</button><button type="button" class="seg-b" data-by="0">Equalised</button></div>
      ${sdPlayerHtml()}
      <div class="muted eqc-about"></div><button type="button" class="ghost small eqc-open">Open in the Equaliser</button></div></div>`;
  found.wire(() => renderEqCatalog());
  const root = $("#main"), side = $(".eqc-side", root), now = () => eqOf(EQC.on), st = () => (now() ? eqCopy(now()) : { bands: [], gain: 0 });
  const live = () => { eqLive(p.au, st(), EQC.original || !now()); };
  const p = sdPlayer(side, () => { live(); });
  p.au.addEventListener("timeupdate", () => { if (!side.isConnected) p.au.pause(); });   // its page was left
  const show = () => {
    const e = now(), a = eqcSound();
    $(".eqc-name", side).textContent = e ? e.name : "Play area"; $(".eqc-big", side).innerHTML = eqPicture(e || {});
    $(".eqc-about", side).textContent = e ? e.about || "One of yours." : "Press a card to hear your sound through it.";
    $(".eqc-sound", side).textContent = a ? a.name : "No sounds in Library → Audio yet"; $(".eqc-open", side).hidden = !e; $(".eqc-pick", side).hidden = !a;
    $$("[data-by]", side).forEach((b) => { const on = (b.dataset.by === "1") === EQC.original; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
  };
  const marks = () => $$(".eqc-card", root).forEach((c) => { const on = c.dataset.eqc === EQC.on && !p.au.paused; c.classList.toggle("on", c.dataset.eqc === EQC.on); c.classList.toggle("playing", on); $(".tp-card-play", c).textContent = on ? "⏹" : "▶"; });
  ["play", "pause", "ended"].forEach((n) => p.au.addEventListener(n, marks));
  const load = (play = false) => { const a = eqcSound(); a ? p.load(audUrl(a), a.duration, play) : p.clear(""); show(); };
  const openIt = (id) => { p.au.pause(); equaliserDialog({ audio: eqcSound()?.id, start: id, saved: () => refresh(true), changed: () => { if (catalogNow() === "equalisers") renderEqCatalog(); } }); };
  $$(".eqc-card", root).forEach((c) => {
    const press = () => { hideTip(); const same = c.dataset.eqc === EQC.on; if (same && !p.au.paused) return p.au.pause(); EQC.on = c.dataset.eqc; EQC.original = false; show(); marks(); live(); if (p.au.paused && eqcSound()) p.au.play().catch(() => {}); };
    c.onclick = (e) => { if (!e.target.closest(".kebab")) press(); };
    c.onkeydown = (e) => { if (e.target === c && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); press(); } };
    c.addEventListener("kebab", () => openIt(c.dataset.eqc));
  });
  $(".eqc-ab", side).onclick = (e) => { const b = e.target.closest("[data-by]"); if (!b) return; EQC.original = b.dataset.by === "1"; show(); live(); };
  $(".eqc-pick", side).onclick = async () => { const id = await pickAudio({ title: "Hear the equalisers with" }); if (id && side.isConnected) { EQC.audio = id; live(); load(!!now()); } };
  $(".eqc-open", side).onclick = () => openIt(EQC.on);
  $("#eqc-new").onclick = () => openIt("");
  load(); marks();
}
addOnTplTab("equalisers", { icon: "🎚", label: "Equaliser", line: "sliders", say: "Turn the low, middle and high parts of a sound up or down.", render: renderEqCatalog });
