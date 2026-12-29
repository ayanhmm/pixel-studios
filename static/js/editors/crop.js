// One crop: the main one (v = null; its shape is the project's) or an extra version v = {id, name, shape, lock}.
function cropEditor(c = {}, srcFmt = "vertical", projectId = "", v = null) {
  const shape = v ? v.shape : srcFmt, pick = v ? sizeIdOf(v) : "";
  const ratio = v ? sizeInfo(pick).ratio : SHAPES[srcFmt][1];
  const has = projectId && reelsOf(projectId).some((r) => r.clips.some((x) => x.status === "ready"));
  return `<div class="crop-ed" data-project="${esc(projectId)}" data-shape="${esc(shape)}" data-src="${esc(srcFmt)}" data-ratio="${ratio}" ${v ? `data-vid="${esc(v.id || "")}"` : "data-main"}>
    <div class="crop-head">
      ${v ? `<input class="crop-name" maxlength="40" value="${esc(v.name || "")}" placeholder="Name, e.g. Square for the feed" aria-label="Version name">
        ${sizePicker(pick)}`
        : `<b>Main</b><span class="muted crop-main-shape" style="font-size:var(--size-small)">${esc(mainShapeNote(shape))}</span>`}
      <label class="check crop-lock-label" data-tip="Keep the box in this shape, so exactly what you frame is kept (nothing more is cut when it's fitted)"><input type="checkbox" role="switch" class="crop-lock" ${(v ? v.lock : c.lock) ? "checked" : ""}> Lock shape</label>
      ${v ? `<button type="button" class="mini-btn crop-del" data-tip="Remove this version" aria-label="Remove this version">${ICON.cross}</button>` : ""}
    </div>
    <div class="crop-row">
      <div class="crop-stage" style="${stageSize(srcFmt)}">
        <div class="crop-under"><span>Your video</span></div>
        <div class="crop-keep" data-tip="Drag the edges or corners; drag the middle to move the box">
          ${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((h) => `<i class="h h-${h}" data-h="${h}"></i>`).join("")}</div>
        <div class="wm-layer">${wmAreas(projectOf(projectId)?.site, srcFmt)}</div>
      </div>
      <div class="crop-side">
        <div class="crop-grid">${EDGES.map((k) => `<div><span class="muted" style="font-size:var(--size-tiny)">${k} %</span><input type="number" aria-label="Crop ${k}, percent" min="0" max="90" step="0.5" data-edge="${k}" value="${edgeNum(c[k])}"></div>`).join("")}</div>
        <div class="row" style="margin-top:8px;gap:6px">
          ${projectOf(projectId) || !projectId ? `<button type="button" class="ghost small crop-site" data-tip="Set the box so it cuts away the site's watermark areas (Connections → the site → Watermark areas)">⌖ Site's marks</button>` : ""}
          <button type="button" class="ghost small icon-only crop-reset" data-tip="Reset: cut nothing off (or, locked, the biggest box in this shape)" aria-label="Reset">↺</button>
          <button type="button" class="ghost small crop-corner" data-tip="A typical corner watermark: 8% off the bottom">Bottom 8%</button>
          ${has ? `<button type="button" class="ghost small crop-show" data-tip="Load one of this project's downloaded clips behind the box, to see where its watermark is">▶ Show a clip behind</button>` : ""}
        </div>
      </div>
    </div></div>`;
}

// The whole crop area: the main crop, the extra versions, and "+ Add another version".
function cropVersions(crop = {}, crops = [], srcFmt = "vertical", projectId = "") {
  return `<div class="crop-versions" data-project="${esc(projectId)}" data-src="${esc(srcFmt)}">
    <div class="row" style="gap:6px"><span class="muted" style="font-size:var(--size-small)">The box is what's kept</span>${help("Drag the box so the watermark falls in the red part; everything in red is cut off. Turn on Lock shape to frame exactly what you'll post. Add a version for each other shape you plan to post (for example square for the feed, 16:9 for YouTube): every clip and the finished video are also made in it.")}</div>
    <div class="crop-list">${cropEditor(crop, srcFmt, projectId)}${crops.map((v) => cropEditor(v, srcFmt, projectId, v)).join("")}</div>
    <button type="button" class="ghost small crop-add" ${crops.length >= MAX_VERSIONS ? "hidden" : ""}>+ Add another version</button>
  </div>`;
}

// What the crop area holds now: {crop, crops} for POST /api/projects.
function collectCrops(box) {
  const edges = (ed) => Object.fromEntries(EDGES.map((k) => [k, edgeNum($(`[data-edge=${k}]`, ed).value)]));
  const main = $(".crop-ed[data-main]", box);
  return {
    crop: { ...edges(main), lock: $(".crop-lock", main).checked },
    crops: $$(".crop-ed[data-vid]", box).map((ed) => {
      const x = sizeInfo($(".size-pick", ed).dataset.value);
      return { id: ed.dataset.vid || undefined, name: $(".crop-name", ed).value.trim(), preset: x.id, shape: x.shape,
        ...(x.shape === "custom" ? { width: x.width, height: x.height } : {}), lock: $(".crop-lock", ed).checked, ...edges(ed) };
    }),
  };
}

function wireCropVersions(box, onChange = () => {}) {
  if (!box) return;
  const changed = () => onChange(collectCrops(box));
  $$(".crop-ed", box).forEach((ed) => wireCrop(ed, changed));
  const add = $(".crop-add", box);
  add.onclick = () => {
    const used = $$(".crop-ed", box).map((ed) => ed.dataset.shape);
    const preset = ["yt-video", "ig-post-portrait", "ig-post-square", "pinterest-pin"].find((k) => !used.includes(PRESETS[k].shape)) || "ig-post-square";
    const { name, shape } = PRESETS[preset];
    $(".crop-list", box).insertAdjacentHTML("beforeend", cropEditor({}, box.dataset.src, box.dataset.project, { id: "", name, shape, preset, lock: true }));
    const ed = $(".crop-list", box).lastElementChild;
    wireCrop(ed, changed);
    ed.fit("");   // locked: start from the biggest box in its shape
    add.hidden = $$(".crop-ed[data-vid]", box).length >= MAX_VERSIONS;
    changed();
  };
  box.addEventListener("click", (e) => {
    const del = e.target.closest(".crop-del");
    if (!del) return;
    del.closest(".crop-ed").remove();
    add.hidden = false;
    changed();
  });
  // the source shape changed (the project's shape in the New/Edit box): show the frame in it, keep locked boxes in shape
  box.setSource = (fmt) => {
    box.dataset.src = fmt;
    $$(".crop-ed", box).forEach((ed) => {
      ed.dataset.src = fmt;
      if (ed.hasAttribute("data-main")) { ed.dataset.shape = fmt; ed.dataset.ratio = SHAPES[fmt][1]; $(".crop-main-shape", ed).textContent = mainShapeNote(fmt); }
      const st = $(".crop-stage", ed);
      if (!$("video", st)) st.style.cssText = stageSize(fmt);
      ed.refit();
    });
    changed();
  };
}

function wireCrop(ed, onChange = () => {}) {
  const Q = (sel) => $(sel, ed) || (ed.ctl ? $(sel, ed.ctl) : null);   // ed.ctl: its controls when they sit apart from the picture (a video's Branding tab)
  const stage = $(".crop-stage", ed), keep = $(".crop-keep", ed), inp = (k) => Q(`[data-edge=${k}]`);
  const locked = () => Q(".crop-lock").checked;
  const round = (x) => Math.round(Math.max(0, Math.min(90, Number(x) || 0)) * 10) / 10;
  const get = () => Object.fromEntries(EDGES.map((k) => [k, round(inp(k).value)]));
  const draw = () => { const c = get(); EDGES.forEach((k) => keep.style[k] = c[k] + "%"); };
  const set = (c) => { EDGES.forEach((k) => inp(k).value = round(c[k])); draw(); onChange(); };
  // Keep the box in the version's shape. h = the handle being dragged: its edges move, the opposite ones stay put;
  // "" = shrink to the biggest box of that shape inside the current one, centred.
  const fit = (c, h = "") => {
    const r = stage.getBoundingClientRect(), W = r.width, H = r.height, R = Number(ed.dataset.ratio) || 1;
    if (!W || !H) return c;
    let kw = (100 - c.left - c.right) / 100 * W, kh = (100 - c.top - c.bottom) / 100 * H;
    if (!h) { if (kw / kh > R) kw = kh * R; else kh = kw / R; }
    else if (/[ew]/.test(h)) kh = kw / R; else kw = kh * R;
    if (kw > W) { kw = W; kh = kw / R; }
    if (kh > H) { kh = H; kw = kh * R; }
    const L = c.left / 100 * W, Rr = W - c.right / 100 * W, T = c.top / 100 * H, B = H - c.bottom / 100 * H;
    let x = h.includes("w") ? Rr - kw : h.includes("e") ? L : (L + Rr - kw) / 2;
    let y = h.includes("n") ? B - kh : h.includes("s") ? T : (T + B - kh) / 2;
    x = Math.max(0, Math.min(W - kw, x)); y = Math.max(0, Math.min(H - kh, y));
    return { left: x / W * 100, right: (W - x - kw) / W * 100, top: y / H * 100, bottom: (H - y - kh) / H * 100 };
  };
  ed.fit = (h) => set(fit(get(), h));
  ed.refit = () => { draw(); if (locked()) ed.fit(""); };
  EDGES.forEach((k) => inp(k).addEventListener("change", () => {
    if (locked()) ed.fit({ top: "n", bottom: "s", left: "w", right: "e" }[k]); else { draw(); onChange(); }
  }));
  EDGES.forEach((k) => inp(k).addEventListener("input", () => { if (!locked()) { draw(); onChange(); } }));
  Q(".crop-lock").addEventListener("change", () => { if (locked()) ed.fit(""); else onChange(); });
  const picker = Q(".size-pick");
  if (picker) {
    const menu = $(".size-menu", picker), btn = $(".size-btn", picker);
    const open = (yes) => { menu.hidden = !yes; btn.setAttribute("aria-expanded", String(yes)); if (yes) menu.innerHTML = sizeMenu(picker.dataset.value); };
    btn.onclick = () => open(menu.hidden);
    const outside = (e) => { if (!picker.isConnected) { document.removeEventListener("click", outside); return; } if (!menu.hidden && !picker.contains(e.target)) open(false); };   // (code review 2026-12-08 #46) gone with its picker
    document.addEventListener("click", outside);
    const choose = (id) => {
      const was = sizeInfo(picker.dataset.value), x = sizeInfo(id), name = $(".crop-name", ed);
      if (!name.value.trim() || name.value.trim() === was.name) name.value = x.name;   // a name you typed stays
      picker.dataset.value = id;
      $(".size-cur", picker).textContent = x.name;
      $(".size-tag", picker).textContent = x.tag;
      ed.dataset.shape = x.shape;
      ed.dataset.ratio = x.ratio;
      open(false);
      if (locked()) { set({ top: 0, bottom: 0, left: 0, right: 0 }); ed.fit(""); } else onChange();   // a new shape: its biggest box
    };
    menu.addEventListener("click", async (e) => {
      const pickB = e.target.closest("[data-pick]"), un = e.target.closest("[data-unsize]");
      if (pickB) return choose(pickB.dataset.pick);
      if (un) {
        const gone = customSizes().find((c) => c.id === un.dataset.unsize);
        await act(`Removed the custom size “${gone?.name}”`, () => saveSizes(customSizes().filter((c) => c.id !== un.dataset.unsize)), () => saveSizes(customSizes().concat(gone || [])), "");
        return menu.innerHTML = sizeMenu(picker.dataset.value);
      }
      if (e.target.closest("[data-size-new]")) { $(".size-form", menu).hidden = false; $("[data-sn=name]", menu).focus(); return; }
      if (e.target.closest("[data-size-save]")) {
        const v = (k) => $(`[data-sn=${k}]`, menu).value.trim(), w = Number(v("width")), h = Number(v("height"));
        if (!v("name") || !w || !h) return toast("Give the size a name, a width and a height.");
        const before = customSizes();
        const cfg = await act(`Added the custom size “${v("name")}” (${w}×${h})`, () => saveSizes([...before, { name: v("name"), width: w, height: h }]), () => saveSizes(before), "").catch(() => null);
        const added = cfg?.custom_sizes?.at(-1);
        if (added) choose("c-" + added.id);
      }
    });
  }
  Q(".crop-name")?.addEventListener("input", () => onChange());
  keep.addEventListener("pointerdown", (e) => {
    if (e.button !== 0) return;
    e.preventDefault();
    hideTip();
    const h = e.target.dataset.h || "move", r = stage.getBoundingClientRect(), s = get(), x0 = e.clientX, y0 = e.clientY;
    const max = locked() ? 90 : 40, minKeep = 10;   // unlocked boxes cut at most 40% per edge, as before
    const lim = (x, room) => Math.max(0, Math.min(max, room, x));
    keep.classList.add("dragging");
    pointerDrag(keep, e, (ev) => {
      const dx = (ev.clientX - x0) / r.width * 100, dy = (ev.clientY - y0) / r.height * 100;
      let c = { ...s };
      if (h === "move") {   // slide the box: what one edge gains the other gives back
        const mx = Math.max(-s.left, Math.min(s.right, dx)), my = Math.max(-s.top, Math.min(s.bottom, dy));
        c = { left: s.left + mx, right: s.right - mx, top: s.top + my, bottom: s.bottom - my };
      } else {
        if (h.includes("n")) c.top = lim(s.top + dy, 100 - s.bottom - minKeep);
        if (h.includes("s")) c.bottom = lim(s.bottom - dy, 100 - s.top - minKeep);
        if (h.includes("w")) c.left = lim(s.left + dx, 100 - s.right - minKeep);
        if (h.includes("e")) c.right = lim(s.right - dx, 100 - s.left - minKeep);
        if (locked()) c = fit(c, h);
      }
      set(c);
    }, () => keep.classList.remove("dragging"));
  });
  Q(".crop-site")?.addEventListener("click", () => {
    const pr = projectOf(ed.dataset.project), sid = pr?.site || $("#ep-site")?.value;
    const c = siteAreasCrop(siteOf(sid), ed.dataset.src || "vertical");
    if (!EDGES.some((k) => c[k])) return toast(`${siteOf(sid)?.name || "This site"} has no watermark areas in Connections yet.`);
    set(c);
  });
  Q(".crop-reset").onclick = () => { set({ top: 0, bottom: 0, left: 0, right: 0 }); if (locked()) ed.fit(""); };
  Q(".crop-corner").onclick = () => { set({ ...get(), bottom: 8 }); if (locked()) ed.fit("s"); };
  const show = Q(".crop-show");
  if (show) show.onclick = async () => {   // only now is a video loaded
    show.disabled = true; show.textContent = "Loading…";
    for (const lr of reelsOf(ed.dataset.project)) {
      if (!lr.clips.some((x) => x.status === "ready")) continue;
      const full = await fetch(`/api/reels/${encodeURIComponent(lr.id)}`).then((x) => x.ok ? x.json() : null).catch(() => null);
      const c = full?.clips.find((x) => x.original);
      if (!c) continue;
      const vid = document.createElement("video");
      Object.assign(vid, { muted: true, playsInline: true, preload: "auto", src: `/${c.original}#t=1` });
      vid.onloadedmetadata = () => {
        if (!vid.videoWidth) return;
        stage.style.aspectRatio = `${vid.videoWidth}/${vid.videoHeight}`;
        stage.style.width = vid.videoWidth > vid.videoHeight ? "300px" : vid.videoWidth === vid.videoHeight ? "220px" : "170px";
        requestAnimationFrame(() => ed.refit());
      };
      $(".crop-under", ed).replaceChildren(vid);
      show.textContent = "Clip loaded";
      return;
    }
    show.textContent = "No downloaded clip yet";
  };
  draw();
}

let PJ_TAB = "about";   // the project page's tab: about (Description, with its videos), defaults, crop, images, instructions
