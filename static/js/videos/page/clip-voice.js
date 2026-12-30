// (2026-12-08) one list of the scene's voices: \`first\` is voice 1 (the scene's own, voiceBox), then the pieces after it
function voiceMoreBox(r, c, one) {
  const list = c.voice_more || [], auds = (S.audio || []).filter((a) => a.kind === "voice" || list.some((x) => x.audio === a.id));
  const t = tplOf(c.template_effective), st = sceneParts(r, c)?.settings || {}, needs = t?.needs || { characters: 2 };
  const words = (c.voice?.words || []).map((w) => w.word || w.text || "").filter(Boolean);
  const groups = t ? sfxMoments(st, needs, words.length ? words : String(c.narration || "").split(/\s+/).filter(Boolean), variantMoments(r, c), c.time_marks || {}) : [["The scene", [["start", "When the scene starts"]]]];   // not a template's: no moments to know (voiceChain)
  const row = (x, k) => { const after = !x.start || x.start === "after", known = after || groups.some(([, xs]) => xs.some(([w]) => w === x.start));
    const w = vmWays(r, c, k, x);
    return `<div class="vm-row" data-k="${k}"><div class="row" style="gap:6px;flex-wrap:wrap;align-items:center">
      <span class="vm-n">${k + 2}</span>
      <select class="vm-audio" aria-label="Its audio" style="width:auto;max-width:260px">${auds.some((a) => a.id === x.audio) ? "" : `<option value="" selected disabled>⚠ Its audio is gone (Recently deleted?)</option>`}${auds.map((a) => `<option value="${esc(a.id)}" ${a.id === x.audio ? "selected" : ""}>${esc(a.name)} · ${esc(secs(a.duration || 0))} s</option>`).join("")}</select>
      <button type="button" class="mini-btn vm-play" data-tip="Listen" aria-label="Listen">▶</button><span class="grow"></span>
      <button type="button" class="mini-btn vm-del" data-tip="Take this piece off" aria-label="Take this piece off">${ICON.cross}</button></div>
      <div class="row" style="gap:6px;flex-wrap:wrap;align-items:center;margin-top:4px">
      <label class="act-l">Starts <select class="vm-start" aria-label="When it starts"><optgroup label="This voice"><option value="after" ${after ? "selected" : ""}>When the one before ends</option></optgroup>${known ? "" : `<option value="${esc(x.start)}" selected>${esc(x.start)}</option>`}${groups.map(([g, xs]) => `<optgroup label="${esc(g)}">${optionList(xs, x.start)}</optgroup>`).join("")}</select></label>
      <label class="mo-n">${after ? "gap" : "plus"} <input type="number" class="vm-off" min="${after ? 0 : -5}" max="30" step="0.1" value="${x.offset ?? 0}" style="width:70px"> s</label></div>
      <input class="vm-text" maxlength="600" value="${esc(x.text || "")}" placeholder="What it says (for the captions; empty = the mouth only)" aria-label="What it says" style="margin-top:4px">
      ${x.text && !x.words ? `<div class="muted" style="font-size:var(--size-small)">Its words are spread over it (not timed).</div>` : ""}${w.tools}${voWays(w.tabs, true)}${w.pane}</div>`; };
  const draft = VM_DRAFT[c.id], dw = draft ? vmWays(r, c, list.length, draft, true) : null, draftRow = draft ? `<div class="vm-row" data-k="${list.length}" data-draft="1"><div class="row" style="gap:6px;align-items:center"><span class="vm-n">${list.length + 2}</span><b class="grow" style="font-size:var(--size-note)">New voice piece</b>
      <button type="button" class="mini-btn vm-undraft" data-tip="Don't add it" aria-label="Don't add it">${ICON.cross}</button></div>
      <input class="vm-text" maxlength="600" value="${esc(draft.text || "")}" placeholder="What it says (to make it from, and for the captions)" aria-label="What it says" style="margin-top:4px">
      <div class="muted" style="font-size:var(--size-small);margin-top:2px">Give it its voice: make it, upload it or record it. It starts when the one before ends (change that once it's added).</div>${voWays(dw.tabs, false)}${dw.pane}</div>` : "";
  // (2026-12-24, owner) the voices are cards down the left (five show, the rest scroll); the one picked has its ways along the top of the right side
  const first = typeof one === "string" ? { detail: one } : one, n = list.length + (draft ? 1 : 0) + 1, sel = Math.min(VO_SEL[c.id] ?? 0, n - 1);
  const card = (i, name, meta) => `<button type="button" class="vo-card ${i === sel ? "on" : ""}" data-i="${i}" aria-pressed="${i === sel}"><span class="vm-n">${i + 1}</span><span class="vo-cn"><b>${esc(name)}</b><span class="muted">${esc(meta)}</span></span></button>`;
  const cards = [card(0, first.name || "The scene's voice", first.meta || "none yet"), ...list.map((x, k) => { const a = (S.audio || []).find((y) => y.id === x.audio); return card(k + 1, a?.name || "⚠ Its audio is gone", `${a?.duration ? secs(a.duration) + " s · " : ""}${x.text ? short(x.text, 30) : "a voice piece"}`); }), ...(draft ? [card(list.length + 1, "New voice piece", "not made yet")] : [])];
  const shown = sel === 0 ? first.detail : sel <= list.length ? row(list[sel - 1], sel - 1) : draftRow;
  const more = `<div class="row" style="gap:6px;margin-top:6px;align-items:center">${list.length + (draft ? 1 : 0) < VM_MAX ? `<button type="button" class="ghost small vm-add" data-tip="Another voice after the scene's (up to ${VM_MAX}): one of your audios, or made, uploaded or recorded for it">＋ Another voice piece</button>` : ""} ${help("Other audios after the scene's voice: each one of your audios (Catalog → Audios, voiceovers first), starting when the one before ends (plus a gap) or at a moment of the scene (a word, someone coming in, an action ending…, plus seconds). Write what it says and its words are timed once (by the project's word-timing model, else spread over where it speaks), so the captions show it and the talking character's mouth follows it. With nothing written, only the mouth moves. The scene grows to fit them (unless you set its Length). They're mixed in when you compile the video.")}</div>`;
  // (2026-12-30, owner) with one voice there is no list beside it: it has the whole width
  return n === 1 ? `<div class="vo-one"><div class="vo-detail">${shown}</div>${more}</div>` : `<div class="vo-grid"><aside class="vo-list" aria-label="This scene's voices"><div class="vo-cards">${cards.join("")}</div>
    ${more}</aside>
    <div class="vo-detail">${shown}</div></div>`;
}
// saves the pieces (its edit step), and gives a piece (or the one being added) the audio it speaks with
function saveVoicePieces(r, c, i, now, what) { KEEP_OPEN.add("cs-voice"); return editStep(`${what} in ${clipLabel(c, i)}`, `reels/${r.id}/clips/${c.id}/voice-more`, { pieces: now }, { pieces: voiceMoreList(c) }, pagePath(), false).catch(() => {}); }
function useVoicePiece(r, c, i, k, audio, text) {
  const now = voiceMoreList(c), p = k < now.length ? { ...now[k], audio } : { audio, start: "after", offset: 0.3 };
  if (text) p.text = text;
  if (k >= now.length) delete VM_DRAFT[c.id];
  delete VM_WAY[`${c.id}:${k}`];
  saveVoicePieces(r, c, i, k < now.length ? now.map((x, j) => j === k ? p : x) : [...now, p], k < now.length ? "Gave a voice piece a new voice" : "Added a voice piece");
}
function wireVoiceMore(k) {
  const { r, c, i, el } = k;
  const save = (now, what) => saveVoicePieces(r, c, i, now, what);
  const useAudio = (k, audio, text) => useVoicePiece(r, c, i, k, audio, text);
  // only the voice shown has its fields on the page: its row changes, the other pieces stay as they are
  const read = (row) => { const start = $(".vm-start", row).value, off = Number($(".vm-off", row).value) || 0, text = $(".vm-text", row).value.trim(), k0 = Number(row.dataset.k);
    const mine = { audio: $(".vm-audio", row).value, start, ...(off ? { offset: Math.max(start === "after" ? 0 : -5, Math.min(30, off)) } : {}), ...(text ? { text } : {}) };
    return voiceMoreList(c).map((x, j) => j === k0 ? mine : x); };
  $$(".vo-card", el).forEach((b) => b.onclick = () => {   // a voice's card shows it; a recording not yet saved asks first
    if (Number(b.dataset.i) === (VO_SEL[c.id] ?? 0)) return;
    if ($(".vs-inline.dirty", el) && !confirm("The recording in the voice studio isn't saved yet. Show another voice and leave it?")) return;
    VO_SEL[c.id] = Number(b.dataset.i); KEEP_OPEN.add("cs-voice"); render();
  });
  $(".vm-add", el)?.addEventListener("click", () => {   // (2026-12-08) a new piece starts as a draft: its words and the three ways (or pick one of your audios once it's added)
    // (code review 2026-12-08 #20) never a scene's own voice or piece (they carry its clip): only a voiceover of yours
    const auds = (S.audio || []).filter((a) => a.kind === "voice" && !a.clip && !a.reel), used = new Set([c.voice?.audio, ...(c.voice_more || []).map((x) => x.audio)]);
    const a = auds.find((x) => !used.has(x.id));
    if (a && !VM_DRAFT[c.id]) { VO_SEL[c.id] = (c.voice_more || []).length + 1; return save([...voiceMoreList(c), { audio: a.id, start: "after", offset: 0.3 }], "Added a voice piece"); }
    VM_DRAFT[c.id] = { text: "" }; VM_WAY[`${c.id}:${(c.voice_more || []).length}`] = "generate"; VO_SEL[c.id] = (c.voice_more || []).length + 1; KEEP_OPEN.add("cs-voice"); render();
  });
  $(".vm-undraft", el)?.addEventListener("click", () => { delete VM_DRAFT[c.id]; VO_SEL[c.id] = (c.voice_more || []).length; KEEP_OPEN.add("cs-voice"); render(); });
  $$(".vm-row:not(.vo-main)", el).forEach((row) => {
    const k0 = Number(row.dataset.k), key = `${c.id}:${k0}`, words = () => $(".vm-text", row)?.value.trim() || "";
    const show = (way) => { VM_WAY[key] = way; KEEP_OPEN.add("cs-voice"); render(); };
    wireVoiceTools(row, key, studioKey(r, c, k0, true), (on) => show(on ? "edit" : ""));
    $$(".vm-way", row).forEach((b) => b.onclick = () => { if (b.dataset.w === "voiceover" && !leaveStudio(studioKey(r, c, k0))) return; VM_WAY[key] = VM_WAY[key] === b.dataset.w ? "" : b.dataset.w; if (row.dataset.draft) VM_DRAFT[c.id].text = words(); KEEP_OPEN.add("cs-voice"); render(); });
    if (row.dataset.draft) $(".vm-text", row).oninput = (e) => { VM_DRAFT[c.id].text = e.target.value; };
    $(".vm-make", row)?.addEventListener("click", async (e) => {
      const text = words(); if (!text) return toast("Write what it says first: it's made from those words.");
      const b = e.currentTarget; b.disabled = true; b.textContent = "Speaking…";
      const d = await call("POST", `reels/${r.id}/clips/${c.id}/voice-more/speak`, { text, pick: $(".vm-pick", row)?.value || "", ...($(".vm-dir", row)?.value.trim() ? { direction: $(".vm-dir", row).value.trim() } : {}) }).catch(() => null);
      b.disabled = false; b.textContent = "✨ Make it from its words";
      if (d?.audio) { toast(`Made: ${secs(d.audio.duration || 0)} s (kept in Catalog → Audios)`); useAudio(k0, d.audio.id, text); }
    });
    onFiles($(".vm-file", row), async ([f]) => {
      if (!f) return;
      toast(`Adding ${f.name}…`);
      const a = await upload(`audio/upload?kind=voice&tags=${encodeURIComponent("uploaded voice")}&name=${encodeURIComponent(`${short(r.title, 40)} · ${f.name.replace(/\.[^.]*$/, "")}`)}`, f).catch(() => null);
      if (a?.id) useAudio(k0, a.id, words());
    });
  });
  $$(".vm-row:not([data-draft]):not(.vo-main)", el).forEach((row) => {
    const k0 = Number(row.dataset.k);
    $(".vm-del", row).onclick = () => { VO_SEL[c.id] = k0; save(voiceMoreList(c).filter((_, j) => j !== k0), "Took a voice piece off"); };
    $(".vm-play", row).onclick = (e) => { const a = (S.audio || []).find((x) => x.id === $(".vm-audio", row).value); if (a) playToggle("vm-" + c.id + "-" + k0, audUrl(a), { btn: e.currentTarget }); };
    row.addEventListener("change", (e) => { if (e.target.closest(".vm-audio, .vm-start, .vm-off, .vm-text")) save(read(row), "Changed a voice piece"); });
  });
}
function wireClipVoice(k) {
  const { r, c, i, base, el } = k;
  wireVoiceMore(k);
  $(".vo-pick", el)?.addEventListener("change", (e) => { KEEP_OPEN.add("cs-voice");
    editStep(`Changed who speaks ${clipLabel(c, i)}`, base, { voice_pick: e.target.value }, { voice_pick: c.voice_pick || "" }, pagePath(), false).catch(() => {}); });
  $(".vo-make", el)?.addEventListener("click", async (e) => {
    const b = e.currentTarget;   // a voice of theirs (edited, recorded or uploaded) isn't replaced without a word
    if (c.voice?.source && !confirm(`This voice was ${c.voice.source === "upload" ? "uploaded" : "recorded or edited in the voice studio"}. Making it again replaces it with a fresh one, without your edits (this one goes to Recently deleted). Make it again?`)) return;
    b.disabled = true; b.textContent = "Speaking…";
    toast(`Making the voice of ${clipLabel(c, i)} on this Mac…`);
    const d = await call("POST", `${base}/voice`, {}).catch(() => null);
    b.disabled = false; b.textContent = d ? "🎙 Make it again" : (c.voice ? "🎙 Make it again" : "🎙 Make the voice");
    if (d) toast(`The voice is ready: ${secs(d.voice?.duration || 0)} s.${ADDONS["voice-studio"] ? " Trim, clean or change it with the buttons under it." : ""}`);
  });
  $(".vo-play", el)?.addEventListener("click", (e) => {
    playToggle("vo-" + c.id, imgUrl(c.voice.file), { btn: e.currentTarget });
  });
  // (2026-12-24, owner) the rail's ways (Generate, Upload, Record): picking one shows it
  $$(".vo-kind", el).forEach((b) => b.onclick = () => {   // picking the one shown closes it
    if (b.dataset.k === "voiceover" && !leaveStudio(studioKey(r, c))) return;
    if (b.classList.contains("on") && c.voice) VO_OPEN.delete(c.id); else { VO_KIND[c.id] = b.dataset.k; VO_OPEN.add(c.id); }
    KEEP_OPEN.add("cs-voice"); render(); });
  $(".vo-retime", el)?.addEventListener("click", async (e) => {   // its words timed again by the word-timing model
    const b = e.currentTarget; b.disabled = true; b.textContent = "Timing…";
    const d = await call("POST", `${base}/voice/retime`, {}).catch(() => null);
    b.disabled = false; b.textContent = "⟳";
    if (!d) return;
    KEEP_OPEN.add("cs-voice");
    toast(d.voice?.mismatch ? "Timed, but it says other words than the narration: see the note" : `${(d.voice?.words || []).length} words timed to the voice`);
    staleReel(r.id); refresh(true);
  });
  $(".vo-useheard", el)?.addEventListener("click", () => {   // the narration made what the voice says (corrected first)
    modal(`<h2>Use what it says as the narration</h2><div class="muted" style="font-size:var(--size-note)">The subtitles show the narration, each word when it's said. Here's what the word timing heard (it can misspell, or write Hindi in another script): correct it, then save. The narration before is replaced.</div>
      <label>Narration</label><textarea name="text" rows="5" maxlength="3000">${esc(c.voice?.heard || "")}</textarea>
      <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Use it</button></div>`,
    async (fd) => {
      const text = String(fd.get("text") || "").trim();
      if (!text) { toast("Write the narration."); return false; }
      const was = { narration: c.narration || "", lines: c.lines || null };
      const d = await act(`Made the narration of ${clipLabel(c, i)} what its voice says`, () => call("POST", `${base}/voice/use-heard`, { text }),
        () => call("POST", base, was).then(() => call("POST", `${base}/voice/retime`, {}))).catch(() => null);
      if (!d) return false;
      KEEP_OPEN.add("cs-voice"); toast(`The narration is what it says now: ${(d.voice?.words || []).length} words timed`);
      staleReel(r.id); refresh(true);
    });
  });
  onFiles($(".vo-file", el), async ([f]) => {   // (2026-12-02) a voice from the Mac
    if (!f) return;
    const note = $(".vo-up-note", el); if (note) note.textContent = `Adding ${f.name} (timing its words)…`;
    const was = c.voice ? JSON.parse(JSON.stringify(c.voice)) : null;
    const d = await upload(`${base}/voice/upload?name=${encodeURIComponent(`${short(r.title, 40)} · ${f.name.replace(/\.[^.]*$/, "")}`)}`, f).catch(() => null);
    if (!d) { if (note) note.textContent = ""; return; }
    KEEP_OPEN.add("cs-voice"); VO_KIND[c.id] = "upload"; VO_OPEN.delete(c.id);
    toast(`${clipLabel(c, i)} speaks with ${f.name}: ${secs(d.clip?.voice?.duration || 0)} s${d.clip?.voice?.words ? `, ${d.clip.voice.words.length} words timed` : ""}${was ? " (the voice before is in Recently deleted)" : ""}`);
    staleReel(r.id); refresh(true);
  });
  // the voice it has, generated or not, in the studio at one of its tools (editors/voice-tools.js)
  const main = $(".vo-main", el);
  if (main) wireVoiceTools(main, c.id, studioKey(r, c, null, true), (on) => { if (on) { VO_KIND[c.id] = "edit"; VO_OPEN.add(c.id); } else VO_OPEN.delete(c.id); KEEP_OPEN.add("cs-voice"); render(); });
  $(".vo-every", el)?.addEventListener("click", () => { RE.btab = "style"; KEEP_OPEN.add("su-voice"); render(); $("#su-voice")?.scrollIntoView({ block: "start" }); });
  const owners = [projectOf(r.project_id), r, c].filter(Boolean), picked = $(".vo-dlv", el);
  picked?.addEventListener("click", async () => {   // how the scene is said (Catalog → Audio → Dialogue delivery)
    const f = $(".vo-box [data-sc=emotion]", el), n = await pickDelivery({ owners, cur: f.value });
    if (n != null) { f.value = n === "neutral" ? "" : n; f.dispatchEvent(new Event("change", { bubbles: true })); }
  });
  wireSceneDelivery(k);   // … and that delivery's settings, for this scene (editors/scene-delivery.js)
  wireSceneLines(k);   // … and what each line says and how (editors/scene-lines.js)
  $(".vo-box [data-sc=intensity]", el)?.addEventListener("input", (e) => { $(".vo-int", el).textContent = e.target.value; });
}
// making its video: copying the scene's instructions, or the prompt for a video site
function wireClipMaking(k) {
  const { r, c, i, base, el } = k;
  $(".c-spec", el)?.addEventListener("click", async () => {
    if (!agentsOn()) return toast(NO_AGENT);
    const spec = await call("GET", `${base}/template-spec`).catch(() => null);
    if (!spec) return;
    const sc = spec.scene || {}, f = spec.frame || {};
    const items = ["characters", "places", "things"].flatMap((k) => (sc[k] || []).map((x) => `- ${k.slice(0, -1)}: ${x.name}${x.notes ? ` (${x.notes})` : ""}${x.picture ? ` [picture: ${x.picture}]` : ""}`));
    const text = [`Scene for “${r.title}”: ${f.width}×${f.height}, ${f.fps} fps${sc.length_hint ? `, about ${sc.length_hint} s` : ""}`,
      sc.visual && `Visual: ${sc.visual}`, sc.narration && `Narration (${sc.language || "language not set"}${sc.voice ? `, voice ${sc.voice}` : ""}): ${sc.narration}`,
      sc.on_screen_text && `On-screen text: ${sc.on_screen_text}`, sc.camera_words && `Camera: ${sc.camera_words}`,
      items.length && `In it:\n${items.join("\n")}`, "", spec.instructions || ""].filter((x) => x !== false && x !== undefined && x !== null && x !== 0).join("\n");
    await copyToast(text.trim(), "Scene instructions copied", "Couldn't copy. Open Scene → Change the template… → Instructions for this scene, and copy it from there.");
  });
  $(".c-go", el)?.addEventListener("click", async () => {
    const site = clipMaker(c, siteOf(reelProject(r)?.site)).site;
    if (!okAtLimit(site)) return;
    const latest = await call("POST", base, { prompt: $(".c-prompt", el).value });
    await copyToast(latest.full_prompt, "Prompt copied. Paste it into " + site.name, "Couldn't copy. Select the grey prompt text and copy it.");
    openSite(site);
    await call("POST", `${base}/await`);
  });
  $(".c-cancel", el)?.addEventListener("click", () => call("POST", `${base}/cancel`));
}
// its own crop and watermark, and exporting it
function wireClipCrop(k) {
  const { r, c, i, base, el } = k;
  const ced = $(".clip-ed", el);
  if (ced) {
    const editing = (on) => {
      ced.classList.toggle("editing", on);
      $(".c-cropsave", ced).hidden = $(".c-cropcancel", ced).hidden = !on;
      $(".c-cropedit", ced).hidden = on;
    };
    let cropDirty = false, brandDirty = false;
    wireCrop(ced, () => { cropDirty = true; });
    const panel = $(".clip-brand .brand-panel", ced);
    const inherited = brandOf(reelProject(r), r, null);
    drawBrand(ced, brandOf(reelProject(r), r, c), false);
    const now = () => Object.fromEntries(EDGES.map((k) => [k, Number($(`[data-edge=${k}]`, ced).value) || 0]));
    $(".c-cropedit", ced).onclick = () => {
      editing(true);
      $(".clip-brand", ced).hidden = false;
      wireBrandPanel(panel, ced, c.brand, inherited, () => { brandDirty = true; });
    };
    $(".c-cropcancel", ced).onclick = () => { editing(false); render(); };
    $(".c-cropsave", ced).onclick = () => {
      editing(false);
      const body = {}, was = {};
      if (cropDirty) { body.crop = now(); was.crop = c.crop || null; }
      if (brandDirty) { body.brand = panel.value() ?? null; was.brand = c.brand ?? null; }
      if (!Object.keys(body).length) return render();
      editStep(`Changed clip ${i + 1}'s ${Object.keys(body).map((k) => k === "crop" ? "crop" : "watermark").join(" and ")} in “${short(r.title)}”`, base, body, was, pagePath(), false)
        .then(() => toast("Saved. Rebuild to use it.")).catch(() => {});
    };
    $(".c-cropreset", ced)?.addEventListener("click", () => editStep(`Gave clip ${i + 1} of “${short(r.title)}” the video's crop and watermark again`, base,
      { crop: null, ...brandField(null) }, { crop: c.crop ?? null, ...brandField(c.brand) }, pagePath(), false).catch(() => {}));

  }
}

