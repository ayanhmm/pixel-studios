// ------------------------------------------------------------ 📝 Sounds written as text: sfxr / jsfxr (2026-12-09, asked by the owner)
// A sound as an existing, strict text format: the small JSON of fixed parameters that sfxr and jsfxr use for retro effects
// (coins, lasers, explosions, power-ups, hits, jumps). Paste or write it (or ask an AI agent for "jsfxr parameters"), or
// draw a random one of a kind. The studio checks every name and number and renders the sound itself: it is parameters,
// not a program, so nothing pasted can run. GET/POST voice-studio/sfxr/...
const SF = { cat: null };
async function sfLoad() {
  if (!SF.cat) SF.cat = await fetch("/api/voice-studio/sfxr/presets").then((r) => r.json()).catch(() => null);
  return SF.cat;
}
async function sfxrMaker(opts = {}) {
  const cat = await sfLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const text = (o) => JSON.stringify(o, null, 2);
  modal(`<h2>📝 Sound from text${opts.title ? ` ${esc(opts.title)}` : ""} ${help("Retro sound effects (coins, lasers, explosions, power-ups, hits, jumps) written as sfxr / jsfxr text: a small list of named numbers. Paste yours (or ask an AI agent for “jsfxr parameters”), or have a random one drawn. It is only parameters: the studio checks each one and makes the sound itself, so nothing can run. Bells, whooshes and beds are better in Make a sound effect.")}</h2>
    <h3 class="sd-h">1 · Draw a random one ${help("Each button draws a new random sound of that kind, and plays it.")}</h3>
    <div class="sd-card"><div class="row" style="gap:6px;flex-wrap:wrap" data-nodirty>${cat.presets.map((x) => `<button type="button" class="tog small sf-make" data-p="${esc(x.id)}" aria-pressed="false" data-tip="${esc(x.about)} A new random one each click">🎲 ${esc(x.name)}</button>`).join("")}</div></div>
    <h3 class="sd-h">2 · The text ${help("wave_type 0 is square, 1 saw, 2 sine, 3 noise. The p_… values run 0 to 1 (some -1 to 1). Anything you leave out is neutral. Edit a number and press Hear it.")}</h3>
    <div class="sd-card"><textarea class="sf-text" rows="12" spellcheck="false" style="width:100%;font-family:ui-monospace,Menlo,monospace;font-size:12px" placeholder='{"wave_type": 0, "p_base_freq": 0.5, "p_env_decay": 0.3}'>${esc(opts.start ? text(opts.start) : "")}</textarea>
      <div style="margin-top:6px"><button type="button" class="ghost small sf-pretty">Tidy the text</button></div></div>
    <div class="sd-card"><div class="row" style="gap:8px;align-items:center"><button type="button" class="sf-hear">▶ Hear it</button><span class="muted sf-state" style="font-size:12px"></span></div>
      <audio class="sf-audio" controls style="width:100%;margin-top:8px" hidden></audio></div>
    <div class="sd-card"><div class="row" style="gap:8px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="sf-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="sf-tags" maxlength="200" placeholder="e.g. game, reward" style="width:100%"></label>
      <button type="button" class="sf-save">💾 Save to Catalog → Audios</button></div></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const read = () => {
    try { const o = JSON.parse(q(".sf-text").value); if (!o || typeof o !== "object" || Array.isArray(o)) throw new Error("not an object"); return o; }
    catch { toast("That isn't JSON text yet: it starts with { and has “name”: number pairs. Draw a random one to see how it looks."); return null; }
  };
  $$(".sf-make", root).forEach((b) => b.onclick = async () => {
    const d = await call("POST", "voice-studio/sfxr/make", { preset: b.dataset.p }).catch(() => null);
    if (!d || !root.isConnected) return;
    q(".sf-text").value = text(d.params);
    if (!q(".sf-name").value || q(".sf-name").dataset.auto === "1") { q(".sf-name").value = cat.presets.find((x) => x.id === b.dataset.p).name; q(".sf-name").dataset.auto = "1"; }
    q(".sf-hear").click();
  });
  q(".sf-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sf-pretty").onclick = () => { const o = read(); if (o) q(".sf-text").value = text(o); };
  q(".sf-hear").onclick = async (e) => {
    const o = read(); if (!o) return;
    e.target.disabled = true; q(".sf-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/sfxr/render", { params: o }).catch(() => null);
    e.target.disabled = false; q(".sf-state").textContent = "";
    if (!d || !root.isConnected) return;
    const au = q(".sf-audio"); au.hidden = false; au.src = "/" + d.url + "?t=" + Date.now(); au.play().catch(() => {});
    q(".sf-state").textContent = `${d.duration.toFixed(2)} s, ready`;
  };
  q(".sf-save").onclick = async (e) => {
    const o = read(); if (!o) return;
    const name = q(".sf-name").value.trim();
    if (!name) { toast("Give the sound a name first."); q(".sf-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/sfxr/save", { params: o, name, tags: q(".sf-tags").value.split(",").map((t) => t.trim()).filter(Boolean) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Audios (a sound effect)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
}

// Its own page, /addon/voice-studio (2026-12-03): in the studio, or on its own with start.sh (owner: "a completely
// start.sh based app": no separate page). A new voice, and the voices made here (Catalog → Audios, "user recording").
function voiceStudioPage(main) {
  const mine = (S.audio || []).filter((a) => (a.tags || []).includes("user recording")).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const fxs = (S.audio || []).filter((a) => a.recipe || a.sfxr).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const beds = (S.audio || []).filter((a) => a.music).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")));
  const alone = document.documentElement.classList.contains("alone");
  // (2026-12-19, owner) the Overview is one set of cards, like the Catalog's: search, Show (voices, music beds, sound effects), Sort, Contents
  const kindOf = (a) => (a.music ? "bed" : a.recipe || a.sfxr ? "fx" : "voice");
  // (2026-12-25, owner: "separate the voice studio current tabs into headings") in the studio its three kinds are three tools of the
  // Workshop's side column on this one page: voices, ?part=music and ?part=effects. On its own it shows them all, as before.
  const part = alone ? "" : { music: "bed", effects: "fx" }[view.part || new URLSearchParams(location.search).get("part")] || "voice";
  const items = [...new Map([...mine, ...beds, ...fxs].map((a) => [a.id, a])).values()].filter((a) => !part || kindOf(a) === part);
  const words = { voice: ["No voices yet: 🎙 Record a new voice.", "Search your voices…"], bed: ["No music beds yet: 🎼 Make a music bed.", "Search your music beds…"], fx: ["No sound effects yet: 🔊 Make a sound effect.", "Search your sound effects…"] }[part]
    || ["Nothing saved yet: 🎙 Record a new voice, 🎼 Make a music bed or 🔊 Make a sound effect.", "Search your voices and sounds…"];
  const card = (a) => { const k = kindOf(a); return `<div class="ws-card vsp-card" data-aud="${esc(a.id)}">
      <div class="ws-pic ws-audio" data-ct="preview"><audio controls preload="none" src="${esc(audUrl(a))}"></audio></div>
      <b class="ws-name" data-tip="${esc(a.name)}">${esc(a.name)}</b>
      <div class="muted ws-sub" data-ct="details">${k === "bed" ? `🎼 Music bed · ${esc(a.music.mood)} · ${esc(a.music.key)}` : k === "fx" ? `🔊 Sound effect · ${a.recipe ? `${a.recipe.layers.length} layer${a.recipe.layers.length === 1 ? "" : "s"}` : "sfxr text"}` : "🎙 Voice"} · ${secs(a.duration)} s</div>
      ${a.lyrics ? `<div class="muted ws-sub vsp-lyr" data-ct="lyrics">📜 ${esc(short(a.lyrics.replace(/\s+/g, " "), 140))}${a.words?.length ? ` · ${a.words.length} words timed` : ""}</div>` : ""}
      <div class="ws-acts">${k === "bed" ? `<button type="button" class="ghost small vsp-bed" data-aud="${esc(a.id)}" data-tip="Open its settings to change them: saved as a new bed, this one stays">🎼 Change</button>`
        : k === "fx" ? `<button type="button" class="ghost small vsp-fx" data-aud="${esc(a.id)}" data-tip="Open its recipe to change it: saved as a new sound, this one stays">🔊 Change</button>`
        : `<button type="button" class="ghost small vsp-edit" data-aud="${esc(a.id)}">🎙 Edit</button>`}</div>${ctWhen(a)}</div>`; };
  const list = workshopCards("voice-studio" + (part && part !== "voice" ? "-" + part : ""), items, { card, fields: [["preview", "Player"], ["details", "Kind, details and length"], ["lyrics", "Words (voices with lyrics)"]],
    filters: part ? null : { all: ["All", () => true], voice: ["Voices", (a) => kindOf(a) === "voice"], bed: ["Music beds", (a) => kindOf(a) === "bed"], fx: ["Sound effects", (a) => kindOf(a) === "fx"] },
    textOf: (a) => [a.name, a.lyrics, a.music?.mood, a.music?.key, ...(a.tags || [])].filter(Boolean).join(" "),
    empty: words[0], placeholder: words[1], wide: true });
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎙 Voice studio</h2><span class="row" style="gap:6px"><button type="button" class="vsp-new">🎙 Record a new voice</button><button type="button" class="ghost vsp-music" data-tip="Quiet music for under a voice, made on this Mac by code">🎼 Make a music bed</button><button type="button" class="ghost vsp-sfx" data-tip="A whoosh, a bell, a drum hit… built from layers of tone and noise on this Mac">🔊 Make a sound effect</button><button type="button" class="ghost vsp-sfxr" data-tip="A retro sound (coin, laser, explosion…) written as sfxr / jsfxr text: paste it, or draw a random one">📝 Sound from text</button><button type="button" class="ghost vsp-eq" data-tip="Shape any audio's sound (rumble, mud, presence, air): try the ready-made equalisers or make your own">🎚 Equaliser</button></span></div>
    <div class="muted" style="margin-top:6px">Record a voice live, take after take; join, split and trim the takes; clean them, change the voice, autotune it, add fades and sound effects. Everything runs on this Mac. ${alone ? "What you save is kept in this folder's user-data/ (its Catalog → Audios)." : "What you save goes to Catalog → Audios."}</div></div>
    <div class="card">${list.html}</div>`;
  list.wire();
  const KIND_OF = { "vsp-new": "voice", "vsp-eq": "voice", "vsp-music": "bed", "vsp-sfx": "fx", "vsp-sfxr": "fx" };
  if (part) for (const [c, k] of Object.entries(KIND_OF)) $("." + c, main).hidden = k !== part;   // (another part's button)
  const back = () => { refresh(true); };
  $(".vsp-music", main).onclick = () => musicBed({ saved: back });
  $(".vsp-sfx", main).onclick = () => soundMaker({ saved: back });
  $(".vsp-sfxr", main).onclick = () => sfxrMaker({ saved: back });
  $(".vsp-eq", main).onclick = () => equaliserDialog({ saved: back });
  $$(".vsp-fx", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud); if (a.sfxr) return sfxrMaker({ start: a.sfxr, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: back }); soundMaker({ start: a.recipe, name: `${short(a.name, 60)} (changed)`, title: `(a new sound; “${short(a.name, 40)}” stays)`, saved: back }); });
  $(".vsp-new", main).onclick = () => voiceStudio({ title: "a new voice", script: "", target: null, name: "My voice", saved: back });
  $$(".vsp-bed", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud); musicBed({ start: a.music, name: `${short(a.name, 60)} (changed)`, title: `(a new bed; “${short(a.name, 40)}” stays)`, saved: back }); });
  $$(".vsp-edit", main).forEach((b) => b.onclick = () => { const a = audioOf(b.dataset.aud);
    voiceStudio({ title: `“${short(a.name, 50)}” (a new voice; this one stays)`, script: "", target: null, name: `${short(a.name, 60)} (edited)`, start: [{ audio: a.id }], saved: back }); });
}

// What the studio's page calls (2026-12-03)
ADDONS["voice-studio"] = { open: voiceStudio, inline: voiceStudioInline, drop: vsInlineDrop, music: musicBed, sfx: soundMaker, sfxr: sfxrMaker, effectsDialog: voiceEffectsDialog, summary: vsFxSummary, page: voiceStudioPage,
  eq: equaliserDialog, eqOptions, eqName, eqLoad };   // (2026-12-18) the equaliser: its window, and what a video's Setup offers
