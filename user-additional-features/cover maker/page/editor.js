// ---- The editor: the preview with its parts to drag, and the settings on the left. Used by the video's pop-up and by the
// Thumbnails tab (a template).
const field = (label, html) => `<label class="cvm-f"><span>${label}</span>${html}</label>`;
// each template drawn small with the sample pictures (kept while the page is open: drawing five covers full size again at each press would lag)
const TPL_PICS = new Map(), tplKey = (t) => t.id + JSON.stringify([t.layout, t.size]);
const tplCards = () => CVM.tpls.map((t) => `<button type="button" class="cvm-tpl ${t.id === CVM.sel ? "on" : ""}" aria-pressed="${t.id === CVM.sel}" data-cm="${esc(t.id)}" data-tip="${esc(t.description || "")}"><span class="cvm-tpv">${TPL_PICS.has(tplKey(t)) ? `<img src="${TPL_PICS.get(tplKey(t))}" alt="">` : ""}</span><b>${esc(t.name)}</b><span class="muted">${t.builtin ? "built in" : "yours"} · ${sizeOf(t).w}×${sizeOf(t).h}</span></button>`).join("");
async function showTpls(root) {
  const box = $(".cvm-tpls", root); if (!box) return;
  box.innerHTML = tplCards();
  for (const t of CVM.tpls) {
    if (TPL_PICS.has(tplKey(t))) continue;
    const big = document.createElement("canvas"), small = document.createElement("canvas"); await drawSample(big, t);
    small.width = 260; small.height = Math.round(260 * big.height / big.width); small.getContext("2d").drawImage(big, 0, 0, small.width, small.height);
    const url = small.toDataURL("image/jpeg", .85), at = $(`[data-cm="${CSS.escape(t.id)}"] .cvm-tpv`, root); TPL_PICS.set(tplKey(t), url); if (at) at.innerHTML = `<img src="${url}" alt="">`;
  }
}
// the style fields in two parts (2026-12-09: the pop-ups show them on different tabs): the background's and the title's
const styleBg = (l) => `<div class="cvm-style cvm-style-bg">
    ${field("Background", `<select class="cvm-bg"><option value="frame" ${l.bg === "frame" ? "selected" : ""}>A frame of the video</option><option value="place" ${l.bg === "place" ? "selected" : ""}>A scene's place</option></select>`)}
    ${field("Darker", rangeBox("cvm-dim", 0, 80, l.dim || 0))}
