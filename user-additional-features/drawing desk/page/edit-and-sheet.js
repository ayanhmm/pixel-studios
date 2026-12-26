// ---- Edit → Drawing desk (2026-12-01): an SVG of yours (Library → Images) opened on the drawing desk to change it, its
// parts on their layers (a character's joints kept); Save changes replaces its drawing and keeps the one before (Undo).
// A character can be given the face's expressions (eyebrows, eyes, mouths) in one go.
const FACE_DONE = (x) => ["brows-rest", "brows", "eyes-happy", "mouth-laugh"].some((p) => (x.rig || []).includes(p));
// On the default variant's card (✎ Edit → Variants), beside 🎨: expressions for a character that has none, and undo.
// (2026-12-03: the separate Drawing desk tab went; Variants opens every version, the picture itself included, on the desk.)
function deskTools(x) {
  const ch = deskModeOf(x) === "character";
  return `${ch && !FACE_DONE(x) ? `<button type="button" class="ghost small dk-face" data-tip="＋ Add expressions: eyebrows, eyes and mouths, so its face can change in scenes">🙂</button>` : ""}
    ${ch && (x.rig || []).includes("head") ? `<button type="button" class="ghost small dk-sheet" data-tip="Character sheet: its Happy, Sad and Angry faces (its own movable face parts) and a Side view variant, in one go, so the cast looks the same in every video">🎭 Sheet</button>` : ""}
    ${x.edited?.previous ? `<button type="button" class="ghost small dk-undo" data-tip="Put back the drawing from before the last change (${esc(fmtDate(x.edited.at))})">↶</button>` : ""}`;
}
function wireDeskPanel(pane, x, again) {
  $(".dk-sheet", pane)?.addEventListener("click", async (e) => {
    e.target.disabled = true;
    const done = await characterSheet(x).catch((err) => { toast(String(err?.message || err)); return null; });
    if (!done) { e.target.disabled = false; return; }
    if (done === "") return;   // the sheet is open
  });
  $(".dk-undo", pane)?.addEventListener("click", async (e) => {
    if (!confirm(`Put back “${x.name}” as it was before its last change?`)) return;
    e.target.disabled = true;
    const d = await call("POST", `images/${x.id}/svg`, { undo: true }).catch(() => null);
    if (d) { await refresh(true); toast(`“${x.name}”: the drawing before is back`); MODAL.dirty = false; $("#modal").close(); } else e.target.disabled = false;
  });
  $(".dk-face", pane)?.addEventListener("click", async (e) => { e.target.disabled = true; if (!(await addExpressions(x))) e.target.disabled = false; });
}
// Its face's expressions added: drawn by the studio when the face is where a built character's is (the house head:
// eyes at 83 and 117, the mouth at 100, 121 of 200 × 400), its old eyebrows taken over as the rest; otherwise the
// drawing desk opens on Expressions, to place the sets on its own face.
async function addExpressions(x, quiet) {
  const text = await fetch(deskUrl(x.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
  const doc = new DOMParser().parseFromString(text, "image/svg+xml"), svg = doc.documentElement;
  const head = svg?.querySelector('[id="ps-head"]'), eyes = svg?.querySelector('[id="ps-eyes"]'), mouth = svg?.querySelector('[id="ps-mouth-closed"]');
  const house = svg && /^\s*0[\s,]+0[\s,]+200[\s,]+400\s*$/.test(svg.getAttribute("viewBox") || "") && head && eyes && mouth
    && [...eyes.querySelectorAll("ellipse, circle")].some((e) => Math.abs(Number(e.getAttribute("cx")) - 83) < 4 && Math.abs(Number(e.getAttribute("cy")) - 95) < 5)
    && /^M\s*8\d/.test(mouth.getAttribute("d") || mouth.querySelector("path")?.getAttribute("d") || "");
  if (!house) {
    if (quiet) return false;
    toast("Its face is drawn its own way: place the Expressions sets on it on the drawing desk (they're added as their own layers).");
    MODAL.dirty = false; $("#modal").close();
    setTimeout(() => { drawBoard(deskModeOf(x), { edit: x }); setTimeout(() => { const sel = $(".dc-cats"), o = sel && [...sel.options].find((c) => c.textContent === "Expressions"); if (o) { sel.value = o.value; sel.dispatchEvent(new Event("change")); } }, 300); }, 0);
    return true;
  }
  const ink = eyes.querySelector("ellipse, circle")?.getAttribute("fill") || "#2b1d14";
  const brow = [...head.children].find((e) => e.nodeName === "path" && /^M\s*74 80 Q83 75 92 80/.test(e.getAttribute("d") || ""));   // a built character's eyebrows
  const o = { ink, brow: brow?.getAttribute("stroke") || ink };
  const add = (where, html) => where.insertAdjacentHTML("afterend", html);
  const frag = (html) => new DOMParser().parseFromString(`<svg xmlns="http://www.w3.org/2000/svg">${html}</svg>`, "image/svg+xml").documentElement.innerHTML;
  if (brow) { add(brow, frag(faceLayers(o, "brows"))); brow.remove(); } else add(eyes, frag(faceLayers(o, "brows")));
  add(eyes, frag(faceLayers(o, "eyes")));
  add(svg.querySelector('[id="ps-mouth-open"]') || mouth, frag(faceLayers(o, "mouth")));
  const d = await call("POST", `images/${x.id}/svg`, { svg: new XMLSerializer().serializeToString(svg) }).catch(() => null);
  if (!d) return false;
  await refresh(true);
  if (quiet) return true;
  toast(`“${x.name}” has expressions now: eyebrows, eyes and mouths (the drawing before is kept: Undo)`);
  MODAL.dirty = false; $("#modal").close();
  return true;
}

// ---- Character sheet (2026-12-09, owner: "one click makes a character's expression and pose sheet as variants (happy, sad,
// angry, side view), so a cast stays consistent across videos"). Then (owner): "expressions as movable parts, only side view
// as variant": the looks are the character's own face layers (no copies; scenes show them with the face movements), and
// only the Side view (a different drawing) is a variant, made for the house rig.
const SHEET = [
  ["Happy", { brows: "raised", eyes: "happy", mouth: "smile" }, "Happy: eyes closed in a smile, brows up, a smile (Smile)."],
  ["Sad", { brows: "worried", eyes: "open", mouth: "frown" }, "Sad: brows pinched, a frown."],
  ["Angry", { brows: "angry", eyes: "narrow", mouth: "angry" }, "Angry: brows down, eyes narrowed, teeth gritted."],
];
const SHEET_VIEW = ["Side view", "Side view: turned to face the right (drawn narrower; the player mirrors it to face left)."];
// the face of a parsed drawing set to one position of each part (a part it hasn't got is left as it is)
function setFace(svg, look) {
  const el = (id) => svg.querySelector(`[id="${id}"]`), show = (n, on) => { if (n) n.style.opacity = on ? "1" : "0"; };
  const part = (name, rest, def) => {   // rest: the position drawn as the default layer (ps-eyes, ps-mouth-closed…)
    const pos = look[name], all = [...svg.querySelectorAll(`[id^="ps-${name}-"]`)].filter((n) => /^ps-[a-z]+-[a-z0-9]+$/.test(n.id));
    const pick = pos && pos !== rest ? el(`ps-${name}-${pos}`) : null;
    if (pos && pos !== rest && !pick) return false;
    all.forEach((n) => show(n, n === pick));
    if (def) show(def, !pick);
    return true;
  };
  const open = el("ps-mouth-open");
  part("brows", "rest", null); part("eyes", "open", el("ps-eyes")); part("mouth", "closed", el("ps-mouth-closed"));
  show(open, false);
}
// The side view of a house-rig character: the body, arms and legs narrowed, the head a little, the face turned right
function sideView(svg) {
  const NS = "http://www.w3.org/2000/svg", squeeze = (k, cx = 100) => `translate(${cx} 0) scale(${k} 1) translate(${-cx} 0)`;
  const wrap = (el, tf) => { const g = svg.ownerDocument.createElementNS(NS, "g"); g.setAttribute("transform", tf); while (el.firstChild) g.append(el.firstChild); el.append(g); return g; };
  const pivot = (el, k) => { const [px, py] = (el.getAttribute("data-pivot") || "").split(/[\s,]+/).map(Number); if (Number.isFinite(px) && Number.isFinite(py)) el.setAttribute("data-pivot", `${100 + (px - 100) * k} ${py}`); };
  for (const n of [...svg.children]) {
    if (n.id === "ps-head") continue;
    if (/^ps-(arm|leg|forearm|shin|held)/.test(n.id)) { wrap(n, squeeze(0.5)); pivot(n, 0.5); }
    else if (/^(rect|path|circle|ellipse|g)$/.test(n.nodeName) && !n.id) n.setAttribute("transform", squeeze(0.58));
  }
  svg.querySelectorAll('[id^="ps-arm-"],[id^="ps-leg-"]').forEach((n) => { if (n.parentNode !== svg) { wrap(n, squeeze(0.5)); pivot(n, 0.5); } });
  const head = svg.querySelector('[id="ps-head"]');
  if (!head) return;
  const face = ["ps-eyes", "ps-mouth-closed", "ps-mouth-open"], isFace = (n) => face.includes(n.id) || /^ps-(brows|eyes|mouth)-/.test(n.id) || (n.nodeName === "path" && /stroke/.test(n.outerHTML) && !n.hasAttribute("id")) || (n.nodeName === "circle" && /opacity/.test(n.outerHTML));
  const kids = [...head.children], skull = kids.filter((n) => !isFace(n)), feat = kids.filter(isFace);
  const sk = svg.ownerDocument.createElementNS(NS, "g");
  sk.setAttribute("transform", squeeze(0.86)); skull.forEach((n) => sk.append(n)); head.prepend(sk);
  const ft = svg.ownerDocument.createElementNS(NS, "g");
  ft.setAttribute("transform", `translate(22 0) ${squeeze(0.62)}`); feat.forEach((n) => ft.append(n)); head.append(ft);
}
// The sheet for a character: its face's expressions added when it has none (the layers, no copies), the Side view made as
// a variant when it hasn't one, then the sheet shown: each look drawn from the one drawing, and the side view.
async function characterSheet(x) {
  let notes = [];
  if (!FACE_DONE(x)) {
    if (!(await addExpressions(x, true))) throw new Error("Its face is drawn its own way: place the Expressions sets on it on the drawing desk first, then open the sheet.");
    await refresh(true);
    x = mediaOf("images", x.id) || x;
    notes.push("its expressions were added");
  }
  const text = await fetch(deskUrl(x.url), { cache: "reload" }).then((r) => r.ok ? r.text() : "").catch(() => "");
  if (!text) throw new Error("Its drawing couldn't be read.");
  const doc = () => new DOMParser().parseFromString(text, "image/svg+xml").documentElement;
  const house = (svg) => /^\s*0[\s,]+0[\s,]+200[\s,]+400\s*$/.test(svg.getAttribute("viewBox") || "") && !!svg.querySelector('[id="ps-head"]');
  let side = (x.variants || []).find((v) => String(v.name).toLowerCase() === SHEET_VIEW[0].toLowerCase());
  if (!side && house(doc())) {
    if ((x.variants || []).length >= 11) throw new Error("There is no room for its Side view (at most 12 variants a picture): delete one first.");
    const svg = doc(); sideView(svg);
    await call("POST", `images/${x.id}/variants`, { name: SHEET_VIEW[0], svg: new XMLSerializer().serializeToString(svg), description: SHEET_VIEW[1], tags: ["character sheet"] });
    await refresh(true);
    x = mediaOf("images", x.id) || x;
    side = (x.variants || []).find((v) => v.name === SHEET_VIEW[0]);
    notes.push("its Side view was added as a variant");
  }
  const still = (look) => { const svg = doc(); if (look) setFace(svg, look); return "data:image/svg+xml;charset=utf-8," + encodeURIComponent(new XMLSerializer().serializeToString(svg)); };
  const tile = (name, src, tip) => `<div class="vr-card" data-tip="${esc(tip)}"><div class="vr-pic"><img src="${esc(src)}" alt="" style="max-height:200px"></div><b style="font-size:var(--size-note)">${esc(name)}</b></div>`;
  modal(`<h2>🎭 ${esc(x.name)}: character sheet</h2>
    <div class="vr-grid" data-nodirty>${tile("As drawn", still(null), "Its default face")}${SHEET.map(([n, look, d]) => tile(n, still(look), d)).join("")}${side ? tile(SHEET_VIEW[0], deskUrl(side.url), SHEET_VIEW[1]) : ""}</div>
    <div class="muted" style="font-size:var(--size-note);margin:10px 0">${notes.length ? `Done: ${esc(notes.join("; "))}. ` : ""}The expressions are parts of this one drawing, so they stay in step when you change it: show one in a scene with a face movement (Happy → Smile, Sad → Worried, Angry → Angry (face)) or as a cast action. ${side ? "The Side view is a variant (a different drawing): a card or scene can pick it, and a coin turn shows it." : "No Side view: its drawing isn't the studio's own body shape, so draw one as a variant called “Side view” on the desk."}</div>
    <div class="row" style="justify-content:flex-end"><button value="cancel" class="small">Close</button></div>`, () => true, { cls: "wide", nodirty: true });
  return "";
}

// (2026-12-25, owner) The Drawing desk tab: the drawing opened there last, else the one changed last, else an empty desk
const deskMine = () => (S.images || []).filter((x) => deskable(x) && !x.hidden).sort((a, b) => String(b.updated || b.created || "").localeCompare(String(a.updated || a.created || "")));
function deskOpen(x) { prefs.drawingDesk = x.id; savePrefs(); return drawBoard(deskModeOf(x), { edit: x }); }
function deskLast() { const xs = deskMine(), x = xs.find((d) => d.id === prefs.drawingDesk) || xs[0]; return x ? deskOpen(x) : drawBoard("character"); }

// Its own page (/addon/drawing-desk; on its own with ?alone=1): start a drawing, and your drawings to open on the desk
function deskPage(main) {
  const mine = deskMine();
  // (2026-12-19, owner) your drawings as cards like the Catalog's: search, Show (characters, objects, scenes), Sort, Contents
  const KINDS = { character: "Characters", object: "Objects", scene: "Scenes" };
  const card = (x) => `<div class="ws-card vr-card" data-dk="${esc(x.id)}"><div class="vr-pic ws-pic" data-ct="preview"><img src="${esc(deskUrl(x.url))}" alt="" loading="lazy"></div><b class="ws-name" data-tip="${esc(x.name)}">${esc(x.name)}</b>
        <div class="muted ws-sub" data-ct="details">${esc(KINDS[deskModeOf(x)].replace(/s$/, ""))}${(x.rig || []).length ? ` · ${x.rig.length} moving part${x.rig.length === 1 ? "" : "s"}` : ""}${(x.warnings || []).length ? ` · ⚠ ${x.warnings.length}` : ""}</div>
        <div class="row ws-acts" style="gap:4px" data-ct="actions"><button type="button" class="small dkp-open">🎨 Open</button><a class="ghost-btn small" href="${esc(deskUrl(x.url))}" download="${esc(x.name)}.svg">⬇ SVG</a></div>${ctWhen(x)}</div>`;
  const list = workshopCards("drawing-desk", mine, { card, fields: [["preview", "Picture"], ["details", "Kind, moving parts and warnings"], ["actions", "Buttons (open, download)"]],
    filters: { all: ["All", () => true], ...Object.fromEntries(Object.entries(KINDS).map(([k, label]) => [k, [label, (x) => deskModeOf(x) === k]])) },
    textOf: (x) => [x.name, x.description, ...(x.tags || [])].filter(Boolean).join(" "), empty: "No drawings yet: build one from a skeleton, or draw one from scratch.", placeholder: "Search your drawings…" });
  main.innerHTML = `<div class="card"><div class="row between"><h2 style="margin:0">🎨 Drawing desk</h2><span class="row" style="gap:6px"><button type="button" class="dkp-new">＋ Make an SVG…</button></span></div>
      <div class="muted" style="font-size:var(--size-note);margin-top:6px">Draw characters with moving parts (or build them from a skeleton), objects and scenes, layer by layer. Your drawings are kept in ${document.documentElement.classList.contains("alone") ? "this folder's user-data/ (open them here, ⬇ to save one as a file)" : "Library → Images"}.</div></div>
    <div class="card">${list.html}</div>`;
  list.wire();
  $(".dkp-new", main).onclick = () => newSvgDialog();
  main.querySelectorAll(".dkp-open").forEach((b) => b.onclick = () => { const x = imageOf(b.closest("[data-dk]").dataset.dk); if (x) deskOpen(x); });
}

// What the studio's page calls (2026-12-03)
ADDONS["drawing-desk"] = { drawBoard, newSvgDialog, deskTools, wireDeskPanel, faceLayers, page: deskPage, start: startSvg, desk: deskLast };
