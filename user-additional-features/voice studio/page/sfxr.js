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
// a kind's picture: how loud it is over time and whether it climbs or falls, as bars, in its own colour
const SF_PIC = { coin: ["#d6a021", (x) => [x < .3 ? .5 : 1 - x, x < .3 ? .2 : -.35]], laser: ["#8d6bd6", (x) => [1 - x * .85, x * .5 - .3]], explosion: ["#d9573f", (x) => [Math.pow(1 - x, .8) * (.6 + .4 * Math.abs(Math.sin(x * 60))), 0]],
  powerup: ["#2fae7a", (x) => [.35 + x * .6, .35 - x * .6]], hit: ["#e0823a", (x) => [Math.pow(1 - x, 2.500), 0]], jump: ["#5b8def", (x) => [x > .75 ? (1 - x) * 3 : .7, .35 - x * .7]], blip: ["#7a8799", (x) => [x > .35 && x < .62 ? .8 : .06, 0]] };
const sfPicture = (id) => { const [c, at] = SF_PIC[id] || SF_PIC.hit; return `<svg viewBox="0 0 120 40" aria-hidden="true" style="color:${c}"><g fill="currentColor">${Array.from({ length: 30 }, (_, i) => { const [loud, up] = at(i / 29), h = Math.max(1.500, loud * 26); return `<rect x="${i * 4 + .5}" y="${(20 + up * 20 - h / 2).toFixed(1)}" width="2.600" height="${h.toFixed(1)}" rx="1.300"/>`; }).join("")}</g></svg>`; };
// the numbers people change most, as sliders beside the text (each writes its number into the text)
const SF_WAVES = [[0, "Square", "buzzy"], [1, "Saw", "bright"], [2, "Sine", "soft"], [3, "Noise", "hiss"]];
const SF_SLIDERS = [{ k: "p_base_freq", label: "Pitch", lo: 0, hi: 1, ends: ["deep", "high"], def: 0.3 }, { k: "p_freq_ramp", label: "Slide", lo: -1, hi: 1, ends: ["falls", "climbs"], def: 0 },
  { k: "p_env_sustain", label: "Holds", lo: 0, hi: 1, ends: ["short", "long"], def: 0.3 }, { k: "p_env_decay", label: "Fades away", lo: 0, hi: 1, ends: ["quickly", "slowly"], def: 0.4 },
  { k: "p_env_punch", label: "Punch", lo: 0, hi: 1, ends: ["soft", "hard"], def: 0 }, { k: "sound_vol", label: "Volume", lo: 0, hi: 1, ends: ["quiet", "loud"], def: 0.5 }].map((f) => ({ ...f, step: 0.01, unit: "", scale: "lin" }));
