// ------------------------------------------------------------ Voice tuning (2026-12-31, owner: the Voice tab's drop-down "as cards from a new
// tab in the sound catalog, 'Voice Tuning'"). A tuning is a named set of the Voice and Clean tabs' settings: the ready-made ones (VS_PRESETS_NOW,
// studio/open.js) and yours (VS.mine, kept by the add-on). Here: every one as a card, hearing one, choosing one in the studio, and the window
// that makes or changes one. Its Catalog page is voice-tuning-catalog.js. Choosing one copies its settings: changing it later changes nothing
// that already has them.
const tuneName = (label) => String(label || "").replace(/^[^\p{L}\p{N}]+/u, "");   // the ready-made ones' names, without their picture
const tuneReady = () => VS_PRESETS_NOW().map(([id, label, voice, description, tags]) => ({ id, name: tuneName(label), voice, clean: {}, description, tags, builtin: true }));
const tuneAll = () => [...[...VS.mine].sort((a, b) => a.name.localeCompare(b.name)), ...tuneReady()];
const tuneOf = (id) => tuneAll().find((x) => x.id === id) || null;
/** What it does, in plain words: "3 semitones deeper · more bass" */
function tuneSays(x) {
  const v = { ...VS_VOICE0, ...(x.voice || {}) }, c = x.clean || {}, cleans = VS_CLEAN_ROWS.some(([k]) => c[k]) || (c.denoise && c.denoise !== "off"), more = (n, up, down) => !n ? "" : n > 0 ? up : down;
  return [v.pitch ? `${Math.abs(v.pitch)} semitone${Math.abs(v.pitch) === 1 ? "" : "s"} ${v.pitch > 0 ? "higher" : "deeper"}` : "", v.speed !== 1 ? `${v.speed}× speed` : "", more(v.bass, "more bass", "less bass"), more(v.treble, "clearer", "softer"),
    { room: "a room's echo", hall: "a hall's echo", cave: "a cave's echo" }[v.echo] || "", { radio: "like an old radio", telephone: "like a telephone", robot: "like a robot" }[v.look] || "",
    { soft: "gently autotuned", hard: "strongly autotuned" }[v.autotune] || "", cleans ? "cleaned" : ""].filter(Boolean).join(" · ") || "the voice as it is";
}
const tunePlay = () => `<button type="button" class="au-play tune-play" data-tip="Hear a voice with this tuning" aria-label="Hear a voice with this tuning">▶</button>`;

// ---- Hearing one: a few seconds of a voice, made with its settings on this Mac (ffmpeg), as the studio's own ▶ does.
const TUNE = { sound: "", heard: {} };   // sound: the voice sample or Library sound the Catalog page plays them on
const TUNE_LONGEST = 12;
/** The voice they are heard on: the one chosen, else a voice sample, else a voice in the Library: {audio, name, url, duration} or null */
function tuneSound() {
  const say = (x) => x && { audio: x.id, name: x.name, url: audUrl(x), duration: x.duration };
  return say(vsmOf(TUNE.sound) || audioOf(TUNE.sound) || vsmAll()[0] || (S.audio || []).find((a) => a.kind === "voice" && !a.hidden));
}
/** The studio's selected take, to hear them on; else the page's voice */
const tuneTake = () => { const p = VS.st?.pieces[VS.st.sel]; return !VS.fxOnly && p?.url ? p : tuneSound(); };
async function tuneHear(btn, x, sound, o = {}) {
  if (!sound) return toast("There is no voice to hear it on yet: add a voice sample in Catalog → Audio → Voice samples.");
  const from = sound.from || 0, to = Math.min(sound.to > 0 ? sound.to : sound.duration, from + TUNE_LONGEST);
  const piece = { ...(sound.piece ? { piece: sound.piece } : { audio: sound.audio }), name: String(sound.name || "").slice(0, 40), duration: sound.duration, ...(from ? { from } : {}), ...(to < sound.duration - 0.02 ? { to: +to.toFixed(2) } : {}),
    clean: { ...VS_CLEAN0, ...(x.clean || {}) }, voice: { ...VS_VOICE0, ...(x.voice || {}) } };
  const key = JSON.stringify(piece);
  if (!TUNE.heard[key]) {
    btn.disabled = true; btn.textContent = "…";
    const d = await askStudio("voice-studio/render", { pieces: [piece], finish: { fade_in: 0, fade_out: 0, gain: 0 }, sfx: [] }).catch(() => null);   // what went wrong is shown by askStudio
    btn.disabled = false; btn.textContent = "▶";
    if (!d?.url) return;
    TUNE.heard[key] = "/" + d.url.split("/").map(encodeURIComponent).join("/");
    if (!btn.isConnected) return;
  }
  playToggle("tune:" + key, TUNE.heard[key], { btn, group: $$(".tune-play", btn.closest("dialog") || $("#main")), tag: "pick", fail: "It has been cleared since: press ▶ again.", ...o });
}