</div>`;
const styleTitle = (l) => `<div class="cvm-style cvm-style-title">
    ${field("Title size", rangeBox("cvm-size", 3, 30, l.title.size))}
    ${field("Title colour", `<input type="color" class="cvm-color col-dot" value="${l.title.color}">`)}
    ${field("Outline", `<span class="row" style="gap:8px"><input type="checkbox" role="switch" class="cvm-out-on" ${l.title.outline ? "checked" : ""}><input type="color" class="cvm-out col-dot" value="${l.title.outline || "#000000"}"></span>`)}
    ${field("Band behind", `<span class="row" style="gap:8px"><input type="checkbox" role="switch" class="cvm-band-on" ${l.title.band ? "checked" : ""}><input type="color" class="cvm-band col-dot" value="${l.title.band || "#111111"}"></span>`)}
    ${field("Capitals", `<input type="checkbox" role="switch" class="cvm-caps" ${l.title.caps ? "checked" : ""}>`)}
    ${field("Align", `<select class="cvm-align">${optionList([["left", "Left"], ["center", "Centre"], ["right", "Right"]], l.title.align || "center")}</select>`)}</div>`;
const restyle = (root, l) => { const bg = $(".cvm-style-bg", root), tt = $(".cvm-style-title", root); if (bg) bg.outerHTML = styleBg(l); if (tt) tt.outerHTML = styleTitle(l); };
const SEGS = [["tpl", sideTab("templates", "Template")], ["chars", sideTab("person", "Characters")], ["pic", sideTab("photo", "Picture")], ["title", sideTab("letter", "Title")], ["bg", sideTab("palette", "Background")]];
// (2026-12-24, owner) how a cover is made, along the top; each way has its own side tabs (WAY_SEGS)
const CVM_WAYS = [["layout", "templates", "A cover layout"], ["scene", "videos", "From a scene template"], ["image", "photo", "Your image"], ["upload", "upload", "Upload a picture"]];
const WAY_SEGS = { layout: ["tpl", "chars", "title", "bg"], scene: ["title", "bg"], image: ["pic", "title", "bg"], upload: ["pic", "title", "bg"] };   // the pop-ups' tabs
const segBar = (items, on) => tabBar(items, on, { attr: "cvmseg", cls: "cvm-tabs mk-side", label: "Cover settings" });
const cmReadStyle = (root, l) => {
  const v = (c) => root.querySelector(c);
  l.bg = v(".cvm-bg").value; l.dim = Number(v(".cvm-dim").value) || 0;
  l.title = { ...l.title, size: Number(v(".cvm-size").value), color: v(".cvm-color").value, outline: v(".cvm-out-on").checked ? v(".cvm-out").value : "", band: v(".cvm-band-on").checked ? v(".cvm-band").value : "", caps: v(".cvm-caps").checked, align: v(".cvm-align").value };
  return l;
};
async function loadTemplates() {
  // (read without the studio's call(): that redraws the page after it, and the Thumbnails page reads them as it's drawn)
  const d = await fetch("/api/cover-maker/templates").then((x) => x.ok ? x.json() : null).catch(() => null);
  CVM.tpls = d?.templates || [];
  if (!CVM.tpls.some((t) => t.id === CVM.sel)) CVM.sel = CVM.tpls[0]?.id || "";
  const t = CVM.tpls.find((x) => x.id === CVM.sel);
  CVM.layout = clone(t?.layout || null); CVM.size = sizeOf(t);
}
const posesFor = (type) => (S.poses || []).filter((q) => !type || moveType(q) === type);
const poseOptions = (type, sel) => {
  const opt = (q) => `<option value="${esc(q.id)}" ${q.id === sel ? "selected" : ""}>${esc(q.name)}</option>`;
  if (type) return posesFor(type).map(opt).join("");
  return [["rigged-2d", "Drawn pictures (2D)"], ["3d", "3D characters"]].map(([k, n]) => { const xs = posesFor(k); return xs.length ? `<optgroup label="${n}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("");
};
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const r1 = (v) => Math.round(v * 10) / 10;

/** The preview's parts to drag, over the canvas: [data-el] boxes (bg, c0…, title) with a corner handle each; arrows nudge
 *  (Shift: more), + and − resize, ⌘Z / Ctrl+Z undoes. ed: {cv, ov, layout(), boxes, changed(), undoPush()}. */
