// ------------------------------------------------------------ 🔊 Sound effects from recipes (2026-12-09, asked by the owner)
// A sound effect is a short list of layers (a tone or noise, its pitch and glide, its shape, a filter, an echo, a repeat),
// plain settings the studio checks and renders on this Mac: nothing anyone writes here is ever run as code. GET/POST voice-studio/sfx/…
// Redesigned 2026-12-25 (owner: its UI "can be improved very much"), easiest first: press a ready sound to hear it, change the whole of
// it with four sliders or ask for a variation, and only then its layers (drawn over time) and the picked layer's settings (sound-layers.js).
const SX = { cat: null };
async function sxLoad() {
  if (!SX.cat) SX.cat = await fetch("/api/voice-studio/sfx/starters").then((r) => r.json()).catch(() => null);
  return SX.cat;
}
const SX_WHOLE = [{ k: "pitch", label: "Pitch", lo: -12, hi: 12, step: 1, unit: "steps", scale: "lin", def: 0, ends: ["deeper", "higher"] }, { k: "tail", label: "Tail", lo: 0.25, hi: 4, step: 0.05, unit: "×", scale: "log", def: 1, ends: ["shorter", "longer"], tip: "How long every layer takes to die away" },
  { k: "reverb", label: "Room", lo: 0, hi: 60, step: 1, unit: "%", scale: "lin", def: 0, ends: ["dry", "large hall"] }, { k: "length", label: "Length", lo: 0.1, hi: 10, step: 0.1, unit: "s", scale: "cube", def: 2 }];
