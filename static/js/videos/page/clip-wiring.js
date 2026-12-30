// moving it, its idea and note, its scene settings and template, renaming it, building it here
function wireClipEdits(k, order, reorder) {
  const { r, c, i, base, el } = k;
  // (2026-12-18) The order as it is now (not as the page was drawn), one move at a time: both buttons wait until the
  // page has redrawn with the new order, so a quick second press moves the same clip again instead of swapping it back.
  const move = (d) => {
    const now = (reelFull(r.id, false) || r).clips.map((x) => x.id), at = now.indexOf(c.id);
    if (at < 0 || at + d < 0 || at + d >= now.length) return;
    $$(".c-up, .c-down", el).forEach((b) => { b.disabled = true; });
    const o = [...now]; [o[at], o[at + d]] = [o[at + d], o[at]];
    RE.sel = c.id;   // the moved clip stays chosen
    const full = reelFull(r.id, false), prev = full?.clips;   // shown in the new order at once; put back if the studio says no
    if (full) full.clips = o.map((id) => prev.find((x) => x.id === id));
    reorder(o, `Moved ${clipLabel(c, at)} of “${short(r.title)}” ${d < 0 ? "earlier" : "later"}`, now)
      .then((ok) => { if (!ok && full) { full.clips = prev; render(); } });
  };
  $(".c-up", el) && ($(".c-up", el).onclick = () => move(-1));
  $(".c-down", el) && ($(".c-down", el).onclick = () => move(1));
  $(".c-prompt", el) && ($(".c-prompt", el).onchange = (e) => editStep(`Changed clip ${i + 1}'s ${r.kind === "clipping" ? "moment" : "idea"} in “${short(r.title)}”`, base, { prompt: e.target.value }, { prompt: c.prompt || "" }).catch(() => {}));
  wireEditFields($(".clip-edit .edit-fields", el), r, c, i);
  $(".c-desc", el) && ($(".c-desc", el).onchange = (e) => editStep(`Changed clip ${i + 1}'s note in “${short(r.title)}”`, base, { description: e.target.value }, { description: c.description || "" }).catch(() => {}));
  $(".c-split", el)?.addEventListener("click", () => splitClip(r, c, i));
  $(".vo-remake", el)?.addEventListener("change", (e) => editStep(`${e.target.checked ? "Marked" : "Unmarked"} the voice of ${clipLabel(c, i)} as needing a remake in “${short(r.title)}”`, base,
    { voice_remake: e.target.checked }, { voice_remake: !!c.voice_remake }, pagePath(), false).catch(() => {}));   // its Voice tab: Needs remake
  $(".c-cancel-build", el)?.addEventListener("click", async (e) => {   // (2026-12-08) stop making this one scene
    const b = e.target.closest("button"); b.disabled = true; b.textContent = "Cancelling…";
    await call("DELETE", `builds/${r.id}--${c.id}`).then(() => toast(`Cancelled making ${clipLabel(c, i)}.`)).catch(() => {});
    buildsPoll(); refresh(true);
  });
  $(".c-export", el)?.addEventListener("click", (e) => exportCopy(r, "clip:" + c.id, e.target.closest("button")));   // (Clip details, 2026-12-01)
  $(".c-dup", el)?.addEventListener("click", () => duplicateClip(r, c, i));
  // (2026-12-24) the expressive voice's fields are in the Voice studio section (#cs-voice), outside this panel: both are read the same way
  [el, $("#cs-voice")].filter(Boolean).forEach((root) => $$("[data-sc]", root).forEach((f) => f.addEventListener("change", () => {   // a scene's own narration, text, camera, length, maker
    const k = f.dataset.sc, v = readScene(root)[k];
    editStep(`Changed the ${k.replace(/_/g, " ")} of ${clipLabel(c, i)} in “${short(r.title)}”`, base, { [k]: v }, { [k]: c[k] ?? null }, pagePath(), false).catch(() => {});
  })));
  wireSceneCamera({ r, c, i, base, el });   // (videos/scene-camera.js)
  $(".sc-tpl-ed", el)?.addEventListener("click", () => {   // (2026-12-20) its box under the video when it's there (on the part asked for), else the pop-up
    const box = $("#main .stp-inline");
    if (!box) return sceneTplDialog(r, c, i, base);
    const sec = box.closest("details"); if (sec) { sec.open = true; sec._go?.(); }   // (2026-12-24) its section opens, and draws
    if (STP_OPEN[c.id]) sceneTplDialog(r, c, i, base, null, box);
    (sec || box).scrollIntoView({ block: "start", behavior: "smooth" });
  });
  // (2026-12-19, owner) the Scene tab's ✎ This scene only / 🏞 Background / 🖼 Pictures / 📊 Smart overlays buttons are gone: all of it is in
  // the template editor (the box under the video), Smart overlays under its Blocks → 📊 Smart overlays
  $$("[data-ov]", el).forEach((f) => f.addEventListener("change", () => {   // a part of its template, for this scene only
    const ov = Object.fromEntries($$("[data-ov]", el).filter((x) => x.value).map((x) => [x.dataset.ov, x.value]));
    editStep(`Changed a part of the template in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { overrides: ov }, { overrides: c.overrides || {} }, pagePath(), false).catch(() => {});
  }));
  $(".c-name", el)?.addEventListener("dblclick", (e) => {   // rename: Enter or leaving the box keeps it, Esc doesn't; empty = "Clip <n>"
    e.preventDefault(); e.stopPropagation(); hideTip();
    const span = e.currentTarget, box = document.createElement("input");
    box.className = "c-name-in"; box.maxLength = 60; box.value = c.name || ""; box.placeholder = `Clip ${i + 1}`;
    span.replaceWith(box); box.focus(); box.select();
    let done = false;
    const finish = (keep) => {
      if (done) return; done = true;
      const name = box.value.trim();
      box.replaceWith(span);
      if (!keep || name === (c.name || "")) return;
      span.textContent = name || `Clip ${i + 1}`;
      editStep(`Renamed clip ${i + 1} of “${short(r.title)}”`, base, { name }, { name: c.name || "" }).catch(() => {});
    };
    box.addEventListener("keydown", (k) => { if (k.key === "Enter") { k.preventDefault(); finish(true); } if (k.key === "Escape") finish(false); k.stopPropagation(); });
    box.addEventListener("blur", () => finish(true));
    box.addEventListener("click", (k) => k.stopPropagation());
  });
  $(".c-make", el)?.addEventListener("click", async (e) => {   // draw the scene and have this Mac's renderer make it
    const parts = sceneParts(r, c);
    if (!parts) return toast("Pick a template for this scene first (Scene → Template).");
    if (parts.missing.length && !confirm(`This scene has no ${parts.missing.join(" or ")}, so that part will be left empty. Make it anyway?`)) return;
    const b = e.currentTarget; b.disabled = true; b.textContent = "⏳";
    const d = await renderScene(r, c, i);
    if (d) toast(`${clipLabel(c, i)} is made`);
    else { b.disabled = false; b.textContent = "▶"; }
  });
}
// its pictures: characters, things, their sizes and morphs, its background
function wireClipPictures(k) {
  const { r, c, i, base, el } = k;
  $(".sp-more", el)?.addEventListener("click", () => { const n = $$('[data-pic="things"]', el).length; SP_MORE[c.id] = Math.min(MAX_THINGS, n + 1); (SP_UI[c.id] ||= { tab: {} }).who = `t${n}`; KEEP_OPEN.add("cs-pics"); render(); });
  $(".sp-morec", el)?.addEventListener("click", () => { const n = $$('[data-pic="characters"]', el).length; SP_MOREC[c.id] = Math.min(MAX_CHARS, n + 1); (SP_UI[c.id] ||= { tab: {} }).who = `c${n}`; KEEP_OPEN.add("cs-pics"); render(); });
  $(".sp-who", el)?.addEventListener("change", (e) => { const ui = SP_UI[c.id] ||= { tab: {} }; ui.who = e.target.value; $$(".sp-member", el).forEach((m) => { m.hidden = m.dataset.who !== ui.who; }); });
  $$(".sp-member", el).forEach((m) => wireTabBar(m, "spt", (k) => { (SP_UI[c.id] ||= { who: m.dataset.who, tab: {} }).tab[m.dataset.who[0]] = k; }, { panes: [".sp-comp", "data-spc"] }));
  // (2026-12-03) a picture's variant in this scene, and the moments it changes
  const saveVar = (box, change, what) => {
    const own = c.images || {}, key = box.dataset.key, vs = structuredClone(own.variants || {}), cur = vs[key] || {};
    change(cur);
    if (!cur.use) delete cur.use;
    if (!(cur.switch || []).length) delete cur.switch;
    if (Object.keys(cur).length) vs[key] = cur; else delete vs[key];
    const images = { ...own, variants: vs };
    if (!Object.keys(vs).length) delete images.variants;
    KEEP_OPEN.add(key === "place" ? "cs-bg" : "cs-pics");
    editStep(`${what} in ${clipLabel(c, i)}`, base, { images }, { images: own }, pagePath(), false).catch(() => {});
  };
  const swOf = (box) => $$(".spv-row", box).map((row) => { const style = $(".spv-style", row)?.value || "cut", dur = Number($(".spv-dur", row)?.value);
    return { to: $(".spv-to", row).value, when: $(".spv-when", row).value, ...(Number($(".spv-off", row).value) ? { offset: Math.max(-5, Math.min(30, Number($(".spv-off", row).value))) } : {}),
      ...(style !== "cut" ? { style, ...(dur ? { duration: Math.max(0.1, Math.min(5, dur)) } : {}) } : {}) }; });
  $$(".spv", el).forEach((box) => {
    const im = mediaOf("images", box.dataset.img);
    $$(".spv-card", box).forEach((b) => b.onclick = () => saveVar(box, (cur) => {
      const p = picOf(r, box.dataset.spic), cardV = p?.card?.variant || "";
      cur.use = b.dataset.v === (cardV || im?.variant_id || "default") ? "" : b.dataset.v;   // as its card: nothing kept
    }, `Showed “${b.textContent.trim()}”`));
    $(".spv-reset", box)?.addEventListener("click", () => saveVar(box, (cur) => { cur.use = ""; }, "Back to the card's variant"));
    $(".spv-add", box)?.addEventListener("click", () => saveVar(box, (cur) => {   // to one it isn't showing then
      if (box.dataset.key === "all") { const names = [...$(".spv-to", box)?.options || []].map((o) => o.value); const first = c.images || {}, ids = [first.place, ...(first.characters || []), ...(first.things || [])].filter(Boolean);
        const all = [...new Set(ids.flatMap((pid) => variantsOf(picOf(r, pid)?.image).filter((v) => !v.default).map((v) => v.name)))];
        cur.switch = [...swOf(box), { to: all[0] || names[0] || "Night", when: "end", offset: -2, style: "fade", duration: 1.5 }]; return; }
      const shown = $(".spv-card.on", box)?.dataset.v, last = swOf(box).at(-1)?.to || shown, to = variantsOf(im).find((v) => v.id !== last)?.id || last;
      cur.switch = [...swOf(box), { to, when: "word:first" }];
    }, "Added a variant change"));
    box.addEventListener("change", (e) => { if (e.target.closest(".spv-row")) saveVar(box, (cur) => { cur.switch = swOf(box); }, "Changed when a variant changes"); });
    $$(".spv-del", box).forEach((b) => b.onclick = () => saveVar(box, (cur) => { cur.switch = swOf(box).filter((_, k) => k !== Number(b.closest(".spv-row").dataset.k)); }, "Removed a variant change"));
  });
  $$(".sp-var-edit", el).forEach((b) => b.onclick = () => mediaEdit("images", b.dataset.img, "variants"));
  $$(".sp-faces, .sp-talks, .sp-lipsync", el).forEach((sel) => sel.addEventListener("change", () => {   // (2026-12-03) which way it looks, who talks: this scene's layer
    const own = c.images || {}, layers = { ...(own.layers || {}) }, key = sel.dataset.key, l = { ...(layers[key] || {}) }, f = sel.matches(".sp-faces") ? "faces" : sel.matches(".sp-lipsync") ? "lipsync" : "talks";
    if (!sel.value) delete l[f]; else l[f] = f === "faces" ? sel.value : sel.value === "yes";
    if (Object.keys(l).length) layers[key] = l; else delete layers[key];
    KEEP_OPEN.add("cs-pics");
    editStep(`Changed how ${key.replace("characters.", "character ").replace("things.", "thing ")} ${f === "faces" ? "faces" : f === "lipsync" ? "lip-syncs" : "talks"} in ${clipLabel(c, i)}`, base, { images: { ...own, layers } }, { images: own }, pagePath(), false).catch(() => {});
  }));
  $$(".sp-carry", el).forEach((sel) => sel.addEventListener("change", () => {   // a character's loops across the cut (kept in the scene's layers)
    const own = c.images || {}, layers = { ...(own.layers || {}) }, key = `characters.${sel.dataset.i}`, l = { ...(layers[key] || {}) };
    if (sel.value === "place") delete l.carry; else l.carry = sel.value;
    if (Object.keys(l).length) layers[key] = l; else delete layers[key];
    KEEP_OPEN.add("cs-pics");
    editStep(`Changed how character ${Number(sel.dataset.i) + 1} goes on across the cut in ${clipLabel(c, i)}`, base, { images: { ...own, layers } }, { images: own }, pagePath(), false)
      .then(() => toast(sel.value === "never" ? "It starts fresh in this scene" : "Its loops go on from the scene before (Compile makes the scene again)")).catch(() => {});
  }));
  $$(".sp-morph", el).forEach((b) => b.onclick = () => { const k = `${c.id}:${b.dataset.mk}`; if (MORPH_OPEN.has(k)) MORPH_OPEN.delete(k); else MORPH_OPEN.add(k); KEEP_OPEN.add(b.dataset.mk === "place" ? "cs-bg" : "cs-pics"); render(); });
  wireMorphs(el, r, c, i, base);
  wireSceneBg(el, r, c, i, base);
  $$(".sp-del", el).forEach((b) => b.onclick = () => { const n = Number(b.dataset.i), now = dropThing(c, n);
    editStep(`Took thing ${n + 1} out of ${clipLabel(c, i)}`, base, now, { images: c.images || {} }, pagePath(), false).catch(() => {}); });
  $$("[data-pic]", el).forEach((btn) => btn.addEventListener("click", async () => {   // this scene's own pictures, chosen in the picker
    const label = { place: "The place", characters: `Character ${Number(btn.dataset.i) + 1}`, things: `Thing ${Number(btn.dataset.i) + 1}` }[btn.dataset.pic];
    const v = await pickCard(r, { title: `${label} in ${clipLabel(c, i)}`, kind: btn.dataset.kind, noneLabel: "None" });   // the video's and project's cards
    if (v === null) return;
    btn.dataset.val = v;
    if (!$('[data-pic="characters"], [data-pic="things"]', el)) {   // (2026-12-08) only the place shown (the template pop-up's Backgrounds): the rest stays
      const oi = c.images || {}, now = { ...oi };
      if (v) now.place = v; else delete now.place;
      if (v !== oi.place && oi.variants?.place) { now.variants = { ...oi.variants }; delete now.variants.place; if (!Object.keys(now.variants).length) delete now.variants; }
      if (!v && oi.morphs?.place) { now.morphs = { ...oi.morphs }; delete now.morphs.place; if (!Object.keys(now.morphs).length) delete now.morphs; }
      editStep(`Changed the place in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: now }, { images: oi }, pagePath(), false).catch(() => {});
      return;
    }
    const now = { place: $('[data-pic="place"]', el) ? "" : c.images?.place || "", characters: [], things: [] };   // the place is in the BG tab (not drawn while it shows a video)
    $$("[data-pic]", el).forEach((f) => { const val = f.dataset.val; if (!val) return; if (f.dataset.pic === "place") now.place = val; else now[f.dataset.pic][Number(f.dataset.i)] = val; });
    const keptC = now.characters.map((v, k) => v ? k : -1).filter((k) => k >= 0);
    now.characters = now.characters.filter(Boolean);
    const sizes = $$(".sp-size", el).map((s) => Number(s.value)), kept = now.things.map((v, k) => v ? k : -1).filter((k) => k >= 0);
    now.things = now.things.filter(Boolean);
    now.thing_sizes = now.things.length ? kept.map((k) => sizes[k]) : sizes;   // each size stays with its thing
    const om = c.images?.morphs || {}, morphs = {};   // and each morph with its picture (a picture swapped keeps its slot's morph)
    if (now.place && om.place) morphs.place = om.place;
    keptC.forEach((k, n) => { if (om[`characters.${k}`]) morphs[`characters.${n}`] = om[`characters.${k}`]; });
    kept.forEach((k, n) => { if (om[`things.${k}`]) morphs[`things.${n}`] = om[`things.${k}`]; });
    if (Object.keys(morphs).length) now.morphs = morphs;
    const ol = c.images?.layers || {}, layers = {};
    keptC.forEach((k, n) => { if (ol[`characters.${k}`]) layers[`characters.${n}`] = ol[`characters.${k}`]; });
    kept.forEach((k, n) => { if (ol[`things.${k}`]) layers[`things.${n}`] = ol[`things.${k}`]; });
    if (Object.keys(layers).length) now.layers = layers;
    const ov = c.images?.variants || {}, oi = c.images || {}, variants = {};   // (2026-12-03) a variant stays with its picture (not with a new one)
    if (now.place && ov.place && now.place === oi.place) variants.place = ov.place;
    keptC.forEach((k, n) => { if (ov[`characters.${k}`] && (oi.characters || [])[k] === now.characters[n]) variants[`characters.${n}`] = ov[`characters.${k}`]; });
    kept.forEach((k, n) => { if (ov[`things.${k}`] && (oi.things || [])[k] === now.things[n]) variants[`things.${n}`] = ov[`things.${k}`]; });
    if (Object.keys(variants).length) now.variants = variants;
    editStep(`Changed the pictures in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: now }, { images: c.images || {} }, pagePath(), false).catch(() => {});
  }));
  $$(".sp-size", el).forEach((sel) => sel.addEventListener("change", () => {   // a thing's own size in this scene (50–200%)
    const own = c.images || {}, sizes = $$(".sp-size", el).map((s) => Number(s.value));
    editStep(`Changed a thing's size in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: { ...own, thing_sizes: sizes } }, { images: own }, pagePath(), false).catch(() => {});   // (its morphs stay: ...own)
  }));
  $(".sp-clear", el)?.addEventListener("click", () => {   // characters and things only: the background (BG tab) stays
    const own = c.images || {}, keep = own.place ? { place: own.place, ...(own.morphs?.place ? { morphs: { place: own.morphs.place } } : {}), ...(own.variants?.place ? { variants: { place: own.variants.place } } : {}) } : {};
    editStep(`Cleared the images chosen for ${clipLabel(c, i)}`, base, { images: keep }, { images: own }, pagePath(), false).catch(() => {});
  });
}
// its voice: who speaks, making it here, playing it, its lines
// (2026-12-08, owner: "clip-level voice: several audios, each with a start") More voice pieces after the scene's voice:
// each one of your audios (Catalog → Audios), starting after the one before (plus a gap) or at a moment of the scene
// (plus seconds), with what it says (its words are timed once, so the captions and the mouth follow it). Saved at once.
const VM_MAX = 5;
// A scene that isn't drawn from a template (a made or imported video) has no moments the page can know: its pieces start
// after the voice, one after another (a piece at "start" starts at its seconds; any other moment follows the one before).
const voiceChain = (c) => { let end = c.voice?.duration ? c.voice.duration + 0.15 : 0;
  return (c.voice_more || []).map((x) => { const off = Number(x.offset) || 0, at = Math.max(0, x.start === "start" ? off : end + Math.max(0, off)); end = at + (Number(x.duration) || 0); return { audio: x.audio, at: Math.round(at * 100) / 100 }; }); };
