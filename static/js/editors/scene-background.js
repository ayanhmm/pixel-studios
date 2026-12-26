// ---- A scene's BG tab: its background, a picture (its place, with a morph and, if wanted, subtle motion on top:
// drifting light particles, slow clouds or a parallax drift, all CSS, nothing to download) or a video (from the
// video's and project's videos, from a start point, looped, muted, with a morph).
const BG_KIND = {};   // clip id → "image" | "video" | "stage" (a 3D scene) shown before anything is saved
/** The library picture of a scene's place when it is a 3D scene, else null. */
const stageOf = (r, c) => { const im = c.images?.place && picOf(r, c.images.place)?.image; return im?.scene3d ? im : null; };
function sceneBg(r, c) {
  const own = c.images || {}, bg = c.bg || {}, kind = bg.same ? "same" : BG_KIND[c.id] || (bg.video ? "video" : stageOf(r, c) ? "stage" : "image");
  const img = (id) => { const p = picOf(r, id); return p && { name: p.name, url: (p.url || "").replace(/^\//, "") }; }, m = (own.morphs || {}).place, open = MORPH_OPEN.has(`${c.id}:place`);
  const vids = cardsOf(r).videos, vref = vidRefOf(r, bg.video), v = vref?.video;
  const morphB = (has) => has ? `<button type="button" class="ghost small icon-only sp-morph ${morphOn(m) ? "on" : ""}" data-mk="place" aria-expanded="${open}" data-tip="Morph: darken, soften, tint, flip… (this scene only)" aria-label="Morph the background">◐</button>` : "";
  const motionOwnHere = Array.isArray(bg.motion) || typeof bg.motion === "string", mo = motionOwnHere ? motionList(bg.motion) : motionList(tplOf(c.template_effective)?.bg_motion);   // its own, else its template's (2026-12-02)
  const prev = sceneAt(r, c, -1), from = bg.same ? bgClipOf(r, c) : null;
  const hint = bg.same ? "same as the scene before" : vref ? `video · ${short(vref.name, 24)}` : own.place ? `picture${mo.length ? ` · ${mo.length === 1 ? BG_MOTIONS.find(([k]) => k === mo[0])[1].toLowerCase() : mo.length + " motions"}` : ""}` : "none";
  const imagePart = `<div class="ss-grid" style="margin-top:8px">
      <label>Picture</label><span class="sp-row"><button type="button" class="sp-pick" data-pic="place" data-i="0" data-kind="place" data-val="${esc(own.place || "")}" data-tip="Choose a place card (this video's or the project's)">
        <span class="sp-thumb">${img(own.place)?.url ? `<img src="/${esc(img(own.place).url)}" alt="" style="${esc(morphThumbCss(m))}">` : img(own.place) ? "📍" : "—"}</span><span class="sp-name">${img(own.place) ? `${esc(img(own.place).name)}${morphBadge(m) ? `<span class="sp-badge">${esc(morphBadge(m))}</span>` : ""}` : "None"}</span><span class="muted">▾</span></button>${morphB(img(own.place)?.url)}</span>
      ${img(own.place)?.url && open && !vref ? `<div class="sp-mpanel">${morphEditor("place", img(own.place), m)}</div>` : ""}
      ${own.place && !vref ? `<label>Variant</label><div>${variantPane(r, c, "place", own.place)}</div>` : ""}
      <label>Motion on top</label><div><span class="muted" style="font-size:var(--size-small)">${mo.length ? esc(mo.map((k) => BG_MOTIONS.find(([x]) => x === k)?.[1] || k).join(", ")) : "None"} · ${motionOwnHere ? "this scene's own" : "as its template"}</span> <button type="button" class="ghost small bg-mo-ed" data-tip="Change it in this scene's template pop-up → Backgrounds → Motion on top">✎ Change</button>
        ${help("Subtle movement drawn over the picture (CSS, nothing to download). It's part of the template now (2026-12-02): Template blocks → Backgrounds → Motion on top. ✎ Change opens this scene's template pop-up there, to change it for this scene only.")}</div></div>`;
  const videoPart = `<div style="margin-top:8px">${vids.length ? `<div class="bg-vids">${vids.map((x) => { const vv = vidOf(x.video); return `<button type="button" class="bg-vid ${x.id === bg.video ? "on" : ""}" data-vid="${esc(x.id)}" aria-pressed="${x.id === bg.video}" data-tip="${esc(vv ? `${x.name} · ${secs(vv.duration)} s · ${vqName(vv.quality)}` : `${x.name}: no video yet${x.gen ? " (generated at Compile)" : ""}`)}">${vv && vidPoster(vv) ? `<img src="${esc(vidPoster(vv))}" alt="">` : `<span class="bg-none">🎞 ${x.gen ? "✨" : "no video yet"}</span>`}<span>${esc(short(x.name, 22))}</span></button>`; }).join("")}</div>`
      : `<div class="muted" style="font-size:var(--size-small)">This video and its project have no video cards yet: add them in Components → Videos, or on the project's page → Components → Videos (link one from Catalog → Videos, or generate one).</div>`}
    ${vref ? `<div class="ss-grid" style="margin-top:8px">${v ? `<label>Starts at</label><span class="row" style="gap:6px"><input type="number" class="bg-start" min="0" max="${Math.max(0, Math.floor(v.duration - 0.5))}" step="0.5" value="${secs(bg.start || 0)}" style="width:80px"><span class="muted" style="font-size:var(--size-small)">s into it (of ${secs(v.duration)} s); it loops for the scene's length, muted</span></span>` : `<label>Video</label><span class="muted" style="font-size:var(--size-small)">“${esc(vref.name)}” has no video yet${vref.card?.gen ? ": Compile generates it first" : ": link or generate one on its card"}.</span>`}
      <label>Look</label><span class="sp-row">${morphB(true)}<span class="muted" style="font-size:var(--size-small)">${esc(morphBadge(m) || "as it is")}</span><button type="button" class="ghost small bg-novid" data-tip="Back to the picture">✕ No video</button></span>
      ${open && v ? `<div class="sp-mpanel">${morphEditor("place", { url: (v.poster_url || v.url) }, m)}</div>` : ""}</div>` : ""}</div>`;
  const st = stageOf(r, c);
  const flat = st && (blockOf((c.overrides || {}).background || tplOf(c.template_effective)?.slots?.background)?.motion === "colour");
  const stagePart = `<div style="margin-top:8px">${flat ? `<div style="margin-bottom:8px;color:var(--warn);font-size:var(--size-small)">This scene's background block is Solid colour, so the 3D scene is hidden behind it. Choose Still in Backgrounds → Block.</div>` : ""}${st ? `<div class="bg-vids"><span class="bg-vid on"><img src="/${esc(st.url)}" alt=""><span>${esc(short(st.name, 22))}</span></span></div>` : `<div class="muted" style="font-size:var(--size-small)">Your 3D characters walking and talking in a town, with camera cuts. Choose one you made, or make one first.</div>`}
      <div class="row" style="gap:6px;margin-top:8px;flex-wrap:wrap"><button type="button" class="ghost small bg-stage">${st ? "Choose another" : "Choose a 3D scene"}</button>${addOn("3d-scenes") ? `<button type="button" class="ghost small bg-stage-make" data-tip="${st ? "Opens it in the 3D scene maker, with this scene's voice to hear and fit it to" : "Opens the 3D scenes tool in the Workshop"}">${st ? "Change it with this voice" : "Make one"}</button>` : ""}${st ? `<button type="button" class="ghost small bg-nostage">✕ No 3D scene</button>` : ""}</div></div>`;
  return `<details class="pd-sec bg-box" id="cs-bg"><summary>BG <span class="ep-hint">${esc(hint)}</span> ${help("This scene's background: a picture (its place) or a video. Only this video's and its project's images and videos are offered: add more in Components → Images / Videos, or on the project's page. A video plays muted and loops for the scene's length; its morph darkens or softens it like a picture's.")}</summary>
    <div class="row" style="gap:6px;margin-top:6px" role="group" aria-label="Kind of background"><button type="button" class="tog small bg-kind" data-k="image" aria-pressed="${kind === "image"}">Picture</button><button type="button" class="tog small bg-kind" data-k="video" aria-pressed="${kind === "video"}">Video</button>${addOn("3d-player")?.backdrop || st ? `<button type="button" class="tog small bg-kind" data-k="stage" aria-pressed="${kind === "stage"}" data-tip="A 3D scene: your characters in a town, with camera cuts">3D scene</button>` : ""}
      <button type="button" class="tog small bg-kind" data-k="same" aria-pressed="${kind === "same"}" ${prev ? "" : "disabled"} data-tip="${prev ? "Keep the scene before's background (its picture or video, look and motion), with no transition on it" : "The first scene has no scene before it"}">Same as the scene before</button></div>
    ${kind === "same" ? `<div class="muted" style="font-size:var(--size-small);margin-top:8px">It keeps the background of ${from ? `<b>${esc(clipLabel(from, (r.clips || []).indexOf(from)))}</b>` : "the scene before"}: its picture or video, look and motion go on from where they were, and the transition between the two scenes moves only the people, things and words. Change it there.</div>` : kind === "video" ? videoPart : kind === "stage" ? stagePart : imagePart}${sceneBgElements(r, c)}</details>`;
}
// The BG tab's Elements (2026-12-01): the scene's background elements (its template's, or its own), and adding only the
// ready ones of this video and its project (Components → BG Elements; a copy). Changing what one does or its picture is in
// ✎ Change the template for this scene only → Backgrounds → Elements.
const bgReady = (r) => [...(r.elements || []).map((x) => ({ ...x, group: "This video" })), ...(projectOf(r.project)?.elements || []).map((x) => ({ ...x, group: `The project (${projectOf(r.project)?.name || ""})` }))];
function sceneBgElements(r, c) {
  const t = tplOf(c.template_effective), own = Array.isArray(c.elements), list = own ? c.elements : t?.elements || [], ready = bgReady(r);
  const label = (x) => { const same = ready.find((y) => y.element === x.element && (y.image || "") === (x.image || "")); return `${same ? `<b>${esc(same.name)}</b> · ` : ""}${esc(blockOf(x.element)?.name || "?")} · ${esc(imageOf(x.image)?.name || "no picture yet")}`; };
  const groups = [...new Set(ready.map((x) => x.group))];
  const add = list.length >= MAX_ELEMENTS ? `<span class="muted" style="font-size:var(--size-small)">At most ${MAX_ELEMENTS}.</span>`
    : ready.length ? `<select class="bge-add" style="width:auto" aria-label="Add an element"><option value="">＋ Add an element…</option>${groups.map((g) => `<optgroup label="${esc(g)}">${ready.map((x, k) => x.group !== g ? "" : `<option value="${k}">${esc(x.name)} · ${esc(blockOf(x.element)?.name || "?")}</option>`).join("")}</optgroup>`).join("")}</select>`
    : `<span class="muted" style="font-size:var(--size-small)">No ready elements yet: make them in Components → BG Elements (this video's, or the project's page).</span>`;
  return `<div class="re-pane-h" style="margin-top:14px">Elements <span class="muted" style="font-weight:normal">${own ? "this scene's own" : t ? "as its template" : ""}</span> ${help("Things moving in the background: birds flying across, stars twinkling, the sun shining. Only the ready ones of this video and its project are offered (Components → BG Elements). To change what one does or its picture, use ✎ Change the template for this scene only → Backgrounds → Elements.")}</div>
    ${list.length ? `<div class="bge-list">${list.map((x, k) => { const im = imageOf(x.image); return `<div class="row bge-row" data-k="${k}" style="gap:8px;margin-top:6px;align-items:center"><span class="sp-thumb">${im ? `<img src="/${esc(im.url)}" alt="">` : "?"}</span><span class="grow" style="font-size:var(--size-note)">${label(x)}</span>
      <button type="button" class="mini-btn bge-del" aria-label="Take it off this scene" data-tip="Take it off this scene">${ICON.cross}</button></div>`; }).join("")}</div>` : `<div class="muted" style="font-size:var(--size-small);margin-top:4px">None in this scene.</div>`}
    <div class="row" style="gap:6px;margin-top:8px;flex-wrap:wrap">${add}${own ? `<button type="button" class="ghost small bge-reset" data-tip="Back to its template's elements">↺ As the template</button>` : ""}</div>`;
}
function wireSceneBg(el, r, c, i, base) {
  const bg = c.bg || {}, save = (now, what) => editStep(`${what} in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { bg: now }, { bg: c.bg || {} }, pagePath(), false).catch(() => {});
  $$(".bg-kind", el).forEach((b) => b.onclick = () => {
    if (b.dataset.k === "same") { if (!bg.same) { KEEP_OPEN.add("cs-bg"); save({ same: true }, "Kept the scene before's background"); } return; }
    if (bg.same) { BG_KIND[c.id] = b.dataset.k; KEEP_OPEN.add("cs-bg"); save({}, "Gave the scene its own background"); return; }
    BG_KIND[c.id] = b.dataset.k; KEEP_OPEN.add("cs-bg");
    if (b.dataset.k !== "video" && bg.video) { const { video, start, ...rest } = bg; save(rest, "Took the background video off"); } else render();
  });
  $$(".bg-vid", el).forEach((b) => b.onclick = () => { if (b.dataset.vid !== bg.video) save({ ...(bg.motion ? { motion: bg.motion } : {}), video: b.dataset.vid }, "Changed the background video"); });
  $(".bg-start", el)?.addEventListener("change", (e) => save({ ...bg, start: Math.max(0, Number(e.target.value) || 0) }, "Changed where the background video starts"));
  $(".bg-mo-ed", el)?.addEventListener("click", () => {   // (2026-12-02) its template pop-up, on Backgrounds → Motion on top
    STP_OPEN[c.id] = "background"; (STP_UI[c.id] ||= { slot: "background", itab: "motion", solo: false, ctab: "", ccomp: "" }).itab = "motion";
    const b = $(".sc-tpl-ed"); if (b) b.click(); else toast("Pick a template for this scene first (its Scene tab).");
  });
  $(".bg-novid", el)?.addEventListener("click", () => { BG_KIND[c.id] = "image"; const { video, start, ...rest } = bg; save(rest, "Took the background video off"); });
  // a 3D scene (2026-12-26): a picture of the library that plays; as every place it is one of the video's images, so choosing one adds its card when it has none
  const place = (images, what) => { KEEP_OPEN.add("cs-bg"); BG_KIND[c.id] = "stage"; return editStep(`${what} in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images }, { images: c.images || {} }, pagePath(), false).catch(() => {}); };
  const bare = () => { const now = JSON.parse(JSON.stringify(c.images || {})); delete now.place; for (const k of ["variants", "morphs"]) if (now[k]) { delete now[k].place; if (!Object.keys(now[k]).length) delete now[k]; } return now; };
  $(".bg-stage", el)?.addEventListener("click", async () => {
    const id = pickParts(await pickImage({ title: "Choose a 3D scene", only: (S.images || []).filter((x) => x.scene3d).map((x) => x.id), onlyEmpty: "No 3D scenes yet: make one in Workshop → 3D scenes." })).id; if (!id) return;
    let card = cardsOf(r).images.find((x) => x.library === id)?.id;
    if (!card) { const path = `reels/${r.id}/images`; let made = ""; await act(`Added “${short(imageOf(id).name)}” to “${short(r.title)}”`, async () => { made = (await call("POST", path, { from_image: id, kind: "place" })).id; }, () => call("DELETE", `${path}/${made}`)).catch(() => {}); card = made; }
    if (card) place({ ...bare(), place: card }, "Chose a 3D scene as the background");
  });
  $(".bg-stage-make", el)?.addEventListener("click", () => { const st = stageOf(r, c); if (st) addOn("3d-scenes")?.build({ image: st, voice: [r.id, c.id], tab: "voice" }); else openWorkshopTool("3d-scenes", "Scene desk"); });
  $(".bg-nostage", el)?.addEventListener("click", () => { place(bare(), "Took the 3D scene off"); BG_KIND[c.id] = "image"; });
  // its elements: a ready one added (a copy), one taken off, or back to the template's
  const els = () => JSON.parse(JSON.stringify(Array.isArray(c.elements) ? c.elements : tplOf(c.template_effective)?.elements || []));
  const saveEls = (now, what) => { KEEP_OPEN.add("cs-bg"); editStep(`${what} in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { elements: now }, { elements: Array.isArray(c.elements) ? c.elements : null }, pagePath(), false).catch(() => {}); };
  $(".bge-add", el)?.addEventListener("change", (e) => {
    const x = bgReady(r)[Number(e.target.value)];
    if (!x) return;
    const { name, group, ...copy } = x;
    saveEls([...els(), copy], `Added the element “${name}”`);
  });
  $$(".bge-del", el).forEach((b) => b.onclick = () => { const k = Number(b.closest(".bge-row").dataset.k); saveEls(els().filter((_, j) => j !== k), "Took an element off"); });
  $(".bge-reset", el)?.addEventListener("click", () => saveEls(null, "Gave the scene its template's elements again"));
}
// The motion drawn over a picture background (sceneDoc): CSS only, the same every time (a fixed seed, no randomness), so
// a scene is drawn the same way on every frame and every render. Several can be on at once (bg.motion is a list).
const BG_MOTIONS = [["particles", "Drifting light particles"], ["clouds", "Slow-moving clouds"], ["parallax", "Parallax drift"], ["snow", "Falling snow"], ["rain", "Gentle rain"],
  ["fireflies", "Fireflies"], ["bokeh", "Soft bokeh lights"], ["stars", "Twinkling stars"], ["dust", "Dust in a light beam"], ["rays", "Sun rays"], ["fog", "Drifting mist"],
  ["leaves", "Falling leaves"], ["bubbles", "Rising bubbles"], ["sparkles", "Sparkles"], ["glow", "Warm light leak"]];
const motionList = (m) => (Array.isArray(m) ? m : m ? [m] : []).filter((k) => BG_MOTIONS.some(([x]) => x === k));
function bgMotionHtml(kinds, id, D) {
  const out = { css: [], html: [] };
  motionList(kinds).forEach((kind, n) => {
    let seed = 7 + n * 101 + kind.length * 13; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    const f = (v, d = 2) => (+v).toFixed(d), sel = `#${id} .bgm-${kind}`, kf = [], els = [];
    const add = (css, html) => { out.css.push(css, ...kf); out.html.push(`<div class="bgm bgm-${kind}">${html}</div>`); };
    const loop = (name, dur, i) => `${id}-${kind}${name} ${f(dur)}s linear -${f(rnd() * dur)}s infinite`;
    if (kind === "particles") {
      for (let k = 0; k < 26; k++) {
        const x = f(rnd() * 100, 1), y = f(30 + rnd() * 70, 1), s = f(0.7 + rnd() * 1.2), dur = 6 + rnd() * 6, dx = f((rnd() - 0.5) * 10, 1), rise = f(25 + rnd() * 35, 1), a = f(0.55 + rnd() * 0.4);
        kf.push(`@keyframes ${id}-${kind}${k}{0%{transform:translate(0,0);opacity:0}15%{opacity:${a}}80%{opacity:${a}}100%{transform:translate(${dx}cqw,-${rise}cqh);opacity:0}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;background:radial-gradient(circle,rgba(255,252,235,1) 0,rgba(255,244,210,.85) 30%,rgba(255,240,200,0) 70%);box-shadow:0 0 1.2cqh .2cqh rgba(255,236,190,.35)}`, els.join(""));
    }
    if (kind === "clouds") {
      [[14, 80, 0.42, 40], [4, 60, 0.3, 52], [28, 95, 0.26, 46], [40, 70, 0.2, 58]].forEach(([top, w, a, dur]) =>
        els.push(`<i style="top:${top}%;width:${w}cqw;height:${f(w * 0.45, 1)}cqw;opacity:${a};animation:${id}-${kind} ${dur}s linear -${f(rnd() * dur)}s infinite"></i>`));
      kf.push(`@keyframes ${id}-${kind}{from{transform:translateX(-80cqw)}to{transform:translateX(110cqw)}}`);
      return add(`${sel} i{position:absolute;left:0;border-radius:50%;background:radial-gradient(ellipse at center,rgba(255,255,255,.95) 0%,rgba(255,255,255,.55) 40%,rgba(255,255,255,0) 70%);filter:blur(1.2cqh)}`, els.join(""));
    }
    if (kind === "snow") {
      for (let k = 0; k < 42; k++) {
        const x = f(rnd() * 100, 1), s = f(0.4 + rnd() * 0.8), dur = 8 + rnd() * 8, sway = f((rnd() - 0.5) * 12, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-10cqh)}50%{transform:translate(${sway}cqw,50cqh)}to{transform:translate(0,110cqh)}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${s}cqh;opacity:${f(0.6 + rnd() * 0.4)};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;border-radius:50%;background:#fff;filter:blur(.05cqh)}`, els.join(""));
    }
    if (kind === "rain") {
      for (let k = 0; k < 46; k++) {
        const x = f(rnd() * 110 - 5, 1), h = f(4 + rnd() * 3), dur = 0.8 + rnd() * 0.6;
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-10cqh) rotate(12deg)}to{transform:translate(-22cqh,115cqh) rotate(12deg)}}`);
        els.push(`<i style="left:${x}%;height:${h}cqh;opacity:${f(0.22 + rnd() * 0.25)};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;width:.12cqw;background:linear-gradient(transparent,rgba(220,235,255,.95))}`, els.join(""));
    }
    if (kind === "fireflies") {
      for (let k = 0; k < 16; k++) {
        const x = f(5 + rnd() * 90, 1), y = f(30 + rnd() * 65, 1), dur = 6 + rnd() * 5, p = () => `${f((rnd() - 0.5) * 16, 1)}cqw,${f((rnd() - 0.5) * 10, 1)}cqh`;
        kf.push(`@keyframes ${id}-${kind}${k}{0%{transform:translate(0,0);opacity:.1}25%{transform:translate(${p()});opacity:1}50%{transform:translate(${p()});opacity:.25}75%{transform:translate(${p()});opacity:.9}100%{transform:translate(0,0);opacity:.1}}`);
        els.push(`<i style="left:${x}%;top:${y}%;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;width:.8cqh;height:.8cqh;border-radius:50%;background:#f5ff9a;box-shadow:0 0 1.4cqh .5cqh rgba(220,255,120,.55)}`, els.join(""));
    }
    if (kind === "bokeh") {
      const cols = ["255,214,150", "255,170,190", "170,210,255", "255,240,200"];
      for (let k = 0; k < 11; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 100, 1), s = f(6 + rnd() * 9, 1), dur = 14 + rnd() * 10, dy = f(4 + rnd() * 8, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{0%,100%{transform:translate(0,0) scale(1)}50%{transform:translate(${f((rnd() - 0.5) * 6, 1)}cqw,-${dy}cqh) scale(1.15)}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;background:radial-gradient(circle,rgba(${cols[k % cols.length]},.55),rgba(${cols[k % cols.length]},.12) 60%,transparent 72%);opacity:${f(0.5 + rnd() * 0.4)};animation:${id}-${kind}${k} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;filter:blur(.4cqh);mix-blend-mode:screen;margin:-4cqh 0 0 -4cqh}`, els.join(""));
    }
    if (kind === "stars") {
      for (let k = 0; k < 55; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 60, 1), s = f(0.2 + rnd() * 0.45), dur = 1.8 + rnd() * 3;
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite alternate"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.15}to{opacity:1}}`);
      return add(`${sel} i{position:absolute;border-radius:50%;background:#fff;box-shadow:0 0 .6cqh .1cqh rgba(255,255,255,.6)}`, els.join(""));
    }
    if (kind === "dust") {
      els.push(`<b class="beam"></b>`);
      for (let k = 0; k < 34; k++) {
        const x = f(10 + rnd() * 60, 1), y = f(rnd() * 80, 1), s = f(0.2 + rnd() * 0.35), dur = 10 + rnd() * 10, p = () => `${f((rnd() - 0.5) * 8, 1)}cqw,${f((rnd() - 0.3) * 8, 1)}cqh`;
        kf.push(`@keyframes ${id}-${kind}${k}{0%,100%{transform:translate(0,0)}33%{transform:translate(${p()})}66%{transform:translate(${p()})}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;opacity:${f(0.35 + rnd() * 0.5)};animation:${id}-${kind}${k} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;background:#fff6dc}
${sel} .beam{position:absolute;left:-10%;top:-20%;width:70%;height:140%;transform:rotate(-24deg);background:linear-gradient(90deg,transparent,rgba(255,240,200,.16),transparent);filter:blur(1.5cqh)}`, els.join(""));
    }
    if (kind === "rays") {
      for (let k = 0; k < 4; k++) {
        const left = f(-10 + k * 18 + rnd() * 8, 1), w = f(10 + rnd() * 12, 1), dur = 10 + rnd() * 6;
        els.push(`<i style="left:${left}%;width:${w}%;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite alternate"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.25;transform:rotate(-28deg) translateX(-2cqw)}to{opacity:.7;transform:rotate(-24deg) translateX(2cqw)}}`);
      return add(`${sel} i{position:absolute;top:-30%;height:160%;transform-origin:top center;background:linear-gradient(180deg,rgba(255,236,190,.5),rgba(255,236,190,0) 80%);filter:blur(1.2cqh);mix-blend-mode:screen}`, els.join(""));
    }
    if (kind === "fog") {
      [[62, 0.32, 38], [74, 0.4, 50], [84, 0.3, 44]].forEach(([top, a, dur], k) =>
        els.push(`<i style="top:${top}%;opacity:${a};animation:${id}-${kind}${k % 2} ${dur}s linear -${f(rnd() * dur)}s infinite"></i>`));
      kf.push(`@keyframes ${id}-${kind}0{from{transform:translateX(-50%)}to{transform:translateX(0)}}`, `@keyframes ${id}-${kind}1{from{transform:translateX(0)}to{transform:translateX(-50%)}}`);
      return add(`${sel} i{position:absolute;left:0;width:200%;height:22%;background:radial-gradient(ellipse 25% 60% at 25% 50%,rgba(235,240,245,.9),transparent 70%),radial-gradient(ellipse 25% 60% at 75% 50%,rgba(235,240,245,.9),transparent 70%);filter:blur(2cqh)}`, els.join(""));
    }
    if (kind === "leaves") {
      const cols = ["#d9822b", "#b5541f", "#e0a43a", "#8a9a3a", "#c0392b"];
      for (let k = 0; k < 13; k++) {
        const x = f(rnd() * 100, 1), s = f(1.2 + rnd() * 1.4, 2), dur = 9 + rnd() * 7, sway = f((rnd() - 0.5) * 20, 1), turn = Math.round(360 + rnd() * 540);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-8cqh) rotate(0)}50%{transform:translate(${sway}cqw,50cqh) rotate(${turn / 2}deg)}to{transform:translate(0,112cqh) rotate(${turn}deg)}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${f(s * 0.6)}cqh;background:${cols[k % cols.length]};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;border-radius:0 80% 0 80%;opacity:.9;box-shadow:inset -.1cqh -.1cqh 0 rgba(0,0,0,.2)}`, els.join(""));
    }
    if (kind === "bubbles") {
      for (let k = 0; k < 18; k++) {
        const x = f(rnd() * 100, 1), s = f(0.8 + rnd() * 2, 2), dur = 7 + rnd() * 6, wob = f((rnd() - 0.5) * 6, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,10cqh);opacity:0}10%{opacity:.8}50%{transform:translate(${wob}cqw,-50cqh)}90%{opacity:.7}to{transform:translate(0,-110cqh);opacity:0}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${s}cqh;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;bottom:0;border-radius:50%;border:.15cqh solid rgba(255,255,255,.7);background:radial-gradient(circle at 30% 30%,rgba(255,255,255,.45),transparent 45%)}`, els.join(""));
    }
    if (kind === "sparkles") {
      for (let k = 0; k < 20; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 90, 1), s = f(0.8 + rnd() * 1.4, 2), dur = 2 + rnd() * 2.5;
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{0%,100%{transform:scale(0) rotate(0);opacity:0}50%{transform:scale(1) rotate(45deg);opacity:1}}`);
      return add(`${sel} i{position:absolute;background:#fffbe8;clip-path:polygon(50% 0,61% 39%,100% 50%,61% 61%,50% 100%,39% 61%,0 50%,39% 39%);filter:drop-shadow(0 0 .5cqh rgba(255,240,180,.9))}`, els.join(""));
    }
    if (kind === "glow") {
      els.push(`<i class="g1"></i><i class="g2"></i>`);
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.25;transform:translate(0,0) scale(1)}to{opacity:.6;transform:translate(6cqw,4cqh) scale(1.15)}}`);
      return add(`${sel} i{position:absolute;width:90cqw;height:90cqw;border-radius:50%;mix-blend-mode:screen;filter:blur(4cqh);animation:${id}-${kind} 9s ease-in-out infinite alternate}
${sel} .g1{left:-35cqw;top:-25cqw;background:radial-gradient(circle,rgba(255,150,70,.7),transparent 65%)}
${sel} .g2{right:-40cqw;bottom:-20cqw;background:radial-gradient(circle,rgba(255,90,140,.5),transparent 65%);animation-delay:-4.5s}`, els.join(""));
    }
  });
  return { css: out.css.join("\n"), html: out.html.join("") };
}
