// ---- A video's covers drawn from their designs (r.cover, r.covers): for Branding → YouTube thumbnail, which shows each
// and lets you use one as the thumbnail (2026-12-09, owner: "option to select and see cover on Branding > YT thumbnail").
async function renderDesign(r, d, cv) {
  const z = okSize(d.size), l = clone(d.layout), pics = reelPics(r), title = d.title ?? r.title ?? "";
  cv.width = z.w; cv.height = z.h;
  if (d.way === "scene" && d.scene) {
    const c = (r.clips || []).find((x) => x.id === d.scene.clip), still = c ? await sceneStill(r, c, d.scene.at).catch(() => null) : null;
    return draw(cv, { ...l, chars: [], fit: d.scene.fit || "fill" }, still, [], title);
  }
  if (d.way === "image" && imageOf(d.image)) return draw(cv, { ...l, chars: [], fit: d.layout?.fit || "fill" }, await loadImg("/" + imageOf(d.image).url), [], title);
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
    : `<div class="muted" style="font-size:12px">None yet: make one below and keep its design here.</div>`);
  box.querySelectorAll(".th-cv").forEach((el) => {
    const x = all.find((a) => a.k === Number(el.dataset.k)), cv = $(".th-cv-pv", el);
    renderDesign(r, x.d, cv).catch(() => {});
    $(".th-cv-edit", el).onclick = () => coverOpen(r, x.k, $("[data-cover-host]"));   // drawn in the Cover maker tab when it is there
    $(".th-cv-use", el).onclick = async (e) => {
      e.target.disabled = true;
      const big = document.createElement("canvas"); await renderDesign(r, x.d, big);
      const blob = await new Promise((ok) => big.toBlob(ok, "image/png"));
      const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” from its cover “${x.n}”`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
      e.target.disabled = false; if (d) { toast(`“${x.n}” is the video's thumbnail now (↶ undo brings the old one back)`); refresh(true); }
    };
  });
}

