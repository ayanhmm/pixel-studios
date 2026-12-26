// ---- the polish tabs
// (2026-12-24, owner) the studio's top-level sections: Recording (the recorder, its words, the takes and clips), Clean, Voice, Sound effects
// and Finish; its name and tags are the section at the bottom (2026-12-26, owner). Clean to Finish are the polish tabs; VS.page says which of Recording / polish shows.
function vsPages(root) {
  const bar = $(".vs-pagebar", root);
  if (!bar) return;
  const st = VS.st, page = VS.page || "rec", cur = page === "polish" ? VS.tab : page;
  // (2026-12-26, owner) the same tab strip as the drawing desk's window (tabBar, imp-tabs dc-tabs): one place draws them
  bar.innerHTML = tabBar([["rec", `Recording${st.pieces.length ? ` · ${st.pieces.length}` : ""}`, 'data-vpage="rec"'], ["clean", "Clean", 'data-vst="clean"'], ["voice", "Voice", 'data-vst="voice"'],
    ["sfx", `Sound effects${st.sfx.length ? ` · ${st.sfx.length}` : ""}`, 'data-vst="sfx"'], ["finish", "Finish", 'data-vst="finish"']], cur,
    { attr: "vtab", cls: "imp-tabs dc-tabs", label: "The voice studio's sections" });
  $$(".vs-page", root).forEach((p) => { p.hidden = p.dataset.page !== page; });
  if (page === "rec" && root.dataset.vsShown !== "rec") vsTakes(root);   // its waves are drawn at their width once they show
  root.dataset.vsShown = page;
}
function vsPolish(root) {
  vsPages(root);
  if (VS.fxOnly && !["clean", "voice"].includes(VS.tab)) VS.tab = "voice";   // the Effects pop-up: Clean and Voice only
  const st = VS.st, t = VS.tab, cur = st.pieces[st.sel];
  $(".vs-ptabs", root).innerHTML = [["clean", "✨ Clean"], ["voice", "🎭 Voice"], ...(VS.fxOnly ? [] : [["sfx", `🔊 Sound effects${st.sfx.length ? ` · ${st.sfx.length}` : ""}`], ["finish", "🎚 Finish"]])].map(([k, l]) => `<button type="button" role="tab" class="re-tab ${t === k ? "on" : ""}" aria-selected="${t === k}" data-vst="${k}">${l}</button>`).join("");
  const c = cur?.clean || VS_CLEAN0, v = cur?.voice || VS_VOICE0, f = st.finish, sfxA = sfxAudio().filter((a) => a.kind === "effect" || a.kind !== "voice");
  // a slider: its name and number on top, the words of its two ends below
  const sl = (cls, label, min, max, step, val, unit, tip, ends) => `<div class="vs-sl"><div class="vs-sl-top"><label>${label}${tip ? ` ${help(tip)}` : ""}</label></div><input type="range" class="${cls}" min="${min}" max="${max}" step="${step}" value="${val}" aria-label="${label}"><span class="vs-v">${val}${unit}</span>${ends ? `<div class="vs-ends"><span>${ends[0]}</span><span>${ends[1]}</span></div>` : ""}</div>`;
  const forTake = ["clean", "voice"].includes(t), whose = VS.fxOnly ? `<div class="vs-for"><span class="muted" style="font-size:12px">Put on every voice made with “${esc(cur?.name || "")}”, after it's made.</span></div>` : forTake ? (cur ? `<div class="vs-for"><span>Settings for</span><select class="vs-forsel" aria-label="Which take">${st.pieces.map((p, i) => `<option value="${i}" ${i === st.sel ? "selected" : ""}>${esc(p.name || `Take ${i + 1}`)}</option>`).join("")}</select>
      ${st.pieces.length > 1 ? `<button type="button" class="ghost small vs-same" data-tip="Give every take this one's cleaning and voice">⧉ Same for every take</button>` : ""}<span class="muted" style="font-size:12px">each take has its own cleaning and voice</span></div>` : `<div class="vs-empty"><span class="vs-empty-ic">${lineIcon("sound", 26)}</span><b>Record a take first</b><span>Each take has its own cleaning and voice.</span></div>`)
    : `<div class="vs-for"><span class="muted" style="font-size:12px">For the whole voice (all the takes together).</span></div>`;
  $(".vs-pbody", root).innerHTML = whose + (forTake && !cur ? "" : t === "clean" ? `<div class="vs-oneclick"><div><b>Clean it in one press</b><span class="muted">Turns on the usual ones for a voice recorded at a desk.</span></div><button type="button" class="vs-autoclean">Make it clean</button></div>
      <div class="vs-switches">${VS_CLEAN_ROWS.map(([k, l, tip]) => `<label class="vs-switch"><input type="checkbox" data-vc="${k}" ${c[k] ? "checked" : ""}><span><b>${l}</b><small class="muted">${tip}</small></span></label>`).join("")}
        <div class="vs-switch vs-noise ${c.denoise !== "off" ? "on" : ""}"><span><b>Remove background noise</b><small class="muted">Takes out steady noise: fans, hiss, a room's hum. Strong removes more, and may sound a little thin.</small></span>
          <span class="row" style="gap:4px;flex-wrap:nowrap">${["off", "light", "strong"].map((k) => `<button type="button" class="tog small vs-dn" data-dn="${k}" aria-pressed="${c.denoise === k}">${k[0].toUpperCase() + k.slice(1)}</button>`).join("")}</span></div></div>`
    : t === "voice" ? vsVoicePick(cur) + `
      <div class="vs-sls">${sl("vs-pitch", "Pitch", -12, 12, 1, v.pitch, " semitones", "Higher or deeper, keeping its speed (and its own character: formants kept).", ["deeper", "higher"])}${sl("vs-speed", "Speed", 0.5, 2, 0.05, v.speed, "×", "Faster or slower, keeping its pitch.", ["slower", "faster"])}
        ${sl("vs-bass", "Bass", -10, 10, 1, v.bass, " dB", "Warmth: more or less of the low part of the voice.", ["thinner", "warmer"])}${sl("vs-treble", "Treble", -10, 10, 1, v.treble, " dB", "Clarity: more or less of the high part.", ["softer", "clearer"])}</div><div class="ss-grid vs-more">
        <label>Echo</label><select class="vs-echo">${[["none", "None"], ["room", "A room"], ["hall", "A hall"], ["cave", "A cave"]].map(([k, l]) => `<option value="${k}" ${v.echo === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Autotune ${help("Moves the voice onto the notes of a key, the way singers are tuned: Soft keeps it natural (it glides and corrects most of the way), Hard snaps to each note (the robotic sound). “Find it” works out the take's key (and whether it's major or minor) from the notes it sings most, and the result says which key it found. Or pick the key and scale of the music under it, or Chromatic for every note. Light: it finds the pitch every 20 ms and shifts it, no AI model.")}</label>
        <span class="row" style="gap:6px;flex-wrap:wrap">${["off", "soft", "hard"].map((k) => `<button type="button" class="tog small vs-at" data-at="${k}" aria-pressed="${(v.autotune || "off") === k}">${k[0].toUpperCase() + k.slice(1)}</button>`).join("")}
          <select class="vs-key" aria-label="Key" style="width:auto" ${(v.autotune || "off") === "off" || v.scale === "chromatic" ? "disabled" : ""}><option value="auto" ${(v.key || "auto") === "auto" ? "selected" : ""}>Key: find it</option>${VS_KEYS.map((k) => `<option ${v.key === k ? "selected" : ""}>${k}</option>`).join("")}</select>
          <select class="vs-scale" aria-label="Scale" style="width:auto" ${(v.autotune || "off") === "off" ? "disabled" : ""}>${[["auto", "Major or minor: find it"], ["major", "Major"], ["minor", "Minor"], ["chromatic", "Chromatic (every note)"]].map(([k, l]) => `<option value="${k}" ${(v.scale || "auto") === k ? "selected" : ""}>${l}</option>`).join("")}</select></span>
        <label>Sounds like</label><select class="vs-look">${[["none", "Itself"], ["radio", "An old radio"], ["telephone", "A telephone"], ["robot", "A robot"]].map(([k, l]) => `<option value="${k}" ${v.look === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        ${VS.fxOnly ? `<label>Equaliser ${help("(2026-12-18) The voice through one of the equalisers too: a ready-made one or yours (made in Voice studio → 🎚 Equaliser).")}</label><select class="vs-fxeq">${eqOptions(cur?.eq)}</select>` : ""}</div>`
    : t === "sfx" ? `<div class="muted" style="font-size:12px;margin-bottom:6px">Sound effects from Library → Audios, each at a moment of the voice (seconds from its start).</div>
      <div class="vs-sfx">${st.sfx.map((x, i) => `<div class="vs-sfx-row" data-i="${i}"><select class="vs-sa">${sfxA.map((a) => `<option value="${esc(a.id)}" ${a.id === x.audio ? "selected" : ""}>${a.kind === "effect" ? "🔊" : "🎵"} ${esc(a.name)}</option>`).join("")}</select>
          <label>At <input type="number" class="vs-sat" min="0" max="600" step="any" value="${x.at ?? 0}"> s</label><label>Volume <input type="number" class="vs-svol" min="0" max="300" step="any" value="${x.volume ?? 70}"> %</label>
          <button type="button" class="small icon-only vs-splay" aria-label="Listen" data-tip="Listen">▶</button><button type="button" class="mini-btn vs-sdel" aria-label="Take it out" data-tip="Take it out">${ICON.cross}</button></div>`).join("") || `<div class="muted" style="font-size:12px">None yet.</div>`}</div>
      ${st.sfx.length >= 12 ? "" : `<button type="button" class="ghost small vs-sadd" style="margin-top:6px" ${sfxA.length ? "" : `disabled data-tip="Add sound effects in Library → Audios first"`}>＋ A sound effect</button>`}`
    : `<div class="vs-sls">${sl("vs-fin", "Fade in", 0, 5, 0.1, f.fade_in, " s")}${sl("vs-fout", "Fade out", 0, 5, 0.1, f.fade_out, " s")}${sl("vs-gain", "Louder or softer", -12, 12, 1, f.gain, " dB", "After everything else. A limiter keeps the loudest moments from clipping either way.", ["softer", "louder"])}</div><div class="ss-grid vs-more">
        <label>Equaliser ${help("(2026-12-18) The whole voice through an equaliser, before the gain: pick a ready-made one or yours, then drag its curve here to change it.")}</label><select class="vs-eq">${eqOptions(st.eq, { custom: true })}</select></div><div class="vs-eqed" style="margin-top:8px"></div>`);
  if (t === "finish" && st.eq && st.eq !== "off") vsEqMount(root);
}

// (2026-12-18) the Finish tab's equaliser: its curve, changed here (then it's this voice's own settings)
function vsEqMount(root) {
  const host = $(".vs-eqed", root); if (!host) return;
  const st = VS.st;
  let last = 0;
  eqEditor(host, typeof st.eq === "object" ? st.eq : eqOf(st.eq), (e) => {
    if (Date.now() - last > 700) { vsSnap(); vsUndoBtns(root); }   // (2026-12-25) one undo step for each drag or edit of the curve: ↶ used to skip it
    last = Date.now();
    st.eq = { bands: e.bands.map((b) => ({ ...b })), gain: e.gain };
    const sel = $(".vs-eq", root);
    if (sel && sel.value !== "custom") { if (!sel.querySelector('option[value="custom"]')) sel.insertAdjacentHTML("afterbegin", `<option value="custom">Your own settings (not saved)</option>`); sel.value = "custom"; }
    vsDirty(); vsResultNote(root);
  });
  // (2026-12-25, owner) keep this curve as an equaliser of your own (the list above, the equaliser tool and a video's Setup all offer it)
  if (!$(".vs-eq-keep", root)) host.insertAdjacentHTML("afterend", `<div class="row vs-eq-keep" style="gap:6px;flex-wrap:wrap;margin-top:6px"><input class="vs-eq-name" maxlength="40" placeholder="Name this equaliser" style="width:200px" aria-label="Name for the equaliser"><button type="button" class="ghost small vs-eq-save" data-tip="Keep this curve as one of your own equalisers (★ Yours)">★ Save as my equaliser</button></div>`);
  $(".vs-eq-save", root).onclick = async () => {
    const name = $(".vs-eq-name", root).value.trim();
    if (!name) { toast("Give the equaliser a name."); $(".vs-eq-name", root).focus(); return; }
    const cur = typeof st.eq === "object" ? st.eq : eqOf(st.eq);
    const d = await call("POST", "voice-studio/eq/presets", { name, bands: cur.bands, gain: cur.gain }).catch(() => null);
    if (!d) return;
    await eqLoad(true);
    st.eq = d.equaliser.id;
    const sel = $(".vs-eq", root); if (sel) sel.innerHTML = eqOptions(st.eq, { custom: true });
    toast(`“${name}” is one of your equalisers now (★ Yours)`);
    vsDirty(); vsResultNote(root);
  };
}

// (2026-12-08, owner) the Voice tab's voices as a dropdown (the ready-made ones, then yours; searchable when long, like
// the site's other dropdowns), and saving the take's settings as a voice of your own, renaming, updating or deleting it
function vsVoicePick(cur) {
  const mine = vsMineOf(cur?.mine) || vsMineOf(cur?.preset), nm = VS.naming, my = [...VS.mine].sort((a, b) => a.name.localeCompare(b.name));
  return `<div class="vs-vpick"><div class="ss-grid"><label>Voice ${help("A ready-made voice sets the Voice tab's settings below. Yours (★) are your own: set the sliders and switches, then ＋ Save as my voice; one of yours sets the Clean tab too. Picking one copies its settings onto this take, so changing it later doesn't change takes or voice cards already set.")}</label>
      <select class="vs-preset" aria-label="Voice">${cur?.preset ? "" : `<option value="" selected>Your own settings (not saved as a voice)</option>`}
        <optgroup label="Ready-made">${VS_PRESETS.map(([k, l]) => `<option value="${k}" ${cur?.preset === k ? "selected" : ""}>${l}</option>`).join("")}</optgroup>
        ${my.length ? `<optgroup label="Yours">${my.map((v) => `<option value="${esc(v.id)}" ${cur?.preset === v.id ? "selected" : ""}>★ ${esc(v.name)}</option>`).join("")}</optgroup>` : ""}</select></div>
    <div class="row vs-mine-btns" style="gap:6px;flex-wrap:wrap;margin-top:6px">
      <button type="button" class="ghost small vs-mine-new" data-tip="Keep this take's Voice and Clean settings as a voice of your own, in this list">＋ Save as my voice</button>
      ${mine ? `<span class="muted" style="font-size:12px">★ ${esc(mine.name)}:</span><button type="button" class="ghost small vs-mine-upd" data-tip="Give “${esc(mine.name)}” this take's settings as they are now">💾 Update it</button><button type="button" class="ghost small vs-mine-ren">✎ Rename</button><button type="button" class="ghost small vs-mine-del" aria-label="Delete ${esc(mine.name)}">🗑 Delete</button>` : ""}</div>
    ${nm ? `<div class="row vs-mine-name" style="gap:6px;margin-top:6px"><input class="vs-mine-in" maxlength="40" placeholder="Its name, e.g. My narrator" aria-label="The voice's name" value="${esc(nm.mode === "rename" ? vsMineOf(nm.id)?.name || "" : "")}" style="flex:1">
      <button type="button" class="small vs-mine-ok">${nm.mode === "rename" ? "✎ Rename" : "＋ Save"}</button><button type="button" class="ghost small vs-mine-no">Cancel</button></div>` : ""}</div>`;
}
const vsMineBody = (cur) => { const fx = tidyEffects({ clean: cur.clean, voice: cur.voice }) || {}; return { clean: fx.clean || {}, voice: fx.voice || {} }; };
async function vsMineDo(root, what) {
  const cur = VS.st.pieces[VS.st.sel]; if (!cur) return;
  const mine = vsMineOf(cur.mine) || vsMineOf(cur.preset);   // the one of yours it was set from (this time, or when it was saved)
  if (what === "new" || what === "ren") { VS.naming = what === "new" ? { mode: "new" } : { mode: "rename", id: mine?.id }; vsPolish(root); const box = $(".vs-mine-in", root); box?.focus(); box?.select(); return; }   // (renaming: its name picked, so typing replaces it)
  if (what === "no") { VS.naming = null; return vsPolish(root); }
  let d = null;
  if (what === "ok") {
    const name = $(".vs-mine-in", root)?.value.trim(); if (!name) return toast("Give it a name.");
    d = await call("POST", "voice-studio/voices", VS.naming?.mode === "rename" ? { id: VS.naming.id, name } : { name, ...vsMineBody(cur) }).catch(() => null);
    if (!d) return;
    if (VS.naming?.mode !== "rename") { cur.mine = cur.preset = d.voice.id; vsDirty(); }
    toast(VS.naming?.mode === "rename" ? `Renamed: “${name}”` : `“${name}” is one of your voices now`);
    VS.naming = null;
  } else if (what === "upd" && mine) {
    d = await call("POST", "voice-studio/voices", { id: mine.id, ...vsMineBody(cur) }).catch(() => null);
    if (!d) return;
    cur.preset = mine.id; toast(`“${mine.name}” has these settings now`);
  } else if (what === "del" && mine) {
    if (!confirm(`Delete your voice “${mine.name}”? Takes and voice cards that use its settings keep them.`)) return;
    d = await call("DELETE", `voice-studio/voices/${encodeURIComponent(mine.id)}`).catch(() => null);
    if (!d) return;
    VS.st.pieces.forEach((p) => { if (p.preset === mine.id) p.preset = ""; if (p.mine === mine.id) p.mine = null; });
    toast(`Deleted “${mine.name}”`);
  }
  if (d) VS.mine = d.voices || VS.mine;
  vsChanged(root);
}