// ---- Choosing one in the studio's Voice tab and in a voice card's Effects → its id, or null
function pickTuning(cur = "") {
  const card = (x) => `<div class="dl-card ${x.id === cur ? "on" : ""}" data-tune="${esc(x.id)}" tabindex="0" role="button" aria-pressed="${x.id === cur}"><div class="dl-top">${tunePlay()}<b class="dl-name">${esc(x.name)}</b></div>
    <p class="dl-words">${esc(x.description || "One of yours.")}</p><div class="dl-foot"><span class="muted dl-sound">${esc(tuneSays(x))}</span>${x.builtin ? "" : `<span class="badge ready">yours</span>`}</div></div>`;
  return pickDialog({ title: "Choose a voice tuning", over: true, items: tuneAll(), text: (x) => [x.name, x.description, tuneSays(x), ...(x.tags || [])].join(" "), key: "tune",
    draw: (xs) => `<div class="dl-grid">${xs.map(card).join("")}</div>`,
    body: (list) => `<div class="row" style="gap:8px;margin-top:6px"><input data-pk-q type="search" placeholder="Search…" style="flex:1">${fromCatalog("voice-tuning")}</div><div style="margin-top:8px" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    onDone: () => listenStop("pick"),
    pick: (id, e, ctx) => { const b = e.target.closest(".tune-play"); return b ? tuneHear(b, tuneOf(id), tuneTake()) : ctx.finish(id); } });
}
/** Puts one on the selected take (yours sets its cleaning too) */
function tuneSet(root, id) {
  const cur = VS.st.pieces[VS.st.sel], x = tuneOf(id); if (!cur || !x) return;
  vsSnap();
  cur.voice = { ...VS_VOICE0, ...(x.voice || {}) }; cur.preset = x.id;
  if (!x.builtin) { cur.clean = { ...VS_CLEAN0, ...(x.clean || {}) }; cur.mine = x.id; }
  vsChanged(root);
}

// ---- The window that makes or changes one: the studio's own Voice and Clean tabs. x: the one to change, or what a new one starts from.
function tuneDialog(x = null, { copy = false } = {}) {
  vsInlineDrop();
  const isNew = !x || copy, blank = { fade_in: 0, fade_out: 0, gain: 0 };
  VS.fxOnly = VS.tuning = true; VS.opts = { target: null, script: "" };
  VS.st = { pieces: [{ name: x?.name || "", clean: { ...VS_CLEAN0, ...(x?.clean || {}) }, voice: { ...VS_VOICE0, ...(x?.voice || {}) }, preset: "", url: "", duration: 1 }], sel: 0, finish: blank, sfx: [] };
  VS.hist = []; VS.fut = []; VS.tab = "voice"; VS.preview = null; VS.naming = null;
  modal(`<div class="vs vs-fx"><h2>${isNew ? copy ? `New tuning, from “${esc(x.name)}”` : "A new voice tuning" : `Edit “${esc(x.name)}”`}</h2>
    <section class="card vs-polish"><div class="vs-ptabs" role="tablist"></div><div class="vs-pbody"></div>
      <div class="row tune-try">${tunePlay()}<span class="muted">Hear it as it is now, on <b class="tune-on"></b></span></div></section>
    ${detailsBoard({ name: isNew ? copy ? `My ${x.name.toLowerCase()}`.slice(0, 40) : "" : x.name, namePlaceholder: "e.g. Grandmother on the phone", nameMax: 40, about: x?.description || "", aboutHint: "what it does to a voice, and when to use it", aboutMax: 300, tags: (x?.tags || []).join(", ") })}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim(); if (!name) { toast("Give it a name first"); return false; }
    const d = await call("POST", "voice-studio/voices", { ...(isNew ? {} : { id: x.id }), name, description: String(fd.get("description") || "").trim(), tags: String(fd.get("tags") || "").split(",").map((t) => t.trim()).filter(Boolean), ...vsMineBody(VS.st.pieces[0]) }).catch(() => null);
    if (d) { VS.mine = d.voices; toast(`Saved “${name}”`); setTimeout(() => { if (onCatalog() && catalogNow() === "voice-tuning") renderVoiceTuning(); }); }
    return !!d;
  }, { cls: "wide", onClose: () => { VS.fxOnly = VS.tuning = false; listenStop("pick"); } });
  const root = $("#modal-body");
  $(".tune-on", root).textContent = tuneSound()?.name || "a voice sample";
  $(".tune-try .tune-play", root).onclick = (e) => tuneHear(e.currentTarget, vsMineBody(VS.st.pieces[0]), tuneSound());
  wireTagEditors(root); wireVoiceStudio(root);
}