// On its own (the Workshop page, or start.sh): pictures from this Mac (or your images, in the studio) and a title, downloaded as a PNG.
// (2026-12-24, owner) the same layout as a video's cover maker: Size and Made from along the top, the settings of the way picked as side tabs.
async function page(main) {
  await loadTemplates();
  if (!CVM.layout) { main.innerHTML = `<div class="card"><h2>🎨 Cover maker</h2><div class="muted">No cover templates could be read.</div></div>`; return; }
  const st = { layout: clone(CVM.layout), size: { ...CVM.size } };
  const mine = typeof S !== "undefined" ? S.images || [] : [], ways = CVM_WAYS.filter(([k]) => k === "layout" || k === "upload" || (k === "image" && mine.length));
  let way = "layout", pic = null, curSeg = "tpl";
  main.innerHTML = `<div class="muted tb-desc">A cover (a YouTube thumbnail, a Shorts or Instagram cover, or any size) from a background picture, up to three characters and a title. In the studio it uses a video's own frames, characters and title, and saves the cover as its thumbnail.</div>
    <div class="cvm-top"><div class="cvm-toprow"><span class="cvm-lbl">Size</span>${sizePick(st.size)}<span class="cvm-lbl" style="margin-left:8px">Made from</span><div class="seg cvm-ways" role="group" aria-label="How the cover is made">${ways.map(([k, ic, l]) => `<button type="button" class="seg-b cvm-way ${k === way ? "on" : ""}" data-way="${k}" aria-pressed="${k === way}">${ic} ${l}</button>`).join("")}</div></div></div>
    <div class="cvm-grid"><div class="cvm-left">
      ${segBar(SEGS, "tpl").replace('class="re-tabs cvm-tabs"', 'class="re-tabs cvm-tabs cvm-side"')}
      <div class="cvm-card cvm-pane" data-pane="tpl"><div class="cvm-sec"><h3>Cover template</h3><div class="cvm-tpls">${tplCards()}</div></div></div>
      <div class="cvm-card cvm-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3><div class="cvm-chars"></div></div></div>
      <div class="cvm-card cvm-pane" data-pane="pic" hidden><div class="cvm-sec"><h3>Picture</h3>
        <div class="cvm-pic cvm-pic-image" hidden><button type="button" class="small cvm-pic-pick">🖼 Choose from your images…</button> <span class="muted cvm-pic-name" style="font-size:12px"></span></div>
        <div class="cvm-pic cvm-pic-upload" hidden><label class="add-drop" style="cursor:pointer">⬆ Choose a picture from your Mac…<input type="file" class="cvm-pic-file" accept="image/*" hidden></label><div class="muted" style="font-size:12px;margin-top:6px"><span class="cvm-pic-name"></span></div></div>
        ${field("Fit", `<select class="cvm-fit2"><option value="fill" selected>Fill the cover (cut to fit)</option><option value="whole">The whole picture, sides blurred</option></select>`)}</div></div>
      <div class="cvm-card cvm-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>${field("Title", `<input class="cvm-title" maxlength="120" value="Your title here">`)}${styleTitle(st.layout)}</div></div>
      <div class="cvm-card cvm-pane" data-pane="bg" hidden><div class="cvm-sec cvm-lay"><h3>Background</h3>${field("Picture", `<input type="file" class="cvm-bgfile" accept="image/*">`)}</div><div class="cvm-sec"><h3>Look</h3>${styleBg(st.layout)}</div></div>
    </div><div class="cvm-right">${stageHtml(st.size)}
      <div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="cvm-dl">⬇ Download the cover</button></div></div></div>`;
  const files = { bg: null, chars: [] };
  const fromFile = (f) => f ? loadImg(URL.createObjectURL(f)) : Promise.resolve(null);
  const charRows = () => { $(".cvm-chars", main).innerHTML = (st.layout.chars || []).map((_, i) => field(`Character ${i + 1}`, `<input type="file" class="cvm-chfile" data-i="${i}" accept="image/*">`)).join(""); };
  const ed = editor(main, { state: st, title: () => $(".cvm-title", main).value, bg: async () => way === "layout" ? files.bg : pic, char: async (i) => way === "layout" ? files.chars[i] || null : null, onUndo: () => restyle(main, st.layout) });
  const redraw = () => { if (way !== "layout") st.layout.fit = $(".cvm-fit2", main).value; else delete st.layout.fit; cmReadStyle(main, st.layout); return ed.redraw(); };
  const segPick = wireTabBar(main, "cvmseg", (k) => { curSeg = k; }, { panes: [".cvm-pane", "data-pane"] });
  const setWay = (w) => {
    way = w;
    main.querySelectorAll(".cvm-way").forEach((b) => { const on = b.dataset.way === w; b.classList.toggle("on", on); b.setAttribute("aria-pressed", String(on)); });
    main.querySelectorAll("[data-cvmseg]").forEach((x) => { x.hidden = !WAY_SEGS[w].includes(x.dataset.cvmseg); });
    if (WAY_SEGS[w][0] === "pic" || !WAY_SEGS[w].includes(curSeg)) segPick(WAY_SEGS[w][0]);
    main.querySelectorAll(".cvm-pic").forEach((x) => { x.hidden = !x.classList.contains("cvm-pic-" + w); });
    main.querySelectorAll(".cvm-lay").forEach((x) => { x.hidden = w !== "layout"; });
    redraw();
  };
  const setPic = async (url, name) => { pic = await loadImg(url); main.querySelectorAll(".cvm-pic-name").forEach((n) => { n.textContent = pic ? name || "" : "That picture couldn't be read."; }); redraw(); };
  main.addEventListener("click", async (e) => {
    if (e.target.closest(".cvm-pic-pick")) { const id = pickParts(await pickImage({ title: "A picture for the cover", kind: "thumbnail" })).id, im = id && imageOf(id); if (im) setPic("/" + im.url, im.name); return; }
    const wb = e.target.closest(".cvm-way"); if (wb) return setWay(wb.dataset.way);
    const b = e.target.closest("[data-cm]"); if (!b) return;
    CVM.sel = b.dataset.cm; const t = CVM.tpls.find((x) => x.id === CVM.sel); ed.undoPush(clone(st.layout)); st.layout = clone(t.layout); $(".cvm-tpls", main).innerHTML = tplCards(); restyle(main, st.layout); charRows(); ed.setSize(sizeOf(t), true);
  });
  main.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
  main.addEventListener("change", async (e) => {
    if (e.target.matches(".cvm-bgfile")) files.bg = await fromFile(e.target.files[0]);
    if (e.target.matches(".cvm-chfile")) files.chars[Number(e.target.dataset.i)] = await fromFile(e.target.files[0]);
    if (e.target.matches(".cvm-pic-file")) { const f0 = e.target.files[0]; if (f0) setPic(URL.createObjectURL(f0), f0.name); return; }
    if (e.target.closest(".cvm-style, .cvm-bgfile, .cvm-chfile, .cvm-fit2")) redraw();
  });
  $(".cvm-dl", main).onclick = () => ed.cv.toBlob((b) => { const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = "cover.png"; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }, "image/png");
  charRows(); setWay("layout");
}

ADDONS["cover-maker"] = { open: coverOpen, page, thumbs, count, strip, renderDesign, draw, reelPics, sceneStill, stillScenes, charImage, okSize, CM_SIZES, editTemplate };
