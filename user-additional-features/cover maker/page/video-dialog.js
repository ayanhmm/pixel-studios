// ---- The pop-up for a studio video: its frames, characters and title. It opens with the video's own design (r.cover) if
// it has one.
// (2026-12-17) Not named "open": a page-wide function called open replaced window.open, so every "open it ↗" in the
// studio (the accuracy score's site, links to sites) opened this pop-up instead.
async function coverOpen(r, k = 0, host = null) {   // host: drawn in that box (a video's Branding → YouTube thumbnail → Cover maker), else a pop-up   // k: which of the video's covers (0 the main cover, then its more covers, covers[k-1])
  await loadTemplates();
  if (!CVM.layout) return toast("No cover templates could be read.");
  const pics = reelPics(r), dur = Number(r.final_duration) || 0, scenes = stillScenes(r);
  const extra = Array.isArray(r.covers) ? r.covers : [];
  if (k < 0 || k > extra.length) k = 0;
  const one = k ? extra[k - 1] : r.cover, was = one && typeof one === "object" ? clone(one) : null;
  if (was?.template && CVM.tpls.some((t) => t.id === was.template)) CVM.sel = was.template;
  const st = { layout: was?.layout ? clone(was.layout) : clone(CVM.layout), size: okSize(was?.size || CVM.size) };
  let way = was?.way === "scene" && scenes.length ? "scene" : was?.way === "image" && imageOf(was.image) ? "image" : "layout";
  let pic = null, picId = was?.way === "image" ? was.image || "" : "";   // the picture of the image / site / upload ways
  // each character place: its picture (an id or ""), its variant
  const slot = (i) => st.layout.chars[i];
  (st.layout.chars || []).forEach((c, i) => { if (!was) { c.pic = pics.chars[i]?.id || ""; } else c.pic = pics.chars.some((p) => p.id === c.pic) ? c.pic : ""; });
  const sceneK = Math.max(0, scenes.findIndex((x) => x.c.id === was?.scene?.clip));
  const fitDef = was?.scene?.fit || ((r.format || r.final_format) === "landscape" ? "fill" : "whole");
  const at0 = was?.scene?.at ?? (scenes[sceneK]?.dur || 4) * 0.6;
  const html = `<h2>🎨 Cover maker</h2>
    <div class="muted" style="font-size:13px">A cover for “${esc(r.title)}” from its frames, its characters and its title, laid out by a cover template. The design is kept with the video.</div>
    <div class="cvm-top">
      <div class="cvm-toprow cvm-covers"><span class="cvm-lbl">Cover</span><select class="cvm-cover-pick" aria-label="Which cover of this video" style="width:auto">${[r.cover ? "Main cover" : "Main cover", ...extra.map((x) => x.name)].map((n, i) => `<option value="${i}" ${i === k ? "selected" : ""}>${esc(short(n, 30))}</option>`).join("")}</select>
      <button type="button" class="ghost small cvm-cover-add" ${extra.length >= 10 ? "disabled" : ""} data-tip="Another cover of this video (a copy of this one to change: another size, another look)">＋ Add a cover</button>
      <button type="button" class="ghost small cvm-cover-name" ${k ? "" : "hidden"} data-tip="Rename this cover">✎ Rename</button><button type="button" class="ghost small cvm-cover-del" ${k ? "" : "hidden"} data-tip="Take this cover off the video">🗑 Remove</button></div>
      <div class="cvm-toprow"><span class="cvm-lbl">Size</span>${sizePick(st.size)}<span class="cvm-lbl" style="margin-left:8px">Made from</span><div class="seg cvm-ways" role="group" aria-label="How the cover is made">${CVM_WAYS.map(([k, ic, l]) => `<button type="button" class="seg-b cvm-way ${k === way ? "on" : ""}" data-way="${k}" aria-pressed="${k === way}" ${k === "scene" && !scenes.length ? `disabled data-tip="None of the video's scenes is made from a template"` : `data-tip="${esc({ layout: "A cover template: its places for the characters, the title and a background (a frame of the video, or a place)", scene: "A still of one of the video's scenes, drawn by its scene template with its characters and place, at a moment you choose; the title goes on top", image: "One of your images (Catalog → Images) as the cover's picture, with the title on top", upload: "A picture from your Mac (made on an image site, or your own) as the cover's picture, with the title on top" }[k])}"`}>${ic} ${l}</button>`).join("")}</div></div></div>
    <div class="cvm-grid"><div class="cvm-left">
      ${segBar(SEGS, "tpl").replace('class="re-tabs cvm-tabs"', 'class="re-tabs cvm-tabs cvm-side"')}
      <div class="cvm-card cvm-pane" data-pane="tpl"><div class="cvm-sec"><h3>Cover template</h3><div class="cvm-tpls">${tplCards()}</div>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small cvm-save-tpl" data-tip="Keep this layout, its size, places and colours as a cover template of your own (Branding → Thumbnails)">＋ Save as my template</button><button type="button" class="ghost small cvm-del-tpl" ${CVM.tpls.find((t) => t.id === CVM.sel)?.builtin ? "hidden" : ""}>🗑 Delete template</button></div></div></div>
      <div class="cvm-card cvm-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3><div class="cvm-chars"></div></div></div>
      <div class="cvm-card cvm-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>
${field("Title", `<input class="cvm-title" maxlength="120" value="${esc(was?.title ?? r.title ?? "")}">`)}
        ${styleTitle(st.layout)}</div></div>
      <div class="cvm-card cvm-pane" data-pane="pic" hidden><div class="cvm-sec"><h3>Picture</h3>
        <div class="cvm-pic cvm-pic-image" hidden><button type="button" class="small cvm-pic-pick" ${(S.images || []).length ? "" : "disabled"}>🖼 Choose from your images…</button> <span class="muted cvm-pic-name" style="font-size:12px"></span>${(S.images || []).length ? "" : `<div class="muted" style="font-size:12px;margin-top:4px">No images in Catalog → Images yet.</div>`}</div>
        <div class="cvm-pic cvm-pic-upload" hidden><label class="add-drop" style="cursor:pointer">⬆ Choose a picture from your Mac…<input type="file" class="cvm-pic-file" accept="image/*" hidden></label>
          <div class="muted" style="font-size:12px;margin-top:6px">Make one on an image site first if you like: <a href="/images" target="_blank" rel="noopener">open the image sites ↗</a>, save the picture, then choose it here. <span class="cvm-pic-name"></span></div></div>
        ${field("Fit", `<select class="cvm-fit2"><option value="fill" selected>Fill the cover (cut to fit)</option><option value="whole">The whole picture, sides blurred</option></select>`)}
        <div class="muted" style="font-size:12px">A picture from your Mac is used for the thumbnail you make, but its design isn't kept with the video (your images are).</div></div></div>
      <div class="cvm-card cvm-pane" data-pane="bg" hidden>
      <div class="cvm-scenebox cvm-sec" hidden><h3>Scene</h3>
        ${field("Scene", `<select class="cvm-scene">${scenes.map((x, k) => `<option value="${k}" ${k === sceneK ? "selected" : ""}>${esc(short(x.label, 40))}</option>`).join("")}</select>`)}
        ${field("Fit", `<select class="cvm-fit"><option value="whole" ${fitDef === "whole" ? "selected" : ""}>The whole scene, sides blurred</option><option value="fill" ${fitDef === "fill" ? "selected" : ""}>Fill the cover (cut to fit)</option></select>`)}
        ${field("Moment", `<span class="row" style="gap:6px"><input type="range" class="cvm-st" min="0" max="${scenes[sceneK]?.dur || 4}" step="0.1" value="${Number(at0).toFixed(1)}" style="flex:1"><span class="muted cvm-stv" style="font-size:12px"></span></span>`)}
        <div class="muted" style="font-size:12px;margin:2px 0 6px">The title's place comes from the cover layout picked last; its colours and size are below.</div></div>
        <div class="cvm-lay cvm-sec"><h3>Background</h3>
      ${dur ? field("Frame", `<span class="row" style="gap:6px"><input type="range" class="cvm-t" min="0" max="${dur}" step="0.1" value="${Math.min(was?.frame ?? Math.min(1, dur / 3), dur).toFixed(1)}" style="flex:1"><span class="muted cvm-tv" style="font-size:12px"></span></span>`) : `<div class="muted" style="font-size:12px;margin:6px 0">No finished video yet: the background is a scene's place.</div>`}
      ${pics.places.length > 1 ? field("Place", `<select class="cvm-place">${pics.places.map((p) => `<option value="${esc(p.id)}" ${p.id === was?.place ? "selected" : ""}>${esc(short(p.name, 30))}</option>`).join("")}</select>`) : ""}</div>
        <div class="cvm-sec"><h3>Look</h3>${styleBg(st.layout)}</div></div>
    </div><div class="cvm-right">${stageHtml(st.size)}</div></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost cvm-dl0" data-tip="Download this cover as a PNG (any size)">⬇ PNG</button><button type="button" class="ghost cvm-keep" data-tip="Keep this design with the video (it opens like this next time) without changing its thumbnail">💾 Keep the design</button><button type="button" class="cvm-use">Use as the thumbnail</button></div>`;
  let root;
  if (host) {   // a fresh box each time, as the pop-up has: no listeners from the cover shown before (2026-12-25)
    const box = host.cloneNode(false); host.replaceWith(box); host = box; host.classList.remove("dirty");
    host.innerHTML = html; root = host; host.classList.add("cvm-inline");
    $("h2", root)?.remove(); $('button[value="cancel"]', root)?.remove();
    host.addEventListener("input", () => host.classList.add("dirty")); host.addEventListener("click", (e) => { if (e.target.closest("button, [data-cm], .cvm-ov")) host.classList.add("dirty"); });
  } else { modal(html, () => {}, { cls: "wide", nodirty: true }); root = $("#modal-body"); }
  let curSeg = "tpl";
  const segPick = wireTabBar(root, "cvmseg", (k) => { curSeg = k; }, { panes: [".cvm-pane", "data-pane"] });
  let frame = null, still = null;
  const charPic = (i) => { const c = slot(i); if (!c?.pic) return null; return slotPicOf(r, c.pic, c.variant || "") || null; };
  const charType = (i) => { const p = charPic(i); if (!p) return null; if (p.model) return "3d"; const im = picOf(r, slot(i).pic)?.image; return pictureType(im) === "rigged-2d" ? "rigged-2d" : ""; };
  let charSel = 0;   // which character place's form shows
  const charRows = () => {   // the chosen character place of the template: its picture, variant, pose, turn, mirrored
    const n = (st.layout.chars || []).length;
    charSel = Math.max(0, Math.min(charSel, n - 1));
    $(".cvm-chars", root).innerHTML = n ? whoSel(n, charSel, (k) => pics.chars.find((p) => p.id === slot(k).pic)?.name || "") + [charSel].map((i) => {
      const c = slot(i), im = c.pic ? picOf(r, c.pic)?.image : null, vs = variantsOf(im), type = charType(i);
      const note3d = type === "3d" && !(addOn("3d-player") && window.PS3D) ? `<div class="muted" style="font-size:11px">Without the 3D player its poster is shown, not posed.</div>` : "";
      return charRow(i, field("Picture", `<select class="cvm-chp" data-i="${i}"><option value="">None</option>${pics.chars.map((p) => `<option value="${esc(p.id)}" ${c.pic === p.id ? "selected" : ""}>${esc(short(p.name, 30))}</option>`).join("")}</select>`)
        + (vs.length ? field("Variant", `<select class="cvm-var" data-i="${i}">${vs.map((v) => `<option value="${esc(v.default ? "" : v.id)}" ${(c.variant || "") === (v.default ? "" : v.id) ? "selected" : ""}>${esc(short(v.name, 30))}${v.default ? " (main)" : ""}</option>`).join("")}</select>`) : "")
        + (c.pic ? slotPose(i, type === "3d" && !(addOn("3d-player") && window.PS3D) ? "3d" : type, c.pose || "", note3d) : "")
        + (c.pic ? rotField(i, c.rot) : "")
        + field("Mirrored", `<input type="checkbox" class="cvm-flip" data-i="${i}" ${c.flip ? "checked" : ""}>`));
    }).join("") : `<div class="muted" style="font-size:12px;margin:6px 0">This template has no characters.</div>`;
    if (n && !pics.chars.length) $(".cvm-chars", root).insertAdjacentHTML("beforeend", `<div class="muted" style="font-size:12px">The video's scenes have no characters yet.</div>`);
  };
  const placeUrl = () => (pics.places.find((p) => p.id === $(".cvm-place", root)?.value) || pics.places[0])?.url;
  const ed = editor(root, {
    state: st,
    title: () => $(".cvm-title", root).value,
    hasBg: () => true,
    bg: async () => way === "scene" ? still : way !== "layout" ? pic : st.layout.bg === "frame" && frame ? frame : await loadImg(placeUrl()) || frame,
    char: (i) => way !== "layout" ? null : charImage(charPic(i), slot(i)?.pose || ""),
    onUndo: () => { restyle(root, st.layout); charRows(); const bgF = $(".cvm-bg", root)?.closest(".cvm-f"); if (bgF) bgF.hidden = way !== "layout"; },
  });
  ed.onPick = (k) => { if (/^c\d+$/.test(k) && Number(k.slice(1)) !== charSel) { charSel = Number(k.slice(1)); charRows(); } };
  wireRot(root, (i) => way !== "layout" ? null : slot(i), () => redraw(), ed);
  const redraw = () => { if (way === "scene") st.layout.fit = $(".cvm-fit", root).value; else if (way !== "layout") st.layout.fit = $(".cvm-fit2", root).value; else if (st.layout.fit) delete st.layout.fit; cmReadStyle(root, st.layout); return ed.redraw(); };
  const grab = async () => { const t = Number($(".cvm-t", root)?.value || 0); if ($(".cvm-tv", root)) $(".cvm-tv", root).textContent = t.toFixed(1) + " s"; frame = await frameAt(r, t); redraw(); };
  const pick = (id) => {
    const keep = (st.layout.chars || []).map((c) => ({ pic: c.pic, variant: c.variant }));
    CVM.sel = id; const t = CVM.tpls.find((x) => x.id === id);
    ed.undoPush(clone(st.layout));
    st.layout = clone(t.layout); st.size = sizeOf(t);
    (st.layout.chars || []).forEach((c, i) => { c.pic = keep[i]?.pic ?? pics.chars[i]?.id ?? ""; if (keep[i]?.variant) c.variant = keep[i].variant; });
    ed.setSize(st.size, true);
    $(".cvm-tpls", root).innerHTML = tplCards();
    restyle(root, st.layout);
    $(".cvm-del-tpl", root).hidden = !!t.builtin;
    charRows(); redraw();
  };
  const snap = async () => {   // the scene still at its moment
    const x = scenes[Number($(".cvm-scene", root).value) || 0], t = Number($(".cvm-st", root).value) || 0;
    $(".cvm-stv", root).textContent = t.toFixed(1) + " s";
    const n = (snap.n = (snap.n || 0) + 1);
    const got = x ? await sceneStill(r, x.c, t).catch(() => null) : null;
    if (n !== snap.n) return;   // a newer moment was asked for meanwhile
    still = got; if (!got) toast("That scene couldn't be drawn as a still."); redraw();
  };
  const setWay = (w) => {
    way = w;
    root.querySelectorAll(".cvm-way").forEach((b) => { const on = b.dataset.way === w; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
    root.querySelectorAll("[data-cvmseg]").forEach((x) => { x.hidden = !WAY_SEGS[w].includes(x.dataset.cvmseg); });   // each way has its own side tabs
    if (WAY_SEGS[w][0] === "pic" || !WAY_SEGS[w].includes(curSeg)) segPick(WAY_SEGS[w][0]);   // a picture way opens on its Picture tab
    $(".cvm-scenebox", root).hidden = w !== "scene"; root.querySelectorAll(".cvm-lay").forEach((x) => { x.hidden = w !== "layout"; });
    root.querySelectorAll(".cvm-pic").forEach((x) => { x.hidden = !x.classList.contains("cvm-pic-" + w); });
    const bgF = $(".cvm-bg", root)?.closest(".cvm-f"); if (bgF) bgF.hidden = w !== "layout";
    if (w === "scene") snap(); else redraw();
  };
  const setPic = async (url, id, name) => { pic = await loadImg(url); picId = id || ""; root.querySelectorAll(".cvm-pic-name").forEach((n) => { n.textContent = pic ? name || "" : "That picture couldn't be read."; }); redraw(); };
  // the design as the video keeps it (its cover field)
  const design = () => {
    const l = clone(cmReadStyle(root, st.layout));
    (l.chars || []).forEach((c) => { if (!c.pic) { delete c.pic; delete c.variant; } if (!c.variant) delete c.variant; if (!c.pose) delete c.pose; if (!c.flip) delete c.flip; if (!c.rot) delete c.rot; });
    if (way === "layout" || way === "upload") delete l.fit; else if (way !== "scene") l.fit = $(".cvm-fit2", root).value;
    const d = { way: way === "upload" ? "layout" : way, template: CVM.sel, size: { ...st.size }, layout: l, title: $(".cvm-title", root).value.slice(0, 120) };
    if ($(".cvm-t", root)) d.frame = Number($(".cvm-t", root).value) || 0;
    if ($(".cvm-place", root)) d.place = $(".cvm-place", root).value;
    const x = scenes[Number($(".cvm-scene", root)?.value) || 0];
    if (x) d.scene = { clip: x.c.id, at: Number($(".cvm-st", root).value) || 0, fit: $(".cvm-fit", root).value };
    if (way === "scene" && !x) d.way = "layout";
    if (way === "image") { if (picId) d.image = picId; else d.way = "layout"; }   // (none chosen yet: nothing to keep of it)
    return d;
  };
  const keep = (more) => {   // this cover's design into the video (the main one: cover; else its place in covers)
    const d = design(), body = {};
    if (k) { const l = extra.map((x) => clone(x)); l[k - 1] = { ...d, name: extra[k - 1].name }; body.covers = more ? [...l, more] : l; } else { body.cover = d; if (more) body.covers = [...extra, more]; }
    return call("POST", `reels/${r.id}`, body).then((x) => { if (x) { r.cover = x.cover; r.covers = x.covers; } return x; }).catch(() => null);
  };
  const reopen = async (n) => { const full = await (await fetch(`/api/reels/${r.id}`)).json().catch(() => null); if (full) { Object.assign(r, { cover: full.cover, covers: full.covers }); if (!full.covers) delete r.covers; if (!full.cover) delete r.cover; } coverOpen(r, n, host); };
  $(".cvm-cover-pick", root).onchange = async (e) => { const n = Number(e.target.value); if (await keep()) reopen(n); };
  $(".cvm-cover-add", root).onclick = async () => {
    const name = prompt("A name for the new cover:", `Cover ${extra.length + 2}`.slice(0, 40));
    if (!name || !name.trim()) return;
    const d = { ...design(), name: name.trim().slice(0, 40) };
    if (await keep(d)) reopen(extra.length + 1);
  };
  $(".cvm-cover-name", root).onclick = async () => {
    const name = prompt("A new name for this cover:", extra[k - 1].name);
    if (!name || !name.trim()) return;
    const l = extra.map((x) => clone(x)); l[k - 1] = { ...design(), name: name.trim().slice(0, 40) };
    if (await call("POST", `reels/${r.id}`, { covers: l }).catch(() => null)) reopen(k);
  };
  $(".cvm-cover-del", root).onclick = async () => {
    if (!confirm(`Take the cover “${extra[k - 1].name}” off this video?`)) return;
    const l = extra.filter((_, i) => i !== k - 1);
    if (await call("POST", `reels/${r.id}`, { covers: l.length ? l : null }).catch(() => null)) reopen(0);
  };
  $(".cvm-dl0", root).onclick = () => ed.cv.toBlob((b) => { const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = `${(k ? extra[k - 1].name : "cover").replace(/[^\w-]+/g, "-")}-${st.size.w}x${st.size.h}.png`; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }, "image/png");
  root.addEventListener("click", async (e) => {
    if (e.target.closest(".cvm-pic-pick")) { const id = pickParts(await pickImage({ title: "A picture for the cover", kind: "thumbnail" })).id, im = id && imageOf(id); if (im) setPic("/" + im.url, id, im.name); return; }
    const wb = e.target.closest(".cvm-way"); if (wb && !wb.disabled) return setWay(wb.dataset.way); const b = e.target.closest("[data-cm]"); if (b) pick(b.dataset.cm); });
  root.addEventListener("input", (e) => { if (e.target.matches(".cvm-st")) { clearTimeout(snap.t); snap.t = setTimeout(snap, 200); return; } if (e.target.matches(".cvm-t")) { clearTimeout(grab.t); grab.t = setTimeout(grab, 150); } else if (e.target.closest(".cvm-style, .cvm-title, .cvm-place")) redraw(); });
  root.addEventListener("change", (e) => {
    const i = Number(e.target.dataset.i);
    if (e.target.matches(".cvm-who")) { charSel = Number(e.target.value) || 0; return charRows(); }
    if (e.target.matches(".cvm-fit, .cvm-fit2")) return redraw();
    if (e.target.matches(".cvm-pic-file")) { const f0 = e.target.files[0]; if (f0) setPic(URL.createObjectURL(f0), "", f0.name); return; }
    if (e.target.matches(".cvm-scene")) { const x = scenes[Number(e.target.value) || 0]; const s0 = $(".cvm-st", root); s0.max = x.dur; s0.value = (x.dur * 0.6).toFixed(1); snap(); return; }
    if (e.target.matches(".cvm-chp")) { const c = slot(i); c.pic = e.target.value; delete c.variant; const ty = charType(i); if (c.pose && (!ty || moveType(poseOf(c.pose)) !== ty)) delete c.pose; charRows(); return redraw(); }
    if (e.target.matches(".cvm-var")) { const c = slot(i); if (e.target.value) c.variant = e.target.value; else delete c.variant; const ty = charType(i); if (c.pose && (!ty || moveType(poseOf(c.pose)) !== ty)) delete c.pose; charRows(); return redraw(); }
    if (e.target.matches(".cvm-pose")) { if (e.target.value) slot(i).pose = e.target.value; else delete slot(i).pose; return redraw(); }
    if (e.target.matches(".cvm-flip")) { if (e.target.checked) slot(i).flip = true; else delete slot(i).flip; return redraw(); }
    if (e.target.closest(".cvm-style, .cvm-place")) redraw();
  });
  $(".cvm-save-tpl", root).onclick = async () => {
    const name = prompt("A name for this cover template:", `${CVM.tpls.find((t) => t.id === CVM.sel)?.name || "Cover"} (mine)`.slice(0, 40));
    if (!name) return;
    const d = await call("POST", "cover-maker/templates", { name: name.trim(), size: { w: st.size.w, h: st.size.h }, layout: tplLayout(design().layout) }).catch(() => null);
    if (!d) return;
    const l = st.layout; await loadTemplates(); CVM.sel = d.id; $(".cvm-tpls", root).innerHTML = tplCards(); $(".cvm-del-tpl", root).hidden = false; st.layout = l; toast(`Saved the cover template “${d.name}”`);
  };
  $(".cvm-del-tpl", root).onclick = async () => {
    const t = CVM.tpls.find((x) => x.id === CVM.sel);
    if (!t || t.builtin || !confirm(`Delete the cover template “${t.name}”? It moves to Recently deleted (⚙ ▾).`)) return;
    if (!await call("DELETE", `cover-maker/templates/${t.id}`).catch(() => null)) return;
    await loadTemplates(); pick(CVM.sel); toast("Deleted");
  };
  $(".cvm-keep", root).onclick = async (e) => { e.target.disabled = true; const d = await keep(); e.target.disabled = false; if (d) { host?.classList.remove("dirty"); toast("Kept the cover design with the video"); } };
  $(".cvm-use", root).onclick = async (e) => {
    e.target.disabled = true;
    await redraw();
    const blob = await new Promise((ok) => ed.cv.toBlob(ok, "image/png"));
    const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” with the cover maker`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
    if (d) await keep();
    e.target.disabled = false;
    if (!d) return;
    if (host) host.classList.remove("dirty"); else $("#modal").close();
    toast("The cover is the video's thumbnail now (↶ undo brings the old one back)"); refresh(true);
  };
  charRows();
  if (way === "image") { const im = imageOf(picId); await setPic(im ? "/" + im.url : "", picId, im?.name); }
  setWay(way);
  if (way === "layout") { if ($(".cvm-t", root)) grab(); }
  return ed;
}
// A template keeps the layout without the video's own pictures and variants (characters differ per video); poses stay.
const tplLayout = (l) => { const x = clone(l); (x.chars || []).forEach((c) => { delete c.pic; delete c.variant; }); delete x.fit; return x; };