// (2026-12-24, owner) the voice studio drawn in the scene's Voice studio section (Record, or a tool of Edit this voice), not a pop-up: for this scene's narration,
// saved as this scene's voice. It keeps its takes when the page is drawn again (the add-on remembers them by the scene).
function mountVoiceStudio(k, sec) {
  const { r, c, i } = k, host = $("[data-vs-host]", sec), vs = ADDONS["voice-studio"];
  if (!host || !vs?.inline) return;
  const pk = host.dataset.piece, k0 = pk == null ? null : Number(pk), edit = "edit" in host.dataset, id = pk == null ? c.id : `${c.id}:${k0}`, row = host.closest(".vm-row") || $(".vo-main", sec);
  const at = VO_AT[id]; delete VO_AT[id];
  const audio = (pk == null ? c.voice : c.voice_more?.[k0])?.audio, words = (c.voice_more?.[k0]?.text || VM_DRAFT[c.id]?.text || "").trim();
  const of = pk != null ? { title: `a voice piece of ${clipLabel(c, i)} in “${short(r.title)}”`, script: words, target: null, name: `${short(r.title, 40)} · ${clipLabel(c, i)} voice piece`,   // saved as the audio that piece speaks
      saved: (d) => { if (d?.audio?.id) useVoicePiece(r, c, i, k0, d.audio.id, words); } }
    : { title: `${clipLabel(c, i)} of “${short(r.title)}”`, script: String(c.narration || "").trim() || (c.lines || []).map((x) => x.text || "").join("\n"),
      target: { reel: r.id, clip: c.id }, name: `${short(r.title, 40)} · ${clipLabel(c, i)} voiceover`,
      saved: () => { KEEP_OPEN.add("cs-voice"); VO_OPEN.delete(c.id); staleReel(r.id); refresh(true); } };
  // Record starts empty; an edit starts from the voice there is, at the tool that was pressed
  const form = vs.inline(host, { ...of, start: edit && audio ? [{ audio }] : [], at, shown: (tool) => edit && row && markTool(row, tool) }, studioKey(r, c, k0, edit));
  if (at === "rec") $(".vs-takes-card", form)?.scrollIntoView({ block: "center" }); else if (at) $(".vo-tools", row)?.scrollIntoView({ block: "start" });
}