async function sfxrMaker(opts = {}) {
  const cat = await sfLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const text = (o) => JSON.stringify(o, null, 2);
  modal(`<h2>Sound from text${opts.title ? ` ${esc(opts.title)}` : ""} ${help("Retro sound effects (coins, lasers, explosions, power-ups, hits, jumps) written as sfxr / jsfxr text: a small list of named numbers. Paste yours (or ask an AI agent for “jsfxr parameters”), or have a random one drawn. It is only parameters: the studio checks each one and makes the sound itself, so nothing can run. Bells, whooshes and beds are better in Make a sound effect.")}</h2>
    <h3 class="sd-h">Draw a random one <span class="muted sd-sub">press again for another</span></h3>
    <div class="sx-starts" data-nodirty>${cat.presets.map((x) => `<button type="button" class="sx-start sf-make" data-p="${esc(x.id)}" aria-pressed="false" data-tip="${esc(x.about)} A new random one each press">${sfPicture(x.id)}<b>${esc(x.name)}</b></button>`).join("")}</div>
    <div class="sd-card" data-nodirty>${sdPlayerHtml("sf-hear")}<div class="muted sf-state" role="status"></div></div>
    <div class="sf-two">
      <div class="sd-card"><h3 class="sd-h">Shape it</h3><div class="sf-waves" role="group" aria-label="Kind of tone">${SF_WAVES.map(([n, l, say]) => `<button type="button" class="sf-wave" data-w="${n}" aria-pressed="false"><b>${l}</b><small class="muted">${say}</small></button>`).join("")}</div><div class="sf-sls"></div></div>
      <div class="sd-card sf-textcard"><div class="row between" style="gap:8px"><h3 class="sd-h" style="margin:0">The text ${help("The sound as text, to paste, copy or change. wave_type 0 is square, 1 saw, 2 sine, 3 noise. The p_… values run 0 to 1 (some -1 to 1). Anything you leave out is neutral. The sliders change it for you.")}</h3><button type="button" class="ghost small sf-pretty" data-tip="One number on each line">Tidy the text</button></div>
        <textarea class="sf-text" rows="14" spellcheck="false" aria-label="The sound as text" placeholder='{"wave_type": 0, "p_base_freq": 0.5, "p_env_decay": 0.3}'>${esc(opts.start ? text(opts.start) : "")}</textarea></div></div>
    ${detailsBoard({ name: opts.name || "", nameCls: "sf-name", namePlaceholder: "Name this sound", tags: "", note: "Saved in the library's Audios as a sound effect.", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="sf-save" data-tip="Keeps it with your audios in the library: any video can use it, as music, a voice or a sound effect">Save to library</button>` })}`, () => true, { cls: "wide xwide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c); wireTagEditors(root); sdEnter(root);
  const look = () => { try { const o = JSON.parse(q(".sf-text").value); return o && typeof o === "object" && !Array.isArray(o) ? o : null; } catch { return null; } };
  const read = () => { const o = look(); if (!o) toast("That isn't JSON text yet: it starts with { and has “name”: number pairs. Draw a random one to see how it looks."); return o; };
  let made = "", asked = 0;
  // ---- hearing it: made unless this very text is already made (only the last press plays)
  const hear = async () => {
    const o = read(); if (!o) return;
    const now = JSON.stringify(o), n = ++asked;
    q(".sf-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/sfxr/render", { params: o }).catch(() => null);
    if (n !== asked || !root.isConnected || !$("#modal").open) return;
    q(".sf-state").textContent = "";
    if (d) { made = now; player.load(`/${d.url}?t=${Date.now()}`, d.duration, true); }
  };
  const player = sdPlayer(root, () => { const o = look(); if (made && o && JSON.stringify(o) === made) return true; hear(); return false; });
  const stale = () => { if (made) { made = ""; player.clear("changed"); } q(".sd-play").disabled = false; };
  // ---- the sliders and the text show the same sound
  const panel = () => {
    const o = look() || {}, wave = Number(o.wave_type) || 0;
    $$(".sf-wave", root).forEach((b) => b.setAttribute("aria-pressed", String(Number(b.dataset.w) === wave)));
    sdRedraw(q(".sf-sls"), SF_SLIDERS.map((f) => sdSlider(f, Number.isFinite(Number(o[f.k] ?? NaN)) ? Number(Number(o[f.k]).toFixed(2)) : f.def)).join(""));
    sdSliders(q(".sf-sls"), SF_SLIDERS, (f, v, done) => put(f.k, v, done));
  };
  const put = (k, v, done) => {
    if (q(".sf-text").value.trim() && !look()) return read();   // text being written that isn't whole yet: not written over
    q(".sf-text").value = text({ ...(look() || {}), [k]: v }); stale();
    if (done) hear();
  };
  $$(".sf-wave", root).forEach((b) => b.onclick = () => { put("wave_type", Number(b.dataset.w), true); panel(); });
  $$(".sf-make", root).forEach((b) => b.onclick = async () => {
    const d = await call("POST", "voice-studio/sfxr/make", { preset: b.dataset.p }).catch(() => null);
    if (!d || !root.isConnected) return;
    $$(".sf-make", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-pressed", String(x === b)); });
    q(".sf-text").value = text(d.params); stale(); panel();
    if (!q(".sf-name").value || q(".sf-name").dataset.auto === "1") { q(".sf-name").value = cat.presets.find((x) => x.id === b.dataset.p).name; q(".sf-name").dataset.auto = "1"; }
    hear();
  });
  q(".sf-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sf-text").oninput = () => { stale(); if (look()) panel(); };
  q(".sf-pretty").onclick = () => { const o = read(); if (o) q(".sf-text").value = text(o); };
  panel(); player.clear("nothing yet"); q(".sd-play").disabled = false;
  q(".sf-save").onclick = async (e) => {
    const o = read(); if (!o) return;
    const name = q(".sf-name").value.trim();
    if (!name) { toast("Give the sound a name first."); q(".sf-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/sfxr/save", { params: o, name, tags: detailsOf(root).tags }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in the library's Audios (a sound effect)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
}

// Its own page, /addon/voice-studio (2026-12-03): in the studio, or on its own with start.sh (owner: "a completely
// start.sh based app": no separate page). A new voice, and the voices made here (Library → Audios, "user recording").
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
    <div class="muted" style="margin-top:6px">Record a voice live, take after take; join, split and trim the takes; clean them, change the voice, autotune it, add fades and sound effects. Everything runs on this Mac. ${alone ? "What you save is kept in this folder's user-data/ (its Library → Audios)." : "What you save goes to Library → Audios."}</div></div>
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
