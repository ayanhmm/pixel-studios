function renderReel(light) {
  const r = reelFull(light.id);
  if (!r) {
    const failed = FULL_FAILED.get("reels" + light.id);
    $("#main").innerHTML = failed ? `<div class="empty">“${esc(light.title)}” couldn't be loaded (${esc(failed.why)}). <button type="button" class="btn reel-retry">⟳ Retry</button></div>`
      : `<div class="empty">Loading “${esc(light.title)}”…</div>`;
    const again = $(".reel-retry");
    if (again) again.onclick = () => { FULL_FAILED.delete("reels" + light.id); again.disabled = true; again.textContent = "Loading…"; loadFull("reels", light.id, REELS_FULL); };
    return;
  }
  const p = reelProject(r) || { id: "", name: "?" };
  const site = siteOf(p.site);
  const scriptOnly = r.stage === "script";
  const ready = r.clips.filter((c) => c.status === "ready" || (!c.edit?.skip && clipMaker(c, site).here && tplOf(c.template_effective))).length;   // Compile can make the studio's own scenes first
  const fmt = r.format;
  clippingView = r.kind === "clipping"; clipReel = r;
  if (RE.reel !== r.id) Object.assign(RE, { reel: r.id, sel: r.clips[0]?.id || "final", btab: scriptOnly ? "script" : "scenes" });
  if (RE.sel !== "final" && RE.sel !== "postsaves" && !r.clips.some((c) => c.id === RE.sel)) RE.sel = r.clips[0]?.id || "final";   // (2026-12-08) or its saved post-production videos
  const tabs = RE_TABS.filter(([k]) => !scriptOnly || ["scenes", "script", "style", "parts"].includes(k));
  if (!tabs.some(([k]) => k === RE.btab)) RE.btab = "scenes";
  const ci = r.clips.findIndex((c) => c.id === RE.sel), c = r.clips[ci];
  const total = r.clips.reduce((n, x) => n + (x.file ? editLength(x) : 0), 0);
  const lookOn = RE.btab === "look" && (KEEP_OPEN.has("br-look") || KEEP_OPEN.has("br-wm"));   // the crop box is drawn on the video while Crops & trims or Watermarks is open
  const v = { r, p, site, scriptOnly, ready, fmt, tabs, ci, c, total, lookOn };
  $("#main").innerHTML = reelPageHtml(v);
  const strip = wireReelPage(v);
  wireReelClip(v, strip);
}
// Components: a section's name only
function reelNamesOnly(html) {
  return html.replace(/(<summary>(?:(?!<\/summary>)[\s\S])*?)<span class="ep-hint">(?:(?!<\/summary>)[\s\S])*?<\/span>/g, "$1");
}
// a section of Branding or Components
function reelSecOf(html, id) {
  return html.replace(new RegExp(`<details class="(?:join-ed|thumb-ed)" id="${id}"`), `<details class="pd-sec" id="${id}"`);
}
// The video's tabs below its board (Branding, Components, Publish, Setup): their HTML
function reelTabBody(v) {
  if (RE.btab === "look") return reelLookTab(v);
  if (RE.btab === "parts") return reelPartsTab(v);
  if (RE.btab === "publish") return publishInfo(v.r);
  if (RE.btab === "style") return reelStyleTab(v);
  return "";
}
// (2026-12-24, owner) the three options come first; the video shows inside the one that is open (the first open, in this order)
function stageIn(html, id, grid) {
  const at = html.indexOf(`id="${id}"`), end = at < 0 ? -1 : html.indexOf("</summary>", at);
  return end < 0 ? html : html.slice(0, end + 10) + grid + html.slice(end + 10);
}
function reelLookTab(v) {
  const { r, p, fmt, lookOn, grid } = v;
  const host = ["br-look", "br-wm", "cap-ed", "thumb-ed"].find((id) => KEEP_OPEN.has(id) && (id !== "thumb-ed" || r.final)) || "";
  const at = (id, html) => host === id ? stageIn(html, id, grid) : html;
  return `<div class="re-sec"><div class="row" style="gap:6px"><h3 class="re-h">Branding</h3>${help("How the finished video looks to viewers: what's cut off and trimmed (Crops & trims), the watermarks stamped on, (the video shows the crop box while either is open), the captioned version, and the thumbnail. Pick one: the video shows inside it. Captions and Thumbnail are about the finished video, so opening them shows it.")}</div>
    <details class="pd-sec" id="br-look"><summary>Crops &amp; trims<span class="ep-hint">${r.crop ? "its own crop" : "the project's crop"} · ${esc(trimsSummary(r))}</span></summary>${lookOn ? `<div class="lk-wrap">${host === "br-look" ? grid : ""}${reelLookCard(r, p, fmt)}</div>` : ""}</details>
    <details class="pd-sec" id="br-wm"><summary>Watermarks<span class="ep-hint">${esc(r.brand ? brandSummary(r.brand) : "the project's watermark")}</span></summary>${lookOn ? `<div class="lk-wrap">${host === "br-wm" ? grid : ""}${reelWatermarkCard(r, p)}</div>` : ""}</details>
    ${at("cap-ed", reelSecOf(captionSection(r), "cap-ed"))}
    ${r.final ? at("thumb-ed", reelSecOf(thumbSection(r, p), "thumb-ed")) : `<details class="pd-sec" id="thumb-ed"><summary>Thumbnail<span class="ep-hint">build first</span></summary><div class="muted" style="font-size:var(--size-small)">Build the video first.</div></details>`}</div>`;
}
function reelPartsTab(v) {
  const { r, p, scriptOnly } = v;
  return reelNamesOnly(`<div class="re-sec"><div class="row" style="gap:6px"><h3 class="re-h">Components</h3>${help("What goes into the video besides its clips: the videos they can play behind them (their background), the audio (background music, music and voiceovers mixed in when you compile it), and its images (characters, places and things, from your images or made for it).")}</div>
    <details class="pd-sec" id="cmp-vid"><summary>Videos</summary>${cardsPanel("videos", r.videos || [], { id: "vcards-ed", common: p.videos || [], projectId: p.id, reelId: r.id })}</details>
    ${compElements(r, "reels")}
    ${scriptOnly ? "" : bgmSection(r)}
    ${scriptOnly ? "" : reelSecOf(soundSection(r), "snd-ed") || `<details class="pd-sec" id="snd-ed"><summary>Audio<span class="ep-hint">once clips have videos</span></summary><div class="muted" style="font-size:var(--size-small)">Audio can be added once clips have videos.</div></details>`}
    <details class="pd-sec" id="cmp-story"><summary>Images</summary>
      <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="ghost small cmp-from-img" data-tip="Add one of your images (Catalog → Images) to this video: a scene's pictures can then use it">＋ From your images</button>
        ${(r.gen_due || []).some((g) => g.list === "images") ? `<button type="button" class="ghost small cmp-queue-missing" data-tip="Get the pictures its cards still need (a prompt was given, and the scenes name them), each in the line of the connection it uses, while you keep working. Each waits beside its card for your OK.">Get missing pictures</button>` : ""}
        <span class="muted" style="font-size:var(--size-small)">A scene's pictures (its template pop-up → Staging → Element-wise → Picture) offer only these and the project's.</span></div>
      ${cardsPanel("images", r.images || [], { id: "story-ed", common: p.images || [], projectId: p.id, reelId: r.id })}</details></div>`);
}
// (2026-12-21, owner) Setup also holds Templates (the templates its scenes can use; it was Components → Templates), saved by its own Save
function reelStyleTab(v) {
  const { r, p } = v;
  const f = styleFields(r, projectSS(p), "the project", [...(p.templates || []), ...(r.templates || [])], true);
  const own = (ks) => ks.filter((k) => r[k] != null && r[k] !== "").length, hint = (ks) => own(ks) ? `${own(ks)} of its own` : "the project's";
  return `<div class="re-sec" id="video-style"><div class="row" style="gap:6px"><h3 class="re-h">Setup</h3>${help("How the studio makes this video: the narration's language and voice, words on the video, the template (and the templates its scenes can use), how its scenes are made and their camera move, and the music. Empty = the project's (its page → Default settings → Voice & style). A scene can still choose its own maker and camera (Clip tab → Scene).")}</div>
  <details class="pd-sec" id="su-voice"><summary>Voice<span class="ep-hint">${hint(["language", "voice", "voice_style", "voice_model", "voice_volume", "loudness", "equaliser", "auto_ducking"])}</span></summary><div class="ss-grid">${f.language}${f.voice}${f.voice_style}${f.voice_model}${f.voice_volume}${f.loudness}${f.equaliser}${f.auto_ducking}</div>${projectVoices(r, { kind: "reels", project: p })}</details>
  <details class="pd-sec" id="su-words"><summary>Subtitles<span class="ep-hint">${hint(["subtitles"])}</span></summary><div class="ss-grid">${f.subtitles}</div></details>
  <details class="pd-sec" id="su-scenes"><summary>Visuals<span class="ep-hint">${hint(["template", "camera", "maker", "music_mood", "sound"])}</span></summary><div class="ss-grid">${setupTemplate(r, p)}${f.camera}${f.maker}${f.music_mood}<label>Music (sound)</label><select data-vsound><option value="">${esc(`The template's`)}</option>${TPL().blocks.filter((b) => b.kind === "sound").map((b) => `<option value="${esc(b.id)}" ${r.sound === b.id ? "selected" : ""}>${esc(b.name)}${b.builtin ? "" : " (yours)"}</option>`).join("")}</select></div></details>
  <details class="pd-sec" id="cmp-tpl"><summary>Templates<span class="ep-hint">${(r.templates || []).length ? "its own" : "the project's"}</span></summary><div class="cmp-tpl" data-nodirty>
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">The templates this video's scenes can use, next to the project's (${esc((p.templates || []).map(tplOf).filter(Boolean).map((t) => t.name).join(", ") || "none")}). A scene's template list shows only these and the project's.</div>
      ${tplChosen("data-vtpl", r.templates || [], "Templates this video uses")}
      <div class="row" style="margin-top:10px"><button type="button" class="cmp-tpl-save" disabled>Save</button></div></div></details>
  <div class="row" style="margin-top:10px"><button type="button" id="vs-save" data-save disabled>Save</button></div></div>`;
}
// the player's own buttons, beside its crop (✂) and export (⬇): build this scene, copy its instructions, import a video, split it, trim, speed & sound
function reelMonIcons(v) {
  const { r, c, site, scriptOnly } = v;
  const here = c && clipMaker(c, site).here, busyAll = MAKE_ALL.busy === r.id;
  return !c ? "" : [
    here && !scriptOnly ? `<button type="button" class="ghost small icon-only c-make" ${c.rendering || busyAll ? "disabled" : ""} data-tip="${c.rendering ? "Building this scene on this Mac…" : "Build this scene: draw it from its template, pictures and words, and make it on this Mac"}" aria-label="Build this scene">${c.rendering ? "⏳" : "▶"}</button>` : "",

    scriptOnly ? "" : `<label class="ghost-btn small icon-only" data-tip="Import this clip's video from a file on your Mac" aria-label="Import a video file">📎<input type="file" accept="video/*" class="c-file" hidden></label>`,
    `<button type="button" class="ghost small icon-only c-split" data-tip="Split this scene into 2 clips" aria-label="Split this scene">⑂</button>`,
    speedPick("preview"),
    `<button type="button" class="ghost small icon-only c-dup" data-tip="Duplicate this scene: a copy right after it with everything it shows (words, pictures, its template and its own template settings, cast sizes and places, layers, SFX, elements, background, voice pick); not its made video or voice" aria-label="Duplicate this scene">⧉</button>`,
    `<button type="button" class="ghost small icon-only danger c-del" data-tip="Delete this clip" aria-label="Delete this clip">🗑</button>`,
    c.file && !scriptOnly ? `<button type="button" class="ghost small icon-only re-trim-btn ${RE.trim ? "on" : ""}" aria-pressed="${!!RE.trim}" data-tip="Trim, speed &amp; sound${editSummary(c) ? ": " + esc(editSummary(c)) : ""}" aria-label="Trim, speed and sound">⏱</button>` : ""].join("");
}
// what the player shows: the clip's video (with the player's buttons and the trim panel), Branding's crop box, or the final video
function reelStage(v) {
  const { r, p, c, fmt, scriptOnly, lookOn } = v, monIcons = reelMonIcons(v);
  const trimPanel = !scriptOnly && c?.file && RE.trim && !lookOn ? `<div class="clip-edit re-trim"><div class="row between"><b style="font-size:var(--size-note)">Trim, speed &amp; sound</b><span class="muted" style="font-size:var(--size-small)">${esc(editSummary(c))}</span></div>${editFields(c, true)}</div>` : "";
  if (lookOn) return lookStage(r, p, fmt, c);
  if (c) return c.file && c.status !== "processing" ? clipView(c, p, fmt, monIcons) + trimPanel
    : `<div class="placeholder re-ph" style="aspect-ratio:${fmt === "landscape" ? "16/9" : "9/16"}">${c.status === "waiting" ? `Waiting for a new video in your downloads…${waitedMinutes(c) >= 1 ? ` (${waitedMinutes(c)} min)` : ""}` : c.status === "processing" ? "Reading the video…" : scriptOnly ? "Script only: no video yet" : "No video yet: press “Copy prompt & open”"}</div>` + (monIcons.trim() ? `<div class="clip-crop-bar re-mon-bar"><span></span><span class="row" style="gap:4px">${monIcons}</span></div>` : "");
  if (RE.sel === "postsaves") { const ps = postSavePick(r);   // (2026-12-08) a saved post-production version
    return ps ? `<div class="final">${videoBox(`/user-data/${ps.file}?b=${encodeURIComponent(ps.built)}`, fmt === "landscape" ? "aspect-ratio:16/9" : "aspect-ratio:9/16")}</div>`
      : `<div class="placeholder re-ph" style="aspect-ratio:${fmt === "landscape" ? "16/9" : "9/16"}">No post-production video saved yet: 🎞 Post production → 💾 Save</div>`; }
  return r.final ? `<div class="final">${videoBox(`/${r.final_file}?b=${r.final_built}`, r.final_format === "landscape" ? "aspect-ratio:16/9" : "aspect-ratio:9/16")}</div>`
    : `<div class="placeholder re-ph" style="aspect-ratio:${fmt === "landscape" ? "16/9" : "9/16"}">Not built yet</div>`;
}
// (2026-12-08, owner: "videos saved after post production can be visible on the clips editor > timeline > post production
// video, after the Final video"; he chose: keep every version, each can be deleted) 💾 Save in the film editor keeps the
// edit as a video of its own (reel.post_saves, newest first); the Final video doesn't change
const PS_PICK = {};   // video id → the version shown (not saved)
const postSavePick = (r) => (r.post_saves || []).find((x) => x.id === PS_PICK[r.id]) || (r.post_saves || [])[0];
function postSavesInfo(r) {
  const list = r.post_saves || [], on = postSavePick(r);
  return `<div class="re-sec"><h3 class="re-h">Post production video ${help("Versions saved from 🎞 Post production with 💾 Save: each is the edit as it was then, kept as a video of its own. The Final video (the one that's posted) doesn't change; ⬇ Export in the editor makes the edit the Final video.")}</h3>
    ${list.length ? list.map((x) => `<div class="row ps-row" style="gap:6px;margin-top:6px;align-items:center">
        <button type="button" class="ghost small ps-pick grow" data-ps="${esc(x.id)}" aria-pressed="${x.id === on?.id}" style="text-align:left">🎞 <b>${esc(x.name)}</b> <span class="muted" style="font-size:var(--size-small)">${esc(secs(x.duration || 0))} s · ${esc(fmtDate(x.built))}</span></button>
        <a class="ghost-btn small icon-only" href="/user-data/${esc(x.file)}" target="_blank" rel="noopener" data-tip="Open it in a new tab" aria-label="Open">↗</a>
        <button type="button" class="ghost small icon-only ps-reveal" data-ps="${esc(x.id)}" data-tip="Show in Finder" aria-label="Show in Finder">📂</button>
        <button type="button" class="ghost small icon-only ps-del" data-ps="${esc(x.id)}" data-tip="Delete this version (it goes to Recently deleted)" aria-label="Delete">🗑</button></div>`).join("")
      : `<div class="muted">Nothing saved yet. Open the Final video (its film editor is under it) and press 💾 Save: each save is kept here as a version.</div>`}
    </div>`;
}
// (2026-12-18, owner) Import and Export: on the right (the clip's inspector), before ← Move earlier and → Move later; on the
// Final video, in the inspector's own heading (the scene's template moved under the video on 2026-12-19: reelTplBox)
function reelDocButtons(scriptOnly, clip) {
  return `<button type="button" class="ghost small icon-only" id="re-import" data-tip="Import: fill this video from JSON (made by an AI agent, or exported from another video), a JSON file, another video or a plain script" aria-label="Import">⤓</button>
    <button type="button" class="ghost small icon-only" id="re-export" data-tip="Export: this whole video as JSON (its setup, images, components and every scene), to keep, share or give an AI agent" aria-label="Export">⤒</button>
`;
}
// (2026-12-19, owner) the scene's template editor has a box of its own under the video (it was the 🧩 among the clip panel's
// buttons): always there on the Clips editor tab; on the Final video, or before clips are made, it says what it waits for.
// (2026-12-20, owner) the editor itself is in the box (sceneTplDialog drawn inline, wireReelClip), across the page's width
function reelTplBox(scriptOnly, c) {
  // (2026-12-24, owner) the boxes under the video are sections that fold (closed at first, kept open once opened: KEEP_OPEN by id); what is in
  // them is drawn when the section is open (wireReelClip, wireReelPage)
  // on the Final video the box holds the film editor (post production), not a scene's template
  if (RE.sel === "final" && !scriptOnly) {
    const fe = ADDONS["film-editor"];
    return `<details class="pd-sec re-sec-box re-film-sec" id="re-film-sec"><summary>🎞 Film editor<span class="ep-hint">post production</span></summary>
      <section class="re-tpl-box re-film-box"><div class="re-tpl-text"><span class="muted">Post production: edit this video on a timeline (its scenes, voices, sound effects and music: trim, split, move, fade, speed). Exporting makes the edit the Final video; the compiled one is kept.</span></div>
      ${fe ? `<div class="re-film-host" data-film-host></div>` : missingAddOnHtml("Film editor")}</section></details>`;
  }
  const why = scriptOnly ? "Start making clips first: each scene then has a template to edit." : !c ? "Pick a scene in the timeline to edit its template."
    : !tplOf(c.template_effective) ? "Pick a template for this scene (its Scene tab: Template) to edit it here." : "";
  const sum = `<summary>🧩 Template editor<span class="ep-hint">${esc(why ? "pick a scene first" : "this scene's, for this scene only")}</span></summary>`;
  return why ? `<details class="pd-sec re-sec-box" id="re-tpl-sec">${sum}<section class="re-tpl-box"><div class="re-tpl-text"><span class="muted">${esc(why)}</span></div></section></details>`
    : `<details class="pd-sec re-sec-box" id="re-tpl-sec">${sum}<section class="re-tpl-box stp-inline" data-clip="${esc(c.id)}"><div class="re-tpl-text"><span class="muted">Loading…</span></div></section></details>`;
}
// (2026-12-24, owner) the scene's voice: a section under the Template editor (it was the clip panel's Voice tab). Its three ways to give a
// voice (Generate, Upload, Studio) are a rail on its right; the voice studio itself is drawn in it, not in a pop-up (editors/scene-voice.js)
const reelVoiceBox = (r, c, scriptOnly) => c && !scriptOnly && RE.sel !== "final" && RE.sel !== "postsaves" ? voiceBox(r, c) : "";
// The Timeline tab's own buttons (2026-12-18, owner): the folders, back to script, how far it is, its warnings and Compile
function reelTimelineTools(v) {
  const { r, scriptOnly, ready } = v;
  return `<span class="row tl-tools" style="gap:4px;margin-left:auto">${scriptOnly ? "" : `<button class="ghost small icon-only" id="open-dl" data-tip="Open this video's downloads folder in Finder" aria-label="Downloads folder">📥</button>`}
      <button class="ghost small icon-only" id="open-reel" data-tip="Open this video's folder in Finder" aria-label="Video folder">📂</button>
      ${scriptOnly ? "" : `<button class="ghost small icon-only" id="back-to-script" data-tip="Back to script only (nothing is deleted)" aria-label="Back to script only">📝</button>`}
      ${phaseBadge(r)}
      <button type="button" class="ghost small re-warn" id="re-warn" aria-label="Warnings about this video">⚠ <span class="rw-n">0</span></button>
      ${scriptOnly ? "" : `<button type="button" class="ghost small" id="re-overview" data-tip="Four small pictures of every scene, together">Overview</button>`}${!scriptOnly && r.final ? `<button type="button" class="ghost small" id="re-report" data-tip="The finished video measured (loudness, silent gaps, frozen picture) and what it was made with">Report</button>` : ""}
      ${scriptOnly ? `<button type="button" id="start-making">Start making clips</button>`
        : `<button type="button" id="build" ${ready ? "" : "disabled"} data-tip="Join the ready scenes, in the board's order, with their voices, music, crop and watermarks, into the finished video${r.final ? " (again)" : ""}. It joins the build queue: one video is built at a time, and you can keep working meanwhile">🎬 Compile</button>`}</span>`;
}
// The video editor's page (2026-12-18, owner: one row of tabs, pinned under the top bar like the Connections pages'; no second
// header): the tabs; the Timeline tab holds the scenes and the clips editor (the player and the picked clip's inspector); the
// Branding tab shows the player too (its crop box, and the finished video for Captions and Thumbnail). The video's name is in
// the top bar (its project's name there goes back to the project); its title is changed in the Script tab.
function reelPageHtml(v) {
  const { r, p, site, scriptOnly, fmt, tabs, ci, c, total, lookOn } = v;
  const tl = RE.btab === "scenes", stageOn = tl || RE.btab === "look";
  const docBtns = reelDocButtons(scriptOnly, !!c);
  // the player and the clip panel; on the Branding tab it is drawn inside the section that is open (reelLookTab)
  const grid = `<div class="re-grid ${tl ? "" : "re-solo"}" ${stageOn ? "" : "hidden"}>
      <div class="re-clip ${lookOn ? "crop-ed" : ""}" ${c ? `data-clip="${esc(c.id)}"` : ""} ${lookOn ? `data-project="${esc(p.id)}" data-main data-shape="${esc(fmt)}" data-ratio="${SHAPES[fmt][1]}" data-src="${esc(shapeOfRatio(((c?.file && c) || r.clips.find((x) => x.file))?.width / ((c?.file && c) || r.clips.find((x) => x.file))?.height || SHAPES[fmt][1]))}"` : ""}>
        <div class="re-stagecol"><section class="re-stage ${prefs.reBare ? "bare" : ""}">${reelStage(v)}
          <button type="button" class="tog re-eye" aria-pressed="${!prefs.reBare}" data-tip="${prefs.reBare ? "Show the crop box and watermarks on the video" : "Hide the crop box and watermarks, to see the video as it is"}" aria-label="Show or hide the crop and watermarks">👁</button></section></div>
        <section class="re-insp" ${tl ? "" : "hidden"}>
          <div class="re-insp-h">${c ? `${clippingView ? "Moment" : "Scene"} ${ci + 1} of ${r.clips.length}` : `${RE.sel === "postsaves" ? "Post production video" : "Final video"}<span class="row re-insp-btns">${docBtns}</span>`}</div>
          <div class="re-body">${c ? clipTabs(clipInspector(r, c, ci, site, scriptOnly, docBtns), r, c) : finalTabs(RE.sel === "postsaves" ? postSavesInfo(r) : finalInfo(r), r)}</div>
        </section>
      </div>
      ${tl ? reelTplBox(scriptOnly, c) + reelVoiceBox(r, c, scriptOnly) : ""}
    </div>`;
  v.grid = grid;
  return `${tabBar(tabs, RE.btab, { attr: "btab", cls: "re-btabs sub-nav", label: "The video" })}
  <div class="reel-ed ${fmt === "landscape" ? "wide" : ""}">
    ${r.final_stale && !(r.no_watermark && installed("watermarks")) ? `<div class="err re-stale">Clips changed since the last build. Rebuild before posting.</div>` : ""}
    ${noMarkNote(r, "re-stale")}
    ${(() => { const b = COMPILE.rid === r.id && COMPILE.p ? COMPILE.p : r.build;   // a Compile stalled, or getting ready in another page (2026-12-01)
      return b?.state === "stalled" ? `<div class="err re-stale re-prep">⚠ ${esc(b.now || "Compile stalled")} <button type="button" class="small re-resume">Resume here</button> <button type="button" class="ghost small re-cancel-prep">Cancel</button></div>`
        : b?.state === "preparing" && COMPILE.local !== r.id ? `<div class="muted re-stale re-prep">Another page is getting this video ready for Compile: ${esc(b.now || "")} <button type="button" class="ghost small re-cancel-prep">Cancel it</button></div>` : ""; })()}
    <div class="re-board re-tl" ${tl ? "" : "hidden"}>
      <div class="re-bpane">
      <div class="re-pane-h">${clippingView ? "Moments" : "Timeline"} <span class="muted">${esc(FORMATS[fmt])}${total ? ` · about ${secs(total)} s` : ""}</span>
        ${scriptOnly ? "" : site?.local ? help(`Click a scene to work on it; drag to change the order (the video is joined in this order). This project's scenes are made on this Mac by ${site.name}, so there's no site to paste into: “Copy scene instructions” copies what's needed to make one, and 📎 adds a video you made. A scene can still be made on an online site (Scene → Made → Another video site or model…).`) : help(`Click a scene to work on it; drag to change the order (the video is joined in this order). Press “Copy prompt & open”, paste into ${site?.name || "the site"}, generate${fmt === "landscape" ? " in 16:9" : " in 9:16"}, then download: the studio picks up the new video by itself.`)}
        ${reelTimelineTools(v)}</div>
      <div class="rb-strip">${r.clips.map((x, i) => sceneCard(x, i, r)).join("")}
        <button type="button" class="rb-card rb-add" id="add-clip" data-tip="Add a clip at the end"><span class="rb-empty">＋</span><span class="rb-name">Add clip</span></button>
        ${scriptOnly ? "" : `<button type="button" class="rb-card rb-final ${RE.sel === "final" ? "on" : ""}" data-pick="final" data-tip="The finished video"><span class="rb-empty">🎬</span><span class="rb-name">Final video</span><span class="rb-sub">${r.final ? `${esc(r.final_duration)} s` : "not built"}</span></button>`}
        ${scriptOnly || !(ADDONS["film-editor"] || (r.post_saves || []).length) ? "" : `<button type="button" class="rb-card rb-final rb-post ${RE.sel === "postsaves" ? "on" : ""}" data-pick="postsaves" data-tip="Post-production videos saved from 🎞 Post production (💾 Save)"><span class="rb-empty">🎞</span><span class="rb-name">Post production video</span><span class="rb-sub">${(r.post_saves || []).length ? `${r.post_saves.length} saved` : "none saved"}</span></button>`}</div>
      </div>
    </div>
    ${RE.btab === "look" ? "" : grid}
    <div class="re-board re-script-box" ${RE.btab === "script" ? "" : "hidden"}>
      <div class="re-bpane re-script">
        <label class="re-title-l">Title <input id="r-title" class="re-title" value="${esc(r.title)}" aria-label="Title"></label>
        <div class="re-pane-h">Script ${help("Voiceover, on-screen text and notes, as plain text. Saved as script.md in the video's folder. ⑂ splits it into parts, one clip each. A scene changed in the Clips editor changes its own lines here: what is shown, the on-screen text, the spoken words; so does adding, moving or deleting one. Your notes stay.")}
          <span class="grow"></span>${r.clips.length ? `<button type="button" class="ghost small" id="script-from-scenes" data-tip="Write every scene into the script as it is now (for scenes changed before the script followed them). Undo takes it back">↻ Update from the scenes</button>` : ""}<button type="button" class="ghost small" id="split-script" data-tip="Split the script into parts, one clip for each">⑂ Split into clips</button></div>
        ${r.kind === "clipping" ? `<input id="r-source" type="url" value="${esc(r.source_url || "")}" placeholder="Long video to clip: https://…" aria-label="Long video to clip">
          <input id="r-credit" value="${esc(r.credit || "")}" placeholder="Credit line${reelProject(r)?.credit ? ": " + esc(reelProject(r).credit) : ""}" aria-label="Credit line">` : ""}
        <div class="wd-inline" role="group" aria-label="Writing desk"></div><textarea id="r-script" hidden aria-label="The script">${esc(r.script)}</textarea>
        <button class="danger small" id="del-reel" style="margin-top:8px">Delete video</button>
      </div>
    </div>
    ${["style", "look", "parts", "publish"].includes(RE.btab) ? `<div class="re-board"><div class="re-bpane re-body re-vbody">${reelTabBody(v)}</div></div>` : ""}
  </div>`;
}