function wireDrag(ed) {
  const { cv, ov } = ed;
  let drag = null, sel = "";
  const pc = (b) => ({ left: b.x / cv.width * 100, top: b.y / cv.height * 100, width: b.w / cv.width * 100, height: b.h / cv.height * 100 });
  const label = { bg: "The background", title: "The title" };
  ed.overlay = () => {
    const b = ed.boxes || {}, items = [];
    if (b.bg && ed.hasBg?.()) items.push(["bg", b.bg]);
    (b.chars || []).forEach((x, i) => { if (x) items.push(["c" + i, x]); });
    if (b.title) items.push(["title", b.title]);
    const at = items.findIndex(([k]) => k === "title"), parts = items.map(([k, x]) => { const p = pc(x); const nm = label[k] || `Character ${Number(k.slice(1)) + 1}`;
      return `<div class="cvm-box ${k === sel ? "on" : ""}" data-el="${k}" tabindex="0" role="button" aria-label="${nm}: drag to move it, the corner to resize it; arrows move it (Shift: more), + and − resize it" style="left:${p.left}%;top:${p.top}%;width:${p.width}%;height:${p.height}%"><span class="cvm-h ${k.startsWith("c") ? "top" : ""}" aria-hidden="true"></span></div>`; });
    parts.splice(at < 0 ? parts.length : at, 0, ed.empties?.() || "");   // what is still to choose, under the title's box
    ov.innerHTML = parts.join("");
  };
  const move = (k, dx, dy, resize, base) => {   // dx, dy in % of the cover; base: the layout when it started
    const l = ed.layout(), b0 = base || l;
    if (k === "title") {
      const t = l.title, t0 = b0.title;
      if (!resize) { t.x = r1(clamp(t0.x + dx, 0, 100)); t.y = r1(clamp(t0.y + dy, 0, 100)); return; }
      const bh = (ed.boxes?.title?.h || 1) / cv.height * 100 || 1;
      t.w = r1(clamp(t0.w + dx * 2, 10, 100)); t.size = r1(clamp(t0.size * (1 + dy / Math.max(2, base ? ed.drag0h : bh)), 3, 30));
    } else if (k === "bg") {
      const g0 = b0.bgbox || { x: 0, y: 0, w: 100, h: 100 }, g = l.bgbox = { ...(l.bgbox || g0) };
      if (!resize) { g.x = r1(clamp(g0.x + dx, -100, 100)); g.y = r1(clamp(g0.y + dy, -100, 100)); } else { g.w = r1(clamp(g0.w + dx, 10, 300)); g.h = r1(clamp(g0.h + dy, 10, 300)); }
      if (g.x === 0 && g.y === 0 && g.w === 100 && g.h === 100) delete l.bgbox;
    } else {
      const i = Number(k.slice(1)), c = l.chars[i], c0 = b0.chars[i];
      if (!c) return;
      if (!resize) { c.x = r1(clamp(c0.x + dx, 0, 100)); c.y = r1(clamp(c0.y + dy, 0, 100)); } else c.h = r1(clamp(c0.h - dy * cv.height / Math.min(cv.width, cv.height), 10, 150));   // (its handle is at the top: its feet stay)
    }
  };
  ov.addEventListener("pointerdown", (e) => {
    const box = e.target.closest("[data-el]");
    if (!box) return;
    e.preventDefault();
    sel = box.dataset.el; ed.overlay(); ov.querySelector(`[data-el="${sel}"]`)?.focus({ preventScroll: true });
    ed.onPick?.(sel);
    const r = cv.getBoundingClientRect();
    drag = { k: sel, x: e.clientX, y: e.clientY, w: r.width, h: r.height, resize: !!e.target.closest(".cvm-h"), base: clone(ed.layout()), moved: false };
    ed.drag0h = (ed.boxes?.title?.h || 1) / cv.height * 100;
    ov.setPointerCapture?.(e.pointerId);
  });
  ov.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const dx = (e.clientX - drag.x) / drag.w * 100, dy = (e.clientY - drag.y) / drag.h * 100;
    if (!drag.moved && Math.abs(dx) + Math.abs(dy) < 0.3) return;
    if (!drag.moved) { drag.moved = true; ed.undoPush(drag.base); }
    move(drag.k, dx, dy, drag.resize, drag.base);
    ed.changed(true);
  });
  const end = () => { if (drag?.moved) ed.changed(); drag = null; };
  ov.addEventListener("pointerup", end); ov.addEventListener("pointercancel", end);
  ov.addEventListener("keydown", (e) => {
    const box = e.target.closest("[data-el]");
    if (!box) return;
    const step = e.shiftKey ? 5 : 1, k = box.dataset.el;
    const d = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[e.key];
    const grow = e.key === "+" || e.key === "=" ? 1 : e.key === "-" || e.key === "_" ? -1 : 0;
    if (!d && !grow) return;
    e.preventDefault();
    sel = k; ed.undoPush(clone(ed.layout()));
    if (d) move(k, d[0], d[1], false);
    else move(k, grow * step * 2, k.startsWith("c") ? -grow * step * 2 : grow * step, true);
    ed.changed().then?.(() => ov.querySelector(`[data-el="${k}"]`)?.focus({ preventScroll: true }));
  });
}

/** One cover editor in root: opts {layout, size, title, way?, chars: async (i) → {img}, bg: async () → img, video?}.
 *  Answers {redraw, layout(), size(), setSize(z), undo(), cv}. */