const voiceMoreList = (c) => (c.voice_more || []).map(({ audio, start, offset, text }) => ({ audio, start, ...(offset ? { offset } : {}), ...(text ? { text } : {}) }));
// (2026-12-08, owner: "each of the voices have all 3: ✨ Generate, Upload and Voiceover") how each piece gets its audio,
// like the scene's own voice: VM_WAY[clip:k] is the way shown under it (not saved); VM_DRAFT[clip] a piece being added
// that has no audio yet (a row with its words and the three ways; saved once one of them gives it its audio)
const VM_WAY = {}, VM_DRAFT = {};
function vmWays(r, c, k, x, draft) {   // → {tools, tabs, pane}: what edits a piece, the ways to replace it, and the one picked
  const key = `${c.id}:${k}`, way = VM_WAY[key];
  const pvs = [...(r.voices || []), ...(reelProject(r)?.voices || [])], models = (S.local_models || []).filter((m) => m.role === "voice");
  const pane = way === "generate" ? `<div class="row vm-pane" style="gap:6px;flex-wrap:wrap;margin-top:8px">${pvs.length ? `<select class="vm-pick" aria-label="Speaks with" style="width:auto;max-width:240px"><option value="">Speaks with the scene's voice</option>${optionList(pvs)}</select>` : ""}
      ${models.some((x) => x.acting?.directions) ? `<input class="vm-dir" maxlength="300" list="vo-dir-list" placeholder="How to say it (optional)" aria-label="How to say it, for voice models that take written directions" style="width:auto;max-width:240px">` : ""}
      <button type="button" class="small vm-make" ${models.length ? "" : "disabled data-tip=\"Add a voice model in Connections → Audio → Locally hosted\""}>✨ Make it from its words</button>
      ${models.length ? "" : `<span class="muted" style="font-size:var(--size-small)">No voice model on this Mac yet: upload or record it instead.</span>`}</div>`
    : way === "upload" ? `<label class="add-drop vm-drop" style="margin-top:8px">⬆ Choose a voice file from your Mac (MP3, M4A, WAV, AAC, OGG or FLAC)…<input type="file" class="vm-file" hidden accept=".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*"></label>`
    : way === "voiceover" ? `<div class="vo-pane vo-studio-pane" style="margin-top:8px">${studioHost(k)}</div>` : "";
  const tools = draft ? "" : voiceToolsRow({ has: (S.audio || []).some((a) => a.id === x.audio), open: way === "edit" }) + (way === "edit" ? `<div class="vo-pane vo-studio-pane" style="margin-top:8px">${studioHost(k, true)}</div>` : "");
  return { tabs: voTabs(way === "edit" ? "" : way || "", "vm-way"), pane, tools };
}
