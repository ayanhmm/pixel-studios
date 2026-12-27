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
  const chars = await Promise.all((l.chars || []).map((c) => c.pic ? charImage(slotPicOf(r, c.pic, c.variant || ""), c.pose || "", c) : null));
  return draw(cv, l, bg, chars, title);
}
function strip(r, box) {
  if (!box) return;
  const all = [r.cover ? { d: r.cover, n: "Main cover", k: 0 } : null, ...(r.covers || []).map((d, i) => ({ d, n: d.name, k: i + 1 }))].filter(Boolean);
  box.innerHTML = `<b style="font-size:var(--size-note)">Covers made with the cover maker</b>` + (all.length ? `<div class="row" style="gap:10px;flex-wrap:wrap;margin-top:6px">${all.map((x) => `<div class="th-cv" data-k="${x.k}" style="display:grid;gap:4px;width:170px"><canvas class="th-cv-pv" style="max-width:170px;max-height:110px;width:auto;height:auto;justify-self:start;background:#1b1f2a;border-radius:var(--round-control)" aria-label="${esc(x.n)}"></canvas>
      <span style="font-size:var(--size-small)"><b>${esc(short(x.n, 22))}</b> <span class="muted">${okSize(x.d.size).w}×${okSize(x.d.size).h}</span></span>
      <span class="row" style="gap:4px"><button type="button" class="small th-cv-use" data-tip="Make this cover the video's thumbnail">Use</button><button type="button" class="ghost small th-cv-edit">✎ Edit</button></span></div>`).join("")}</div>`
    : `<div class="muted" style="font-size:var(--size-small)">None yet: make one below and keep its design here.</div>`);
  box.querySelectorAll(".th-cv").forEach((el) => {
    const x = all.find((a) => a.k === Number(el.dataset.k)), cv = $(".th-cv-pv", el);
    renderDesign(r, x.d, cv).catch(() => {});
    $(".th-cv-edit", el).onclick = () => coverOpen(r, x.k, $("[data-cover-host]"));   // drawn in the Cover maker tab when it is there
    $(".th-cv-use", el).onclick = async (e) => {
      e.target.disabled = true;
      const big = document.createElement("canvas"); await renderDesign(r, x.d, big);
      const blob = await canvasPng(big);
      const d = blob && await thumbStep(r, `Made the thumbnail of “${short(r.title)}” from its cover “${x.n}”`, () => upload(`reels/${r.id}/thumbnail/upload`, new File([blob], "cover.png", { type: "image/png" })));
      e.target.disabled = false; if (d) { toast(`“${x.n}” is the video's thumbnail now (↶ undo brings the old one back)`); refresh(true); }
    };
  });
}

