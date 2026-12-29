// Opens one way to make a drawing or a drawn movement (the names are NSV's, board/export.js): from the menu below, or a tab of its page
function startSvg(k) {
  const open = { "mv-skeleton": svgSkeletonMoveDialog, "mv-poses": svgPoseMoveDialog, "mv-import": svgImportMoveDialog, code: svgCodeDialog,
    draw: () => drawBoard("character"), scene: () => drawBoard("scene"), scenebuild: () => drawBoard("scene", { build: true }), object: () => drawBoard("object") }[k];
  return open ? open() : characterBuilder(k === "jointed");
}
function newSvgDialog(group = "") {
  const g = NSV[group], btn = (k, ic, t, d) => `<button type="button" class="choice nsv-choice" data-nsv="${k}"><span class="nsv-ic">${ic}</span><b>${t}</b><span class="muted">${d}</span></button>`;
  modal(`<h2>${g ? `${g[0]} ${g[1]}` : "Make an SVG image"}</h2>
    <div class="choices nsv-choices">${g ? g[3].map(([k, ic, t, d]) => btn(k, ic, t, d)).join("") : Object.entries(NSV).map(([k, [ic, t, d]]) => btn(k, ic, t, d)).join("")}</div>
    <div class="row" style="margin-top:16px;justify-content:${g ? "space-between" : "flex-end"}">${g ? `<button type="button" class="ghost nsv-back">← Back</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $(".nsv-back", $("#modal-body"))?.addEventListener("click", () => newSvgDialog());
  $$("[data-nsv]", $("#modal-body")).forEach((b) => b.onclick = () => {
    const k = b.dataset.nsv;
    if (NSV[k]?.[3]) return newSvgDialog(k);   // a group: its own choices
    openWithBack(() => newSvgDialog(group), () => startSvg(k));
  });
}
// Build a character: choices on the left, the character talking on the right (the same as in a scene). jointed: its arms
// bend at the elbow and its legs at the knee (ps-forearm-*, ps-shin-*), with how bent they stand.
function characterBuilder(jointed = false) {
  const st = { tags: jointed ? "character, person, rigged, jointed" : "character, person, rigged", skin: "wheat", hair_style: "short", hair: "#1d1410", outfit: "plain", top: "#3f7fd9", extra: "#d8443c", bottom: "#4a4f63", shorts: false, shoes: "#2e2a2a", glasses: false, bindi: false, mustache: false, beard: false, loose: "",
    jointed, elbow: 10, knee: 8, held: "", held_size: 100, held_turn: "", held_data: "", held_l: "", held_l_size: 100, held_l_turn: "", held_l_data: "" };
  const col = (k, label) => `<label class="cb-col">${label}<input type="color" name="${k}" value="${st[k]}"></label>`;
  const chk = (k, label) => `<label class="check" style="margin:0"><input type="checkbox" name="${k}"> ${label}</label>`;
  modal(`<h2>${jointed ? "Build a jointed character" : "Build a simple character"}</h2>
    <div class="bk-ed cb-ed"><div>
      <label>Skin</label><div class="cb-skins">${Object.entries(CB_SKIN).map(([k, c]) => `<label class="cb-skin" style="background:${c}" data-tip="${k}"><input type="radio" name="skin" value="${k}" ${k === st.skin ? "checked" : ""}></label>`).join("")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Hair</label><select name="hair_style">${optionList(CB_HAIR, st.hair_style)}</select></div>${col("hair", "Hair colour")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Clothes</label><select name="outfit">${optionList(CB_OUTFIT, st.outfit)}</select></div>
        <div><label>Moves in the wind ${help("Leaves, a scarf or a cape as a part of its own: it stirs by itself, and Edit → Movements → Wind blows it. Long hair and a braid move too. A scarf or cape takes the trim colour.")}</label><select name="loose">${optionList(CB_LOOSE, st.loose)}</select></div>
        ${col("top", "Top")}${col("extra", "Trim, vest, drape or scarf")}${col("bottom", "Trousers")}${col("shoes", "Shoes")}</div>
      <div class="row" style="gap:12px;flex-wrap:wrap;margin-top:8px">${chk("shorts", "Shorts")}${chk("glasses", "Glasses")}${chk("bindi", "Bindi")}${chk("mustache", "Moustache")}${chk("beard", "Beard")}${chk("thick_brows", "Thick eyebrows")}</div>
      ${jointed ? `<div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end;margin-top:8px"><label class="cb-col">Elbows bent <input type="range" name="elbow" min="0" max="60" step="1" value="${st.elbow}"></label><label class="cb-col">Knees bent <input type="range" name="knee" min="0" max="40" step="1" value="${st.knee}"></label>
        ${help("How bent its elbows and knees are when it stands still. Movements turn them from there: keys steps on forearm-l/-r and shin-l/-r (a knee a quarter behind its thigh: phase 0.25).")}</div>` : ""}
      ${heldFields(st)}
    </div>
    <div><label>Talking, as in a scene</label>${previewBox("tp-mid")}<div class="muted" style="font-size:var(--size-small);margin-top:6px">It talks, blinks, nods, waves and walks. ${help(`Rigged: talks, blinks, nods, waves and walks${jointed ? "; its parts: arm, forearm, leg and shin on each side, the head, eyes and mouth" : ""}${" and what its hands hold (parts held and held-l)"}. Its face has expressions a movement can show: eyebrows (raised, angry, worried), eyes (wide, narrowed, happy, closed, looking left or right) and mouths (smile, grin, laugh, angry, shout, surprised, frown): try Laugh (face) or Angry (face) in Movements. For lip sync, add the nine mouth shapes (ps-mouth-a … ps-mouth-h, ps-mouth-x) in its SVG code: see the guide, Drawing a character that speaks. You can change it later as SVG code (its file is in your images).`)}</div></div></div>
    ${detailsBoard({ name: "", namePlaceholder: "e.g. Rohan, boy in a green t-shirt", tags: "", own: ["2d", "drawn", ...st.tags.split(", ")], about: "", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-tip="Keeps it with your pictures in the library">Save to library</button>` })}`,
  async () => {
    const o = read(), det = detailsOf(root);
    if (!det.name) { toast("Give it a name (in Details)."); $(".dt-name", root).focus(); return false; }
    if ((o.held.startsWith("img:") && !o.held_data) || (o.held_l.startsWith("img:") && !o.held_l_data)) { toast("A held picture is still loading: try again in a moment."); return false; }
    const d = await call("POST", "images/code", { name: det.name, tags: det.tags.join(", "), svg: characterSvg(o) }).catch(() => null);
    if (!d) return false;
    if (det.about) await keepDetails("images", d, { tags: [], about: det.about });
    toast(`“${d.name}” added: a rigged character (${rigSummary(d.rig || [])})`);
  }, { cls: "wide", onClose: () => $(".tp-stage", $("#modal-body"))?._stop?.() });
  const m = $("#modal"), root = $("#modal-body");
  wireTagEditors(root);
  const read = () => { const f = new FormData(root.closest("form") || undefined); const o = { ...st };
    $$("input, select", root).forEach((x) => { if (!x.name || x.classList.contains("tag-in")) return; if (x.type === "checkbox") o[x.name] = x.checked; else if (x.type === "radio") { if (x.checked) o[x.name] = x.value; } else o[x.name] = x.value.trim(); });
    o.held_data = st.held_data; o.held_l_data = st.held_l_data;
    return o; };
  // what it holds: a ready-made item turns to its own angle; one of your images is put into the drawing itself (so it
  // shows everywhere the character does)
  $$("[data-held]", root).forEach((sel) => sel.addEventListener("change", async (e) => {
    const f = e.target.name, k = e.target.value, turn = $(`[name=${f}_turn]`, root);
    turn.value = (HELD_ITEMS[k]?.[2] ?? 0) * (f === "held_l" ? -1 : 1);
    st[`${f}_data`] = "";
    if (k.startsWith("img:")) {
      const im = imageOf(k.slice(4));
      const blob = im ? await fetch(deskUrl(im.url)).then((r) => r.ok ? r.blob() : null).catch(() => null) : null;
      if (!blob) return toast("Couldn't load that picture.");
      if (blob.size > 1.5e6) { toast("That picture is too big to hold (over 1.5 MB): pick a smaller one (an SVG works best)."); e.target.value = ""; return; }
      st[`${f}_data`] = await new Promise((ok) => { const fr = new FileReader(); fr.onload = () => ok(fr.result); fr.readAsDataURL(blob); });
      if ($(`[name=${f}]`, root)?.value !== k) st[`${f}_data`] = "";
    }
    pv.refresh();
  }));
  const pv = wirePreviewBox($(".tp-pv", root), () => {
    const o = read(), svg = characterSvg(o);
    return [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg, url: "" }], text: $(".dt-name", root)?.value.trim() || "Hello!", narration: "Hello! I'm a new character, and I can talk, blink and wave." }, 5];
  });
  $(".tp-pv-play", root).click();
  root.addEventListener("input", () => pv.refresh());
  root.addEventListener("change", () => pv.refresh());
}
// The part names a rigged SVG must use (2026-12-11, owner: "make the names table like the clip one"). Read from the studio's own
// catalog (Movable aspects: name, what it moves, positions) and from the built-in actions' "Needs ps-…" text, so the table
// can't drift from the code. Returns one row per 2D part: its names, what it moves, and the actions that need it.
function rigNameRows(aspects = S.aspects || [], actions = (S.movements || []).filter((m) => m.action)) {
  const needs = actions.map((m) => ({ name: m.name, clause: (String(m.description || "").match(/Needs (.*?)\.(?:\s|$)/) || [])[1] || "" }))
    .map((n) => ({ ...n, parts: [...n.clause.matchAll(/ps-([a-z0-9-]+)/g)].map((x) => x[1]) }));
  return aspects.filter((a) => (a.type || "rigged-2d") === "rigged-2d").map((a) => {
    // a position's layer: the one its note names ("the layer ps-eyes"), else ps-<part>-<position>; a part with no positions is ps-<part>
    const names = a.positions?.length ? a.positions.map((p) => (String(p.note || "").match(/layer (ps-[a-z0-9-]+)/) || [])[1] || `ps-${a.id}-${p.id}`) : [`ps-${a.id}`];
    // what each name is called on screen: the part, and its position where it has one (Mouth · Open)
    const labels = a.positions?.length ? a.positions.map((p) => `${a.name || a.id} · ${p.name || p.id}`) : [a.name || a.id];
    return { id: a.id, names, labels, what: a.description || a.name || a.id,
      needed: needs.filter((n) => n.parts.some((p) => names.includes(`ps-${p}`))).map((n) => `${n.name}: ${n.clause}`) };
  });
}
// The rig dropdown's parts (2026-12-11, owner: read from the catalog, sharing rigNameRows): [{part, label}] for each name a
// layer can have. The 8 parts the dropdown always had come first, in their order; the rest follow in catalog order. If the
// catalog can't be read, the 8 are used as they were.
const RIG_PARTS_FIRST = ["head", "eyes", "mouth-closed", "mouth-open", "arm-l", "arm-r", "leg-l", "leg-r"];
const RIG_PARTS_FALLBACK = [["head", "Head (nods; turns at its bottom)"], ["eyes", "Eyes (blink)"], ["mouth-closed", "Mouth, closed"], ["mouth-open", "Mouth, open (shown while talking)"],
  ["arm-l", "Arm on the left (waves; turns at its top)"], ["arm-r", "Arm on the right"], ["leg-l", "Leg on the left (walks)"], ["leg-r", "Leg on the right"]];
function rigPartList(aspects = S.aspects || []) {
  let all = [];
  try {
    all = rigNameRows(aspects).flatMap((r) => r.names.map((n, i) => ({ part: n.replace(/^ps-/, ""), label: r.labels[i] || n })));
  } catch { all = []; }
  const seen = new Set(), list = all.filter((x) => (seen.has(x.part) ? false : seen.add(x.part)));
  if (!list.length) return RIG_PARTS_FALLBACK.map(([part, label]) => ({ part, label }));
  const first = RIG_PARTS_FIRST.map((p) => list.find((x) => x.part === p)).filter(Boolean);
  return [...first, ...list.filter((x) => !RIG_PARTS_FIRST.includes(x.part))];
}
function rigNamesTable() {
  const rows = rigNameRows();
  return `<div class="rig-names"><div class="muted" style="font-size:var(--size-small);margin:4px 0">The names a rigged SVG's layers must use (give a layer its name as its id, e.g. <code>ps-head</code>). A part marked <b>needed</b> is what a built-in action plays with; the others are optional and only add movement.</div>
    <table class="rig-names-table"><tr><th>Name it must be</th><th>What it moves</th><th>Needed for</th></tr>
    ${rows.map((r) => `<tr><td>${r.names.map((n) => `<code>${esc(n)}</code>`).join(" ")}</td><td>${esc(r.what)}</td><td>${r.needed.length ? esc(r.needed.join("; ")) : '<span class="muted">optional</span>'}</td></tr>`).join("")}</table></div>`;
}
// ＋ SVG code: paste a drawing made in code (or a rigged character); it's cleaned of anything that could run.
function svgCodeDialog() {
  let layers = [];   // the pasted SVG's layers (ids and groups), for the rig step
  modal(`<h2>Add SVG code ${help("A drawing as code: from a design app (Export → SVG), written by an AI agent, or by hand. Scripts and outside links are taken out.")}</h2>
    <div class="sg-two sg-svg"><div>
      <div class="sg-codehead"><h3 class="sg-h">The code <span class="muted">paste it, or open a file</span></h3><span class="row" style="gap:6px"><label class="ghost-btn sg-open" data-tip="Open an .svg file from your Mac">Open an SVG file<input type="file" class="sg-file" accept=".svg,image/svg+xml" hidden></label><button type="button" class="ghost small sg-clear">Clear</button></span></div>
      <textarea name="svg" class="sg-code" rows="16" spellcheck="false" aria-label="SVG code" placeholder="<svg viewBox=&quot;0 0 200 400&quot; …>…</svg>"></textarea></div>
      <div class="sg-side"><h3 class="sg-h" style="margin:0">Looks like</h3><div class="svg-pv"><span class="muted">Your picture shows here</span></div><div class="muted svg-rig" style="font-size:var(--size-small)"></div></div></div>
    <details class="clip-prompt rig-box"><summary>Make it move <span class="ep-hint rig-state">paste a character first</span></summary>
      <div class="muted" style="font-size:var(--size-small);margin:4px 0">A rigged character talks, blinks, nods, waves and walks in scenes. Point each part at the layer (group) of your drawing that is that part; leave the rest on “—”. Layers already named <code>ps-head</code>, <code>ps-eyes</code>… are found by themselves.</div>
      ${rigNamesTable()}
      <div class="ss-grid rig-parts"></div></details>
    ${detailsBoard({ name: "", namePlaceholder: "e.g. Meera, girl in a yellow kurta", tags: userTag(TAGF.img, IMG_AUTO), own: ["2d", "drawn"], about: "", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button value="save" data-tip="Keeps it with your pictures in the library">Save to library</button>` })}`,
  async (fd) => {
    let code = String(fd.get("svg") || "");
    const det = detailsOf($("#modal-body"));
    if (!code.trim()) { toast("Paste the SVG code first."); return false; }
    if (!det.name) { toast("Give the picture a name (in Details)."); $("#modal-body .dt-name").focus(); return false; }
    const chosen = $$("[data-rig]", $("#modal-body")).filter((x) => x.value);
    if (chosen.length) {   // name the chosen layers ps-<part> (the open mouth hidden until it talks)
      const { doc } = svgLayers(code);
      if (doc) {
        chosen.forEach((sel) => { const part = sel.dataset.rig; doc.querySelectorAll(`[id="ps-${part}"]`).forEach((o) => o.removeAttribute("id")); });
        chosen.forEach((sel) => { const el = doc.querySelector(`[data-layer="${sel.value}"]`); if (!el) return; el.id = `ps-${sel.dataset.rig}`;
          if (sel.dataset.rig === "mouth-open" && !/opacity\s*:\s*0/.test(el.getAttribute("style") || "")) el.setAttribute("style", `${el.getAttribute("style") || ""};opacity:0`); });
        doc.querySelectorAll("[data-layer]").forEach((el) => el.removeAttribute("data-layer"));
        code = new XMLSerializer().serializeToString(doc.documentElement);
      }
    }
    const d = await call("POST", "images/code", { name: det.name, tags: det.tags.join(", "), svg: code }).catch(() => null);
    if (!d) return false;
    if (det.about) await keepDetails("images", d, { tags: [], about: det.about });
    toast(d.rig ? `“${d.name}” added: a rigged character (${rigSummary(d.rig)})` : `“${d.name}” added to SVG and code images`);
  }, { cls: "wide xwide" });
  const root = $("#modal-body"), ta = $("[name=svg]", root);
  wireTagEditors(root);
  const showRig = () => {
    const found = new Set($$("[data-rig]", root).filter((x) => x.value).map((x) => x.dataset.rig));
    $(".svg-rig", root).textContent = found.size ? `🦴 Rigged character: ${rigSummary([...found])}` : "";
    $(".rig-state", root).textContent = !layers.length ? "paste a character first" : found.size ? `${found.size} of 8 parts` : `${layers.length} layers found`;
  };
  ta.addEventListener("input", () => {   // shown as a picture (an <img> never runs anything inside it)
    const code = ta.value.trim(), ok = /^<svg[\s>][\s\S]*<\/svg>$/i.test(code.replace(/^<\?xml[\s\S]*?\?>\s*/i, ""));
    $(".svg-pv", root).innerHTML = ok ? `<img alt="" src="data:image/svg+xml;charset=utf-8,${encodeURIComponent(code)}">` : `<span class="muted">${code ? "That doesn't look like SVG code yet (it starts with <svg and ends with </svg>)." : "Your picture shows here"}</span>`;
    layers = ok ? svgLayers(code).layers : [];
    $(".rig-parts", root).innerHTML = layers.length ? rigPartList().map(({ part, label }) => `<label>${esc(label)}</label><select data-rig="${part}"><option value="">—</option>${layers.map((l) => `<option value="${l.key}" ${l.part === part ? "selected" : ""}>${esc(l.label)}</option>`).join("")}</select>`).join("")
      : `<span class="muted" style="font-size:var(--size-small)">${ok ? "This drawing has no named layers or groups to move." : ""}</span>`;
    showRig();
  });
  root.addEventListener("change", (e) => { if (e.target.matches("[data-rig]")) showRig(); });
  const put = (code, name = "") => { ta.value = code; ta.dispatchEvent(new Event("input", { bubbles: true })); const n = $(".dt-name", root); if (name && !n.value.trim()) n.value = name; };
  const take = async (f) => put(await f.text(), f.name.replace(/\.svg$/i, "").replace(/[-_]+/g, " ").slice(0, 80));
  onFiles($(".sg-file", root), ([f]) => { if (f) take(f); });
  sgDrop(ta, take);
  $(".sg-clear", root).onclick = () => { put(""); ta.focus(); };
}