function editor(root, opts) {
  const cv = $(".cvm-canvas", root), ov = $(".cvm-ov", root), undoBtn = $(".cvm-undo", root);
  const hist = [];
  const ed = { cv, ov, empties: opts.empties, boxes: null, hasBg: opts.hasBg || (() => true) };
  ed.layout = () => opts.state.layout;
  ed.undoPush = (snap) => { hist.push({ layout: snap, size: { ...opts.state.size } }); if (hist.length > 50) hist.shift(); undoBtn.disabled = false; };
  let n = 0;
  ed.redraw = async (quick) => {
    const k = ++n, st = opts.state;
    if (cv.width !== st.size.w || cv.height !== st.size.h) { cv.width = st.size.w; cv.height = st.size.h; }
    const box = cv.parentElement; box.style.aspectRatio = `${st.size.w} / ${st.size.h}`; box.style.width = `min(100%, calc(64vh * ${(st.size.w / st.size.h).toFixed(4)}))`;   // a tall cover fits the window
    const [bg, chars] = await Promise.all([opts.bg(), Promise.all((st.layout.chars || []).map((_, i) => opts.char(i)))]);
    if (k !== n) return;   // a newer drawing was asked for meanwhile
    ed.boxes = draw(cv, st.layout, bg, chars, opts.title());
    ed.overlay();
    if (!quick) opts.onChange?.();
  };
  ed.changed = (quick) => ed.redraw(quick);
  ed.undo = () => { const h = hist.pop(); if (!h) return; opts.state.layout = h.layout; opts.state.size = h.size; undoBtn.disabled = !hist.length; if ($(".cvm-sizepick", root)) { $(".cvm-sizepick", root).outerHTML = sizePick(h.size); wireSize(); } opts.onUndo?.(); ed.redraw(); };
  wireDrag(ed);
  undoBtn.onclick = ed.undo;
  root.addEventListener("keydown", (e) => { if ((e.metaKey || e.ctrlKey) && !e.shiftKey && e.key.toLowerCase() === "z" && !e.target.matches("input[type=text], input:not([type]), textarea")) { e.preventDefault(); ed.undo(); } });
  // the size list
  const menu = $(".cvm-size-menu", root), btn = $(".cvm-size-btn", root);
  const setSize = (z, quiet) => { if (!quiet) ed.undoPush(clone(opts.state.layout)); opts.state.size = okSize(z); $(".cvm-sizepick", root).outerHTML = sizePick(opts.state.size); wireSize(); ed.redraw(); };
  const wireSize = () => {
    const m = $(".cvm-size-menu", root), b = $(".cvm-size-btn", root);
    b.onclick = (e) => { e.stopPropagation(); m.hidden = !m.hidden; b.setAttribute("aria-expanded", String(!m.hidden)); };
    m.onclick = (e) => {
      e.stopPropagation();
      const p = e.target.closest("[data-cvsize]");
      if (p) { const [id, , w, h] = CM_SIZES.find(([x]) => x === p.dataset.cvsize); return setSize({ w, h, preset: id }); }
      if (e.target.closest(".cvm-szgo")) {
        const w = Number($(".cvm-szw", m).value), h = Number($(".cvm-szh", m).value);
        if (!(w >= 200 && w <= 4096 && h >= 200 && h <= 4096)) return toast("A cover is 200 to 4096 pixels wide and high.");
        setSize({ w: Math.round(w), h: Math.round(h) });
      }
    };
  };
  if (menu && btn) wireSize();
  root.addEventListener("click", (e) => { const m = $(".cvm-size-menu", root); if (m && !m.hidden && !e.target.closest(".cvm-sizepick")) { m.hidden = true; $(".cvm-size-btn", root)?.setAttribute("aria-expanded", "false"); } });
  ed.setSize = setSize;
  return ed;
}
const stageHtml = (z) => `<div class="cvm-table"><div class="cvm-stagebox"><canvas class="cvm-canvas" width="${z.w}" height="${z.h}" aria-label="The cover"></canvas><div class="cvm-ov" aria-label="The cover's parts"></div></div></div>
  <div class="row cvm-under"><button type="button" class="ghost small cvm-undo" disabled data-tip="Undo the last move, resize or size change (⌘Z)">${lineIcon("undo", 16)} Undo</button><span class="muted">Drag any part to move it, its corner to resize it.</span>${help("The background, the characters and the title can each be dragged on the cover; the corner of each resizes it. With the keyboard: Tab picks a part, the arrows move it (hold Shift for bigger steps), + and − resize it.")}</div>`;