// On its own (the Workshop page, or start.sh): pictures from this Mac (or your images, in the studio) and a title, downloaded as a PNG.
// (2026-12-24, owner) the same layout as a video's cover maker: Size and Made from along the top, the settings of the way picked as side tabs.
// (2026-12-25, owner: "give them overview and editing desk page") in the studio its page is the Overview (your cover templates) and
// ?desk=1 the desk. The cover on the desk stays as you left it while you look elsewhere: its box is kept (CVM.desk) and put back.
const onCoverDesk = () => document.documentElement.classList.contains("alone") || new URLSearchParams(location.search).has("desk");
async function page(main) {
  const desk = onCoverDesk();
  if (!desk) return thumbs(main);
  if (CVM.desk?.isConnected) return;   // drawn again while you work on it: nothing to redraw
  await loadTemplates();
  if (addOnDrawStale("cover-maker") || !onCoverDesk()) return;   // left for another page while the templates loaded: don't draw over it
  main.innerHTML = "";
  if (CVM.desk && CVM.tpls.length) { main.append(CVM.desk); showTpls(CVM.desk); return; }
  CVM.desk = document.createElement("div");
  main.append(CVM.desk);
  drawCoverDesk(CVM.desk);
}
/** The Details boxes every cover has: its size, and what it is made from. */
const coverMadeOf = (size, ways) => `<div class="dt-f"><label>Size</label>${sizePick(size)}</div>${ways ? `<div class="dt-f dt-wide"><label>Made from</label>${ways}</div>` : ""}`;
/** One picture to choose on the desk (k: "bg" or a character place's number): from the library, from this computer, or taken off again. */
const pickRow = (k, label, has) => `<div class="cvm-pickrow"><span>${label}${has ? ` <span class="cvm-has">chosen</span>` : ""}</span><span class="row" style="gap:6px;flex-wrap:wrap">${(S.images || []).length ? `<button type="button" class="ghost small cvm-lib" data-k="${k}">From the library</button>` : ""}<label class="ghost-btn cvm-pc">From this computer<input type="file" class="cvm-file" data-k="${k}" accept="image/*" hidden></label>${has ? `<button type="button" class="ghost small icon-only cvm-off" data-k="${k}" data-tip="Take it off" aria-label="Take it off">${lineIcon("cross", 14)}</button>` : ""}</span></div>`;
function drawCoverDesk(main) {
  if (!CVM.layout) { main.innerHTML = `<div class="card"><h2>Cover maker</h2><div class="muted">No cover templates could be read.</div></div>`; CVM.desk = null; return; }
  const st = { layout: clone(CVM.layout), size: { ...CVM.size } };
  const mine = typeof S !== "undefined" ? S.images || [] : [], ways = CVM_WAYS.filter(([k]) => k === "layout" || k === "upload" || (k === "image" && mine.length));
  let way = "layout", pic = null, curSeg = "tpl";
  const inStudio = !document.documentElement.classList.contains("alone");   // on its own there is no library to save to
  main.innerHTML = `<h2>Make a cover ${help(`A YouTube thumbnail, a Shorts or Instagram cover, or any size: a background, up to three characters and a title.${inStudio ? " For a cover made from a video's own frames and characters, open that video's Branding, YouTube thumbnail." : ""}`)}</h2>
    <div class="cvm-grid"><div class="cvm-left mk-sided">
      ${segBar(SEGS, "tpl")}
      <div class="cvm-card cvm-pane mk-pane" data-pane="tpl"><div class="cvm-sec"><h3>Cover template</h3><div class="cvm-tpls">${tplCards()}</div></div></div>
      <div class="cvm-card cvm-pane mk-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3><div class="cvm-chars"></div></div></div>
      ${picturePane(mine.length)}
      <div class="cvm-card cvm-pane mk-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>${field("Title", `<input class="cvm-title" maxlength="120" value="Your title here">`)}${styleTitle(st.layout)}</div></div>
      <div class="cvm-card cvm-pane mk-pane" data-pane="bg" hidden><div class="cvm-sec cvm-lay"><h3>Background</h3>${pickRow("bg", "Picture")}</div><div class="cvm-sec"><h3>Look</h3>${styleBg(st.layout)}</div></div>
    </div><div class="cvm-right">${stageHtml(st.size)}</div></div>
    ${detailsBoard({ ...(inStudio ? { name: "", nameCls: "cvm-name", namePlaceholder: "Name this cover", tags: "", own: ["thumbnail", "cover"], about: "" } : {}), extra: coverMadeOf(st.size, waysBar(ways, way)), note: inStudio ? "Saved covers are in the library's Images: pick one as any video's thumbnail." : "",
      buttons: `<button type="button" class="ghost cvm-again">Start again</button><button type="button" class="${inStudio ? "ghost " : ""}cvm-dl">Download the cover</button>${inStudio ? `<button type="button" class="cvm-save" data-tip="Keeps the cover as a picture in the library's Images">Save to library</button>` : ""}` })}`;
  wireTagEditors(main);
  const files = { bg: null, chars: [] };
  const fromFile = (f) => f ? loadImg(URL.createObjectURL(f)) : Promise.resolve(null);
  const charRows = () => {   // each character place of the template, named by where it stands (left, middle, right); none: says so
    const cs = st.layout.chars || [];
    $(".cvm-chars", main).innerHTML = cs.length ? cs.map((c, i) => pickRow(i, placeLabel(c, i), files.chars[i])).join("") + `<div class="muted" style="font-size:var(--size-small)">A PNG with a see-through background works best.</div>`
      : `<div class="muted" style="font-size:var(--size-small)">This template has no characters.</div>`;
  };
  // what is still empty, shown on the cover itself as places to press (never part of the picture that is saved)
  const empties = () => {
    if (way !== "layout") return pic ? "" : `<button type="button" class="cvm-empty wide" data-choose="pic">Choose a picture</button>`;
    const z = st.size, k = Math.min(z.w, z.h);
    return (files.bg ? "" : `<button type="button" class="cvm-empty wide" data-choose="bg">Choose a background</button>`)
      + (st.layout.chars || []).map((c, i) => { if (files.chars[i]) return ""; const h = c.h * k / z.h, wd = c.h * .5 * k / z.w; return `<button type="button" class="cvm-empty" data-choose="${i}" aria-label="${esc(placeLabel(c, i))}: choose a picture" style="left:${c.x - wd / 2}%;top:${Math.max(0, c.y - h)}%;width:${wd}%;height:${Math.min(h, c.y)}%">${lineIcon("person", 30)}<span>Add</span></button>`; }).join("");
  };
  const setFile = (k, img) => { if (k === "bg") files.bg = img; else files.chars[Number(k)] = img; charRows(); $(".cvm-lay .cvm-pickrow", main).outerHTML = pickRow("bg", "Picture", files.bg); redraw(); };
  const fromLibrary = async (k) => { const id = pickParts(await pickImage({ title: k === "bg" ? "A background for the cover" : "A character for the cover", kind: k === "bg" ? "background" : "character" })).id, im = id && imageOf(id); if (im) setFile(k, await loadImg("/" + im.url)); };
  // a press on an empty place: the library where there is one, else a file from this computer
  const choose = (k) => { if (k === "pic") { segPick("pic"); if (way === "image") $(".cvm-pic-pick", main)?.click(); else $(".cvm-pic-file", main)?.click(); return; }
    segPick(k === "bg" ? "bg" : "chars"); if (mine.length) fromLibrary(k); else $(`.cvm-file[data-k="${k}"]`, main)?.click(); };
  const ed = editor(main, { state: st, title: () => $(".cvm-title", main).value, bg: async () => way === "layout" ? files.bg : pic, char: async (i) => way === "layout" ? files.chars[i] || null : null, onUndo: () => restyle(main, st.layout), empties });
  const redraw = () => { if (way !== "layout") st.layout.fit = $(".cvm-fit2", main).value; else delete st.layout.fit; cmReadStyle(main, st.layout); return ed.redraw(); };
  const segPick = wireTabBar(main, "cvmseg", (k) => { curSeg = k; }, { panes: [".cvm-pane", "data-pane"] });
  const setWay = (w) => {
    way = w;
    applyWay(main, w, curSeg, segPick);
    redraw();
  };
  const setPic = async (url, name) => { pic = await loadImg(url); showPicName(main, pic, name); redraw(); };
  main.addEventListener("click", async (e) => {
    const em = e.target.closest("[data-choose]"); if (em) return choose(em.dataset.choose);
    const lib = e.target.closest(".cvm-lib"); if (lib) return fromLibrary(lib.dataset.k);
    const off = e.target.closest(".cvm-off"); if (off) return setFile(off.dataset.k, null);
    if (e.target.closest(".cvm-pic-pick")) { const id = pickParts(await pickImage({ title: "A picture for the cover", kind: "thumbnail" })).id, im = id && imageOf(id); if (im) setPic("/" + im.url, im.name); return; }
    const wb = e.target.closest(".cvm-way"); if (wb) return setWay(wb.dataset.way);
    const b = e.target.closest("[data-cm]"); if (!b) return;
    CVM.sel = b.dataset.cm; const t = CVM.tpls.find((x) => x.id === CVM.sel); ed.undoPush(clone(st.layout)); st.layout = clone(t.layout); showTpls(main); restyle(main, st.layout); charRows(); ed.setSize(sizeOf(t), true);
  });
  main.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
  main.addEventListener("change", async (e) => {
    if (e.target.matches(".cvm-file")) return setFile(e.target.dataset.k, await fromFile(e.target.files[0]));
    if (e.target.matches(".cvm-pic-file")) { const f0 = e.target.files[0]; if (f0) setPic(URL.createObjectURL(f0), f0.name); return; }
    if (e.target.closest(".cvm-style, .cvm-fit2")) redraw();
  });
  $(".cvm-again", main).onclick = () => { if (confirm("Start a new cover? The one on the desk is dropped.")) { main.remove(); CVM.desk = null; render(); } };
  $(".cvm-dl", main).onclick = () => canvasPng(ed.cv).then((b) => saveFile(b, "cover.png"));
  $(".cvm-save", main) && ($(".cvm-save", main).onclick = async (e) => {   // (2026-12-26, owner: "we donot have any save cover option")
    const d = detailsOf(main), title = $(".cvm-title", main).value.trim(), name = d.name || (title !== "Your title here" && title) || "";
    if (!name) { toast("Give the cover a name first."); $(".cvm-name", main).focus(); return; }
    const b = e.currentTarget; b.disabled = true;
    try {
      const blob = await canvasPng(ed.cv);
      const got = blob && await saveImage(name, blob, ["thumbnail"]), im = got?.image || got;
      if (im?.id && await keepDetails("images", im, d, { always: ["thumbnail", "cover"] })) toast(`“${name}” is in the library's Images`);
    } catch { /* the error is shown */ } finally { b.disabled = false; }
  });
  detailsApart(main); showTpls(main);
  charRows(); setWay("layout");
}

/** A cover made without the desk (Auto-pilot's make_cover): a template's id, its background and characters by picture id, and the title. → the saved picture. */
async function makeCover({ template, title = "", place, characters = [], name }) {
  await loadTemplates();
  const t = CVM.tpls.find((x) => x.id === template); if (!t) throw new Error("That cover template isn't there any more.");
  const pic = async (id) => { const im = imageOf(id), got = im && await loadImg("/" + im.url); if (!got) throw new Error(`The picture ${id} couldn't be read.`); return got; };
  const cv = document.createElement("canvas"), z = sizeOf(t); cv.width = z.w; cv.height = z.h;
  await draw(cv, clone(t.layout), await pic(place), await Promise.all((t.layout.chars || []).map((c, i) => characters[i] ? pic(characters[i]) : null)), title);
  const got = await saveImage(name, await canvasPng(cv), ["thumbnail"]);
  return got?.image || got;
}

ADDONS["cover-maker"] = { open: coverOpen, makeCover, page, thumbs, count, strip, renderDesign, draw, reelPics, sceneStill, stillScenes, charImage, okSize, CM_SIZES, editTemplate };