const sxClamp = (v, lo, hi) => Number(Math.max(lo, Math.min(hi, v)).toFixed(3));
// Every layer's pitches (and where its filter cuts) times what up(kind) gives, and its dying away times what tail() gives
const sxTurn = (layers, up, tail) => layers.map((x) => {
  const l = structuredClone(x), turn = (o, hi, by) => { for (const k of ["freq", "freq_end"]) if (o[k]) o[k] = sxClamp(o[k] * by, 20, hi); };
  if (!sxNoise(l)) turn(l, 12000, up("tone"));
  if (l.filter) turn(l.filter, 16000, up("filter"));
  l.decay = sxClamp((l.decay ?? 0.3) * tail(), 0.01, 10);
  return l;
});
async function soundMaker(opts = {}) {
  const cat = await sxLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const st = structuredClone(opts.start || cat.starters[0].recipe);
  if (!opts.start) st.seed = Math.floor(Math.random() * 1e9);
  let base = structuredClone(st), whole = { pitch: 0, tail: 1 }, sel = 0, last = JSON.stringify(st), made = "", asked = 0, timer = 0;
  const undo = [];
  modal(`<h2>${opts.title ? `Sound effect ${esc(opts.title)}` : "Make a sound effect"} ${help("A sound is made of up to 8 layers: tones and noises, each with its own pitch, shape, tone and echo. Start from a ready one and change it. It is made on this Mac by the studio's own code: the same settings always give the same sound.")}</h2>
    <h3 class="sd-h">Start from a ready sound</h3>
    <div class="sx-starts" data-nodirty>${cat.starters.map((x) => `<button type="button" class="sx-start" data-s="${esc(x.id)}" aria-pressed="false" data-tip="${esc(x.about)}">${sxPicture(x.recipe)}<b>${esc(x.name)}</b></button>`).join("")}</div>
    <div class="sd-card" data-nodirty>${sdPlayerHtml("sx-hear")}
      <div class="sx-tools"><button type="button" class="ghost small sx-vary" data-tip="The same kind of sound, a little different each time">Try a variation</button><button type="button" class="ghost small sx-undo" disabled>${lineIcon("undo", 16)} Undo</button>
        <label class="check"><input type="checkbox" class="sx-auto" ${prefs.soundAuto === false ? "" : "checked"}> Play after each change</label><span class="muted sx-state" role="status"></span></div></div>
    <div class="sd-card sx-whole"></div>
    <div class="sd-card"><div class="row between" style="flex-wrap:wrap;gap:8px"><h3 class="sd-h" style="margin:0">Layers</h3><div class="row" style="gap:6px;flex-wrap:wrap;align-items:center"><span class="muted" style="font-size:var(--size-small)">Add</span>${["sine", "square", "noise-white", "noise-brown"].map((k) => `<button type="button" class="ghost small sx-add" data-add="${k}">＋ ${SX_SOURCES[k][0]}</button>`).join("")}</div></div>
      <div class="sx-layers"></div><div class="sx-times" aria-hidden="true"></div><div class="sx-panel"></div></div>
    ${detailsBoard({ name: opts.name || "", nameCls: "sx-name", namePlaceholder: "Name this sound", tags: "", buttons: `<button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="sx-save" data-save data-tip="Keeps it with your audios in the library: any video can use it, as music, a voice or a sound effect">Save to library</button>` })}`, () => true, { cls: "wide xwide" });
  const root = $("#modal-body"), q = (c) => root.querySelector(c), say = (t) => { q(".sx-state").textContent = t; }; wireTagEditors(root); sdEnter(root);
  // ---- hearing it: the studio makes the sound, unless this very one is already made
  async function hear(play = true) {
    const now = JSON.stringify(st), n = ++asked; clearTimeout(timer);
    if (!root.isConnected) return;
    if (made === now) { say(""); if (play) { player.au.currentTime = 0; player.au.play().catch(() => {}); } return; }
    say("Making it…");
    const r = await fetch("/api/voice-studio/sfx/render", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ recipe: st }) }).catch(() => null), d = await r?.json().catch(() => null);
    if (n !== asked || !root.isConnected || !$("#modal").open) return;   // changed again meanwhile (that one is on its way), or closed
    if (!r?.ok || !d) { say(d?.error || "It couldn't be made."); return; }
    made = now; say(""); player.load(`/${d.url}?t=${Date.now()}`, d.duration, play);
  }
  const player = sdPlayer(root, () => { if (made === JSON.stringify(st)) return true; hear(); return false; });
  const lit = (id) => $$(".sx-start", root).forEach((b) => { b.classList.toggle("on", b.dataset.s === id); b.setAttribute("aria-pressed", String(b.dataset.s === id)); });
  const again = () => { clearTimeout(timer); if (q(".sx-auto").checked) timer = setTimeout(hear, 250); else say("Changed: press play to hear it"); };
  // ---- after a change: kept for Undo, and heard when "Play after each change" is on
  const changed = () => {
    const now = JSON.stringify(st); if (now === last) return;
    undo.push(last); if (undo.length > 60) undo.shift(); last = now; q(".sx-undo").disabled = false; MODAL.dirty = true; again();
  };
  const rebase = () => { base = structuredClone(st); whole = { pitch: 0, tail: 1 }; wholePanel(); };   // a layer changed by hand: Pitch and Tail start again from it
  const wholePanel = () => {
    sdRedraw(q(".sx-whole"), `<h3 class="sd-h">The whole sound</h3><div class="sx-four">${SX_WHOLE.map((f) => sdSlider(f, f.k in whole ? whole[f.k] : st[f.k])).join("")}</div>`);
    sdSliders(q(".sx-whole"), SX_WHOLE, (f, v, done) => {
      if (f.k in whole) { whole[f.k] = v; st.layers = sxTurn(base.layers, () => Math.pow(2, whole.pitch / 12), () => whole.tail); } else st[f.k] = base[f.k] = v;
      if (done && f.k === "length") for (const l of [...st.layers, ...base.layers]) if (l.start > v) l.start = v;   // a layer can't start after the end
      rows(); if (done) { panel(); changed(); }
    });
  };
  const rows = () => {
    sdRedraw(q(".sx-layers"), st.layers.map((l, i) => sxLayerRow(l, i, st, i === sel)).join(""));
    q(".sx-times").innerHTML = [0, 0.25, 0.5, 0.75, 1].map((x) => `<span>${Number((x * st.length).toFixed(2))} s</span>`).join("");
    $$(".sx-add", root).forEach((b) => { b.disabled = st.layers.length >= 8; });
  };
  const panel = () => {
    const l = st.layers[sel]; sdRedraw(q(".sx-panel"), sxPanelHtml(l, sel)); q(".sx-panel").style.setProperty("--c", SX_SOURCES[l.source][1]);
    $$("[data-part]", q(".sx-panel")).forEach((box) => sdSliders(box, SX_KEYS[box.dataset.part], (f, v, done) => {
      const at = f.g ? l[f.g] : l; if (f.k === "start") v = Math.min(v, st.length);
      if (v === undefined) delete at[f.k]; else at[f.k] = v;
      rows(); if (done) { rebase(); if (f.k === "wobble_depth" || f.k === "start") panel(); changed(); }
    }));
  };
  const put = (r) => { for (const k of Object.keys(st)) delete st[k]; Object.assign(st, structuredClone(r)); sel = Math.min(sel, st.layers.length - 1); rebase(); rows(); panel(); };
  const edit = () => { rebase(); rows(); panel(); changed(); };
  q(".sx-starts").onclick = (e) => {
    const x = cat.starters.find((o) => o.id === e.target.closest(".sx-start")?.dataset.s); if (!x) return;
    const dirty = MODAL.dirty; sel = 0; put({ ...x.recipe, seed: st.seed }); lit(x.id); changed(); MODAL.dirty = dirty && undo.length > 0; hear();
    const nm = q(".sx-name"); if (!nm.value || nm.dataset.auto === "1") { nm.value = x.name; nm.dataset.auto = "1"; }
  };
  q(".sx-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sx-auto").onchange = (e) => { prefs.soundAuto = e.target.checked; savePrefs(); };
  q(".sx-undo").onclick = () => { if (!undo.length) return; put(JSON.parse(undo.pop())); last = JSON.stringify(st); q(".sx-undo").disabled = !undo.length; lit(""); again(); };
  q(".sx-vary").onclick = () => {
    const near = (much) => Math.pow(2, (Math.random() - 0.5) * much), all = near(0.7);   // the tones move together, so they stay in tune
    st.seed = Math.floor(Math.random() * 1e9); st.layers = sxTurn(st.layers, (kind) => kind === "tone" ? all * near(0.08) : near(0.8), () => near(0.7));
    edit(); hear();
  };
  $$(".sx-add", root).forEach((b) => b.onclick = () => {
    const src = b.dataset.add; st.layers.push({ source: src, ...(src.startsWith("noise") ? { filter: { type: "low", freq: src === "noise-brown" ? 400 : 5000, q: 0.8 } } : { freq: 440 }), decay: 0.3, gain: 60 });
    sel = st.layers.length - 1; edit();
  });
  q(".sx-layers").onclick = (e) => {
    const t = e.target.closest("button"), i = Number(e.target.closest(".sx-layer")?.dataset.i); if (!t) return;
    if (t.matches(".sx-del")) { st.layers.splice(i, 1); if (sel >= i && sel) sel--; return edit(); }
    if (t.matches(".sx-copy")) { st.layers.splice(i + 1, 0, structuredClone(st.layers[i])); sel = i + 1; return edit(); }
    sel = i; rows(); panel();
  };
  q(".sx-layers").onpointerdown = (e) => {   // a layer's shape dragged along: when it starts
    const track = e.target.closest(".sx-track"); if (!track) return;
    const i = Number(track.closest(".sx-layer").dataset.i), l = st.layers[i], w = track.getBoundingClientRect().width, was = l.start || 0, host = q(".sx-layers");
    e.preventDefault(); host.setPointerCapture?.(e.pointerId); if (i !== sel) { sel = i; rows(); panel(); }
    host.onpointermove = (m) => { l.start = sxClamp(Math.round((was + (m.clientX - e.clientX) / w * st.length) * 100) / 100, 0, Math.max(0, st.length - 0.05)); rows(); };
    host.onpointerup = host.onpointercancel = () => { host.onpointermove = host.onpointerup = host.onpointercancel = null; if ((l.start || 0) !== was) edit(); };
  };
  q(".sx-panel").onclick = (e) => {
    const l = st.layers[sel], b = e.target.closest("[data-src], [data-filter]"); if (!b) return;
    if (b.dataset.src) { l.source = b.dataset.src; if (!sxNoise(l)) l.freq ??= 440; } else if (b.dataset.filter) l.filter = { ...(l.filter || SX_DEF.filter), type: b.dataset.filter }; else delete l.filter;
    edit();
  };
  q(".sx-panel").onchange = (e) => { const g = e.target.dataset.has, l = st.layers[sel]; if (!g) return; if (e.target.checked) l[g] = structuredClone(SX_DEF[g]); else delete l[g]; edit(); };
  q(".sx-save").onclick = async (e) => {
    const name = q(".sx-name").value.trim(), b = e.currentTarget;
    if (!name) { toast("Give the sound a name first."); q(".sx-name").focus(); return; }
    b.disabled = true;
    const d = await call("POST", "voice-studio/sfx/save", { recipe: st, name, tags: detailsOf(root).tags }).catch(() => null);
    if (!d) { b.disabled = false; return; }
    toast(`“${name}” is in Library → Audios (a sound effect)`);
    if (!b.isConnected) { refresh(); return; }   // another window was opened meanwhile: leave that one open
    clearTimeout(timer); asked++; MODAL.dirty = false; player.au.pause(); $("#modal").close(); opts.saved?.();
  };
  wholePanel(); rows(); panel(); if (!opts.start) lit(cat.starters[0].id);
  hear(false);   // made at once, not played: its wave shows and the play button answers right away
}