// (2026-12-09, owner: "change them into choose dropdown then settings appear form, like templates editor > staging") one
// character's settings at a time: pick which in a menu, its form shows below.
const charRow = (i, html) => `<div class="cvm-charrow" data-i="${i}">${html}</div>`;
const whoSel = (n, sel, nameOf) => field("Character", `<select class="cvm-who" aria-label="Which character's settings">${Array.from({ length: n }, (_, k) => `<option value="${k}" ${k === sel ? "selected" : ""}>Character ${k + 1}${nameOf(k) ? ` · ${esc(short(nameOf(k), 24))}` : ""}</option>`).join("")}</select>`);
// (2026-12-27, owner: "make sure we have 3 axes") a 3D character also turns round (turn) and tips (tilt): its picture is taken again from there
const rotField = (i, c, three) => (three ? rotRow(i, "turn", "Horizontal", c.turn, 180) + rotRow(i, "tilt", "Vertical", c.tilt, 90) : "") + rotRow(i, "rot", three ? "Lean" : "Turn", c.rot, 180);
const rotRow = (i, k, label, v, most) => field(label, `<span class="row cvm-rotrow" style="gap:6px;flex:1"><input type="range" class="cvm-rot" data-i="${i}" data-k="${k}" min="${-most}" max="${most}" step="1" value="${v || 0}" aria-label="${label}: turn by an angle"><input type="number" class="cvm-rot cvm-rotn" data-i="${i}" data-k="${k}" min="${-most}" max="${most}" step="1" value="${v || 0}" style="width:64px" aria-label="${label}: angle in degrees">°<button type="button" class="ghost small cvm-rot0" data-i="${i}" data-k="${k}" data-tip="Straight again (0°)">↺</button></span>`);
// the angle in degrees, clockwise, about the character's middle; one undo step for each go at the slider
const wireRot = (root, get, redraw, ed) => {
  let armed = true, soon = 0;
  root.addEventListener("input", (e) => {
    if (!e.target.matches(".cvm-rot")) return;
    const i = Number(e.target.dataset.i), c = get(i);
    if (!c) return;
    if (armed) { ed.undoPush(clone(ed.layout())); armed = false; }
    const k = e.target.dataset.k, most = k === "tilt" ? 90 : 180, v = Math.max(-most, Math.min(most, Math.round(Number(e.target.value)) || 0));
    e.target.closest(".cvm-rotrow").querySelectorAll(".cvm-rot").forEach((x) => { if (x !== e.target) x.value = v; });
    if (v) c[k] = v; else delete c[k];
    clearTimeout(soon); if (k === "rot") redraw(); else soon = setTimeout(redraw, 120);   // (its picture is taken again: not at every step of the slider)
  });
  root.addEventListener("change", (e) => { if (e.target.matches(".cvm-rot")) armed = true; });
  root.addEventListener("click", (e) => {
    const b = e.target.closest(".cvm-rot0");
    if (!b) return;
    const c = get(Number(b.dataset.i)), k = b.dataset.k;
    if (!c || !c[k]) return;
    ed.undoPush(clone(ed.layout())); delete c[k];
    b.closest(".cvm-rotrow").querySelectorAll(".cvm-rot").forEach((x) => { x.value = 0; });
    redraw();
  });
};
const slotPose = (i, type, sel, note = "") => field(`Pose ${fromCatalog("poses")}`, `<select class="cvm-pose" data-i="${i}" ${type === "" ? "disabled" : ""}><option value="">${type === "" ? "None (this picture has no joints)" : "None"}</option>${type === "" ? "" : poseOptions(type, sel)}</select>`) + note;

