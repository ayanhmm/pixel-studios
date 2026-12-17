// ---- A video's covers drawn from their designs (r.cover, r.covers): for Branding → YouTube thumbnail, which shows each
// and lets you use one as the thumbnail (2026-12-09, owner: "option to select and see cover on Branding > YT thumbnail").
async function renderDesign(r, d, cv) {
  const z = okSize(d.size), l = clone(d.layout), pics = reelPics(r), title = d.title ?? r.title ?? "";
  cv.width = z.w; cv.height = z.h;
  if (d.way === "scene" && d.scene) {
    const c = (r.clips || []).find((x) => x.id === d.scene.clip), still = c ? await sceneStill(r, c, d.scene.at).catch(() => null) : null;
    return draw(cv, { ...l, chars: [], fit: d.scene.fit || "fill" }, still, [], title);
  }
  const frame = l.bg === "frame" && r.final_file ? await frameAt(r, d.frame || 0) : null;
  const bg = frame || await loadImg((pics.places.find((p) => p.id === d.place) || pics.places[0])?.url);
  const chars = await Promise.all((l.chars || []).map((c) => c.pic ? charImage(slotPicOf(r, c.pic, c.variant || ""), c.pose || "") : null));
  return draw(cv, l, bg, chars, title);
}
function strip(r, box) {
  if (!box) return;
  const all = [r.cover ? { d: r.cover, n: "Main cover", k: 0 } : null, ...(r.covers || []).map((d, i) => ({ d, n: d.name, k: i + 1 }))].filter(Boolean);
  box.innerHTML = `<b style="font-size:13px">Covers made with the cover maker</b>` + (all.length ? `<div class="row" style="gap:10px;flex-wrap:wrap;margin-top:6px">${all.map((x) => `<div class="th-cv" data-k="${x.k}" style="display:grid;gap:4px;width:170px"><canvas class="th-cv-pv" style="max-width:170px;max-height:110px;width:auto;height:auto;justify-self:start;background:#1b1f2a;border-radius:6px" aria-label="${esc(x.n)}"></canvas>
      <span style="font-size:12px"><b>${esc(short(x.n, 22))}</b> <span class="muted">${okSize(x.d.size).w}×${okSize(x.d.size).h}</span></span>
      <span class="row" style="gap:4px"><button type="button" class="small th-cv-use" data-tip="Make this cover the video's YouTube thumbnail">Use</button><button type="button" class="ghost small th-cv-edit">✎ Edit</button></span></div>`).join("")}</div>`
    : `<div class="muted" style="font-size:12px">None yet: 🎨 Cover maker… makes one and keeps its design here.</div>`);
  box.querySelectorAll(".th-cv").forEach((el) => {
    const x = all.find((a) => a.k === Number(el.dataset.k)), cv = $(".th-cv-pv", el);
    renderDesign(r, x.d, cv).catch(() => {});
    $(".th-cv-edit", el).onclick = () => coverOpen(r, x.k);
    $(".th-cv-use", el).onclick = async (e) => {
      e.target.disabled = true;
      const big = document.createElement("canvas"); await renderDesign(r, x.d, big);
      const blob = await new Promise((ok) => big.toBlob(ok, "image/png"));
      const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” from its cover “${x.n}”`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
      e.target.disabled = false; if (d) { toast(`“${x.n}” is the video's thumbnail now (↶ undo brings the old one back)`); refresh(true); }
    };
  });
}

// On its own (start.sh): pictures from this Mac and a title, downloaded as a PNG.
async function page(main) {
  await loadTemplates();
  if (!CVM.layout) { main.innerHTML = `<div class="card"><h2>🎨 Cover maker</h2><div class="muted">No cover templates could be read.</div></div>`; return; }
  const st = { layout: clone(CVM.layout), size: { ...CVM.size } };
  main.innerHTML = `<div class="card"><h2>🎨 Cover maker</h2><div class="muted" style="font-size:13px">A cover (a YouTube thumbnail, a Shorts or Instagram cover, or any size) from a background picture, up to three characters and a title. In the studio it uses a video's own frames, characters and title, and saves the cover as its thumbnail.</div>
    <div class="cvm-grid"><div class="cvm-left">
      <div class="row" style="gap:8px;align-items:center"><b style="font-size:13px">Size</b>${sizePick(st.size)}</div>
      <b style="font-size:13px">Cover template</b><div class="cvm-tpls">${tplCards()}</div>
      ${field("Title", `<input class="cvm-title" maxlength="120" value="Your title here">`)}
      ${field("Background", `<input type="file" class="cvm-bgfile" accept="image/*">`)}
      <div class="cvm-chars"></div>${cmStyleFields(st.layout)}</div>
    <div class="cvm-right">${stageHtml(st.size)}
      <div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="cvm-dl">⬇ Download the cover</button></div></div></div></div>`;
  const files = { bg: null, chars: [] };
  const fromFile = (f) => f ? loadImg(URL.createObjectURL(f)) : Promise.resolve(null);
  const charRows = () => { $(".cvm-chars", main).innerHTML = (st.layout.chars || []).map((_, i) => field(`Character ${i + 1}`, `<input type="file" class="cvm-chfile" data-i="${i}" accept="image/*">`)).join(""); };
  const ed = editor(main, { state: st, title: () => $(".cvm-title", main).value, bg: async () => files.bg, char: async (i) => files.chars[i] || null, onUndo: () => { $(".cvm-style", main).outerHTML = cmStyleFields(st.layout); } });
  const redraw = () => { cmReadStyle(main, st.layout); return ed.redraw(); };
  main.addEventListener("click", (e) => { const b = e.target.closest("[data-cm]"); if (!b) return; CVM.sel = b.dataset.cm; const t = CVM.tpls.find((x) => x.id === CVM.sel); ed.undoPush(clone(st.layout)); st.layout = clone(t.layout); $(".cvm-tpls", main).innerHTML = tplCards(); $(".cvm-style", main).outerHTML = cmStyleFields(st.layout); charRows(); ed.setSize(sizeOf(t), true); });
  main.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
  main.addEventListener("change", async (e) => {
    if (e.target.matches(".cvm-bgfile")) files.bg = await fromFile(e.target.files[0]);
    if (e.target.matches(".cvm-chfile")) files.chars[Number(e.target.dataset.i)] = await fromFile(e.target.files[0]);
    if (e.target.closest(".cvm-style, .cvm-bgfile, .cvm-chfile")) redraw();
  });
  $(".cvm-dl", main).onclick = () => ed.cv.toBlob((b) => { const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = "cover.png"; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }, "image/png");
  charRows(); redraw();
}

ADDONS["cover-maker"] = { open: coverOpen, page, thumbs, count, strip, renderDesign, draw, reelPics, sceneStill, stillScenes, charImage, okSize, CM_SIZES, editTemplate };
