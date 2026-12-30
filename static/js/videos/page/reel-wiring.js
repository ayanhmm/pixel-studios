const FILM_SENT = new Set();   // videos whose scenes' sound times were sent to the studio for the film editor (2026-12-24)
// The video editor's own buttons and fields, its tabs, the sections, the voice, Setup, Components and Publish.
// Returns the scene strip's {order, reorder}.
function wireReelPage(v) {
  const { r, p, c, lookOn } = v;
  const field = (key, what) => (e) => editStep(`Changed the ${what} of “${short(r.title)}”`, `reels/${r.id}`,
    { [key]: key === "script" ? e.target.value : e.target.value.trim() }, { [key]: r[key] ?? "" }).catch(() => {});
  $("#r-title").onchange = (e) => editStep(`Renamed “${short(r.title)}” to “${short(e.target.value)}”`, `reels/${r.id}`, { title: e.target.value }, { title: r.title }).catch(() => {});
  $("#r-source")?.addEventListener("change", field("source_url", "long video's link"));
  $("#r-credit")?.addEventListener("change", field("credit", "credit line"));
  $("#r-script").onchange = field("script", "script");
  $("#start-making")?.addEventListener("click", () => editStep(`Started making “${short(r.title)}”`, `reels/${r.id}`, { stage: "making", script: $("#r-script").value },
    { stage: "script", script: r.script ?? "" }, pagePath(), false).catch(() => {}));
  $("#back-to-script")?.addEventListener("click", () => editStep(`Moved “${short(r.title)}” back to script`, `reels/${r.id}`, { stage: "script" }, { stage: r.stage || "making" }, pagePath(), false).catch(() => {}));
  $("#open-dl")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "downloads" }));
  $("#open-reel").onclick = () => call("POST", `reels/${r.id}/reveal`, { what: "reel" });
  $("#add-clip").onclick = () => { let cid = ""; act(`Added a clip to “${short(r.title)}”`, async () => { const x = await edit(`reels/${r.id}/clips`, { prompt: "" }); cid = x.id; RE.sel = cid; },
    () => call("DELETE", `reels/${r.id}/clips/${cid}`)).catch(() => {}); };
  $(".re-trim-btn")?.addEventListener("click", () => { RE.trim = !RE.trim; render(); });
  const ask = new URLSearchParams(location.search);
  if (ask.get("make") === "all" && !MAKE_ALL.busy) {   // the link form (for agents): run once, then drop it from the address
    history.replaceState(null, "", location.pathname);
    setTimeout(() => makeAllScenes(r.id, { build: ask.get("build") === "1", again: ask.get("again") === "1", voices: ask.get("voices") !== "0" }), 0);
  }
  $("#re-overview")?.addEventListener("click", () => overviewSheet(r)); $("#re-report")?.addEventListener("click", () => videoReport(r));
  $("#build")?.addEventListener("click", (e) => { e.target.disabled = true; e.target.textContent = "Compiling…"; compileVideo(r); });
  $(".re-resume")?.addEventListener("click", (e) => { e.target.disabled = true; compileVideo(r, true); });
  $(".re-cancel-prep")?.addEventListener("click", async (e) => { e.target.disabled = true; e.target.textContent = "Cancelling…"; await call("DELETE", `builds/${r.id}`).catch(() => null); if (COMPILE.rid === r.id) COMPILE.p = { state: "cancelled", now: "Cancelled", steps: [] }; buildsPoll(); refresh(true); render(); });
  $("#re-import")?.addEventListener("click", () => importVideo(r));
  if (BUSY_BUILD(r.build?.state) && !(COMPILE.rid === r.id && COMPILE.timer)) { COMPILE.p = { ...r.build, steps: [] }; watchBuild(r.id); }
  $("#re-export")?.addEventListener("click", () => exportVideo(r));
  refreshWarnBtn(r);
  $("#reveal")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "final" }));
  // (2026-12-24, owner) the film editor (post production) is a section under the Final video, not a button: opened in its box, kept there
  // across the page's redraws (filmEditorInline); first the page tells the studio when each scene's voice pieces start (only it knows)
  wireAddOnStrips(r);   // (2026-12-30) the add-on sections under the timeline (addon-strips.js)
  const filmHost = $("#main [data-film-host]");
  if (filmHost) lazySection(filmHost.closest("details"), () => {   // (2026-12-24, owner) a section that folds: drawn once it is open
    if (!(r.clips || []).some((c) => c.status === "ready" && c.file)) filmHost.innerHTML = `<div class="muted" style="padding:10px 0">Make a scene first: post production edits the scenes.</div>`;
    else (async () => {
      if (!FILM_SENT.has(r.id)) { FILM_SENT.add(r.id); await sendSfxTimes(r).catch(() => {}); }
      if (filmHost.isConnected) ADDONS["film-editor"]?.inline(filmHost, { reel: r.id });
    })();
  });
  else FILM_SENT.delete(r.id);
  $$(".ps-pick").forEach((b) => b.onclick = () => { PS_PICK[r.id] = b.dataset.ps; render(); });
  $$(".ps-reveal").forEach((b) => b.onclick = () => { if (needAddOn("film-editor")) call("POST", `film-editor/reel/${r.id}/saves/${b.dataset.ps}/reveal`, {}).catch(() => {}); });
  $$(".ps-del").forEach((b) => b.onclick = () => {   // into Recently deleted
    if (!needAddOn("film-editor")) return;
    const x = (r.post_saves || []).find((y) => y.id === b.dataset.ps);
    if (!x || !confirm(`Delete the saved version “${x.name}”? It goes to Recently deleted (Settings), where it can be restored.`)) return;
    call("DELETE", `film-editor/reel/${r.id}/saves/${x.id}`).then(() => { toast(`“${x.name}” is in Recently deleted`); refresh(true); }).catch(() => {});
  });
  $(".re-post-use")?.addEventListener("click", (e) => { const edited = e.currentTarget.dataset.edited === "1";
    if (!needAddOn("film-editor")) return;   // (2026-12-08) without the add-on: the contact-the-administrator pop-up
    call("POST", `film-editor/reel/${r.id}/use`, { edited }).then(() => toast(edited ? "The Final video is the edited one" : "The Final video is the compiled one again")).catch(() => {}); });
  $$("[data-export]").forEach((b) => b.onclick = () => exportCopy(r, b.dataset.export, b));
  $$(".ex-speed").forEach((s) => { s.value = String(exportSpeed); });
  $("#del-reel").onclick = async () => {
    if (confirm(`Delete "${r.title}"? Its folder and its downloads folder go with it, to Recently deleted (⚙ ▾), where you can restore it. Posts already on Instagram/YouTube stay there.`)) { await call("DELETE", `reels/${r.id}`); go(p.id); }
  };
  const eye = $(".re-eye");   // (the Branding tab draws the player only inside the section that is open)
  if (eye) eye.onclick = (e) => {   // what's drawn over the video: on or off (remembered)
    prefs.reBare = !prefs.reBare; savePrefs();
    $(".re-stage").classList.toggle("bare", prefs.reBare);
    e.currentTarget.setAttribute("aria-pressed", String(!prefs.reBare));
    e.currentTarget.dataset.tip = prefs.reBare ? "Show the crop box and watermarks on the video" : "Hide the crop box and watermarks, to see the video as it is";
  };
  $("#split-script")?.addEventListener("click", () => splitScript(r));
  $("#script-from-scenes")?.addEventListener("click", () => {   // (2026-12-27) the writing desk may hold words not saved yet: they'd be lost
    if ($(".wd-inline.dirty")) return toast("Save the script first.");
    const was = r.script ?? "";
    act(`Updated the script of “${short(r.title)}” from its scenes`, () => call("POST", `reels/${r.id}/script-from-scenes`, {}), () => call("POST", `reels/${r.id}`, { script: was })).catch(() => {});
  });
  const desk = $("#main .wd-inline"); if (desk) writingDesk(r, desk);   // (2026-12-20) the writing desk, on the Script tab itself
  // tabs and the scene board
  wireTabBar(document, "btab", (k) => { RE.btab = k; render(); });   // the video's tabs below
  wireTabBar($(".fin-tabs"), "ftab", (k) => { RE.ftab = k; }, { panes: [".re-insp .fin-pane", "id"], panesIn: document });   // the Final video's tabs (2026-12-09)
  wireReviews(r);
  wireTabBar($(".cs-tabs"), "ctab", (k) => { RE.ctab = k; }, { panes: [".re-insp .cs-pane", "id"], panesIn: document });   // the clip's tabs: shown at once (what you typed stays)
  const strip = wireSceneStrip(v);
  // the sections: opening one is remembered; Crop & watermark draws (or takes away) the crop box on the video, and
  // Captions and Thumbnail show the finished video
  const seen = new Set(KEEP_OPEN);   // open as drawn: opening those again (keepOpen) isn't a change
  $$(".re-body details.pd-sec[id]").forEach((d) => d.addEventListener("toggle", () => {
    if (d.open === seen.has(d.id)) return;
    if (d.open) { seen.add(d.id); KEEP_OPEN.add(d.id); } else { seen.delete(d.id); KEEP_OPEN.delete(d.id); }
    if (d.id === "br-look" || d.id === "br-wm") setTimeout(render, 0);
    else if (d.open && ["cap-ed", "thumb-ed"].includes(d.id) && r.final && RE.sel !== "final") { RE.sel = "final"; setTimeout(render, 0); }
  }));
  // the scene's voice plays with its clip's video (as Build mixes it: 0.15 s after the clip's start), pausing and
  // jumping with it
  VOICE_SYNC.stop();
  if (c?.voice?.file && c.file && !lookOn) $(".re-stage")?.addEventListener("play", (e) => { if (e.target.tagName === "VIDEO") voiceWith(e.target, c); }, true);
  wireReelLook(r, p);
  wireReelBoardTabs(v);
  return strip;
}
// The video's Setup, Components and Publish tabs (whichever is drawn)
function wireReelBoardTabs(v) {
  const { r } = v;
  const vs = $("#video-style");
  if (vs) {
    const tp = $(".su-tpl-pick", vs);
    tp?.addEventListener("change", async (e) => {   // ＋ Add custom template…: pick one in a pop-up
      if (tp.value !== "__pick") { tp.dataset.prev = tp.value; return; }
      e.stopImmediatePropagation();
      tp.value = tp.dataset.prev || "";
      const id = await pickTemplate(`A template for “${short(r.title)}”`);
      if (!id) return;
      if (![...tp.options].some((o) => o.value === id)) { const o = new Option(tplOf(id)?.name || id, id); tp.querySelector('optgroup[label="Others"]').prepend(o); }
      tp.value = id; tp.dataset.prev = id;
      $("#vs-save").disabled = false; vs.classList.add("dirty");
    });
    // (2026-12-21) Templates sits in Setup now with its own Save: its changes don't mark the rest of Setup as changed
    const mine = (e) => !e.target.closest?.(".cmp-tpl");
    vs.addEventListener("input", (e) => { if (!mine(e)) return; $("#vs-save").disabled = false; vs.classList.add("dirty"); });
    vs.addEventListener("change", (e) => { if (!mine(e)) return; $("#vs-save").disabled = false; vs.classList.add("dirty"); });
    wireProjectVoices(r, { kind: "reels", project: v.p || reelProject(r) });   // its own voice cards (2026-12-02): saved by themselves
    $("#vs-save").onclick = () => { vs.classList.remove("dirty");
      editStep(`Changed the setup of “${short(r.title)}”`, `reels/${r.id}`, { ...readStyle(vs), sound: $("[data-vsound]", vs).value || null },
        { ...Object.fromEntries(SS_KEYS.map((k) => [k, r[k] ?? null])), sound: r.sound ?? null }, pagePath(), false).then(() => toast("Saved")).catch(() => vs.classList.add("dirty")); };
  }
  wireSound(r);
  wireBgm(r);
  wireCaptions(r);
  wireThumb(r);
  wireCards("images", $("#story-ed"), `reels/${r.id}/images`, r.images || [], `“${short(r.title)}”`);
  const ct = $(".cmp-tpl");
  if (ct) {
    wireTplChosen(ct);
    const was = JSON.stringify(r.templates || []), now = () => $$("[data-vtpl]", ct).map((x) => x.value);
    ct.addEventListener("change", () => { const d = JSON.stringify(now()) !== was; $(".cmp-tpl-save", ct).disabled = !d; ct.closest("details").classList.toggle("dirty", d); });
    $(".cmp-tpl-save", ct).onclick = () => { ct.closest("details").classList.remove("dirty");
      editStep(`Changed the templates of “${short(r.title)}”`, `reels/${r.id}`, { templates: now() }, { templates: r.templates || [] }, pagePath(), false).then(() => toast("Saved")).catch(() => {}); };
  }
  wireCards("videos", $("#vcards-ed"), `reels/${r.id}/videos`, r.videos || [], `“${short(r.title)}”`);
  wireCompElements(r, "reels");
  $(".cmp-from-img")?.addEventListener("click", () => addFromImages(`reels/${r.id}/images`, `“${short(r.title)}”`));
  $(".cmp-queue-missing")?.addEventListener("click", () => queueMissing(r.id));   // (2026-12-29) each missing picture in its connection's line
  publishing()?.wireVideo(r);
  $$("[data-mark]").forEach((b) => b.onclick = () => markPosted(r, b.dataset.pl, b.dataset.acc, b.dataset.mark === "1"));
  $(".pub-mark")?.addEventListener("click", () => markPosted(r, "", "", true));
  $(".pub-unmark")?.addEventListener("click", () => markPosted(r, "", "", false));
}
// The scene board: click a scene to work on it; drag one to change the order. {order, reorder}
function wireSceneStrip(v) {
  const { r } = v;
  const strip = $(".rb-strip");
  strip.addEventListener("click", (e) => {
    const b = e.target.closest("[data-pick]");
    if (!b) return;
    RE.sel = b.dataset.pick;
    render();
  });
  const order = r.clips.map((x) => x.id);
  const reorder = (o, label, was = order) => editStep(label, `reels/${r.id}/order`, { clip_ids: o }, { clip_ids: [...was] }).then(() => true, () => false);
  strip.addEventListener("dragstart", (e) => { const b = e.target.closest?.(".rb-card[data-pick]:not(.rb-final)"); if (!b) return; e.dataTransfer.setData("text/x-clip", b.dataset.pick); e.dataTransfer.effectAllowed = "move"; b.classList.add("dragging"); hideTip(); });
  strip.addEventListener("dragend", () => $$(".rb-card.dragging, .rb-card.drop-before, .rb-card.drop-after").forEach((x) => x.classList.remove("dragging", "drop-before", "drop-after")));
  const spot = (e) => { const b = e.target.closest(".rb-card[data-pick]:not(.rb-final)"); if (!b) return null; const rr = b.getBoundingClientRect(); return { b, after: e.clientX > rr.left + rr.width / 2 }; };
  strip.addEventListener("dragover", (e) => {
    if (!e.dataTransfer.types.includes("text/x-clip")) return;
    e.preventDefault();
    $$(".drop-before, .drop-after").forEach((x) => x.classList.remove("drop-before", "drop-after"));
    const s = spot(e); if (s) s.b.classList.add(s.after ? "drop-after" : "drop-before");
  });
  strip.addEventListener("drop", (e) => {
    const id = e.dataTransfer.getData("text/x-clip"), s = spot(e);
    if (!id || !s || s.b.dataset.pick === id) return;
    e.preventDefault();
    const o = order.filter((x) => x !== id);
    o.splice(o.indexOf(s.b.dataset.pick) + (s.after ? 1 : 0), 0, id);
    if (o.join() !== order.join()) reorder(o, `Moved ${clipLabel(r.clips[order.indexOf(id)], order.indexOf(id))} in “${short(r.title)}”`);
  });
  return { order, reorder };
}
// The chosen clip's own buttons and fields (its inspector and the player's buttons)
function wireReelClip(v, { order, reorder }) {
  const { r, c, ci } = v;
  const el = $(".re-clip[data-clip]");
  if (!el || !c) return;
  const i = ci, base = `reels/${r.id}/clips/${c.id}`;
  const k = { r, c, i, base, el };
  wireClipEdits(k, order, reorder);
  wireClipPictures(k);
  // (2026-12-24, owner) the scene's voice is a section under the Template editor (#cs-voice), outside the clip panel: wired on its own; the
  // voice studio in it is drawn once the section is open
  const vsec = $("#cs-voice");
  if (vsec) { wireClipVoice({ ...k, el: vsec }); if ($("[data-vs-host]", vsec)) lazySection(vsec, () => mountVoiceStudio(k, vsec)); }
  wireClipMaking(k);
  wireClipCrop(k);
  $(".c-del", el)?.addEventListener("click", () => modal(`<h2>Delete “${esc(clipLabel(c, i))}”?</h2>
    <p class="muted" style="margin:8px 0 0">${c.file ? "This clip and its video files" : "This clip"} move to <b>Recently deleted</b> (⚙ ▾), where you can restore ${c.file ? "them" : "it"}.</p>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" class="danger">🗑 Delete</button></div>`,
    () => call("DELETE", base).then(() => { toast(`Deleted ${clipLabel(c, i)}: it's in Recently deleted`); return true; }).catch(() => false)));
  const tpl = $("#main .stp-inline");   // (2026-12-20) the scene's template editor, in its box under the video
  if (tpl) lazySection(tpl.closest("details"), () => sceneTplDialog(r, c, i, base, null, tpl));   // (2026-12-24) once its section is open
  onFiles($(".c-file", el), async ([f]) => {
    if (!f) return;
    toast("Adding " + f.name + "…");
    await upload(`${base}/upload`, f);
  });
}