// What the video's cover maker (video-dialog.js) and the Workshop's cover maker page (covers.js) share, so the two never part ways
// (owner, 2026-12-25): the "Made from" bar, the Picture tab, what picking a way does to the page, the picture's name, and how a
// character place is named. Change any of these here, not in either page.
const WAY_TIPS = { layout: "A cover template: its places for the characters, the title and a background (a frame of the video, or a place)",
  scene: "A still of one of the video's scenes, drawn by its scene template with its characters and place, at a moment you choose; the title goes on top",
  image: "One of your images (Catalog → Images) as the cover's picture, with the title on top",
  upload: "A picture from your Mac (made on an image site, or your own) as the cover's picture, with the title on top" };
/** The "Made from" buttons for the ways given ([key, icon, label]); `off` = {way: why it can't be used} shows that way greyed. */
const waysBar = (ways, way, off = {}) => `<div class="seg cvm-ways" role="group" aria-label="How the cover is made">${ways.map(([k, ic, l]) => `<button type="button" class="seg-b cvm-way ${k === way ? "on" : ""}" data-way="${k}" aria-pressed="${k === way}" ${off[k] ? `disabled data-tip="${esc(off[k])}"` : `data-tip="${esc(WAY_TIPS[k])}"`}>${lineIcon(ic, 16)} ${l}</button>`).join("")}</div>`;
/** The Picture tab: one of your images, or a picture from this Mac, and how it fits. */
const picturePane = (hasImages) => `<div class="cvm-card cvm-pane" data-pane="pic" hidden><div class="cvm-sec"><h3>Picture</h3>
  <div class="cvm-pic cvm-pic-image" hidden><button type="button" class="small cvm-pic-pick" ${hasImages ? "" : "disabled"}>🖼 Choose from your images…</button> <span class="muted cvm-pic-name" style="font-size:var(--size-small)"></span>${hasImages ? "" : `<div class="muted" style="font-size:var(--size-small);margin-top:4px">No images in Catalog → Images yet.</div>`}</div>
  <div class="cvm-pic cvm-pic-upload" hidden><label class="add-drop" style="cursor:pointer">⬆ Choose a picture from your Mac…<input type="file" class="cvm-pic-file" accept="image/*" hidden></label>
    <div class="muted" style="font-size:var(--size-small);margin-top:6px">Make one on an image site first if you like: <a href="/images" target="_blank" rel="noopener">open the image sites ↗</a>, save the picture, then choose it here. <span class="cvm-pic-name"></span></div></div>
  ${field("Fit", `<select class="cvm-fit2"><option value="fill" selected>Fill the cover (cut to fit)</option><option value="whole">The whole picture, sides blurred</option></select>`)}
  <div class="muted" style="font-size:var(--size-small)">A picture from your Mac is used for the thumbnail you make, but its design isn't kept with a video (your images are).</div></div></div>`;
/** Picking a way: its button, its side tabs, its Picture block, and the tab to show (a picture way opens on its Picture tab). */
function applyWay(root, w, curSeg, segPick) {
  root.querySelectorAll(".cvm-way").forEach((b) => { const on = b.dataset.way === w; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
  root.querySelectorAll("[data-cvmseg]").forEach((x) => { x.hidden = !WAY_SEGS[w].includes(x.dataset.cvmseg); });
  if (WAY_SEGS[w][0] === "pic" || !WAY_SEGS[w].includes(curSeg)) segPick(WAY_SEGS[w][0]);
  root.querySelectorAll(".cvm-lay").forEach((x) => { x.hidden = w !== "layout"; });
  root.querySelectorAll(".cvm-pic").forEach((x) => { x.hidden = !x.classList.contains("cvm-pic-" + w); });
}
/** The chosen picture's name next to its buttons (or why it couldn't be read). */
const showPicName = (root, pic, name) => root.querySelectorAll(".cvm-pic-name").forEach((n) => { n.textContent = pic ? name || "" : "That picture couldn't be read."; });
/** A character place of a template, named by where it stands. */
const placeLabel = (c, i) => `Character ${i + 1}${c?.x == null ? "" : c.x < 38 ? " (left)" : c.x > 62 ? " (right)" : " (middle)"}`;
