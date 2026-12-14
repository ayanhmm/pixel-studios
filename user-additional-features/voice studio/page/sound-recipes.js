// ------------------------------------------------------------ 🔊 Sound effects from recipes (2026-12-09, asked by the owner)
// A sound effect is a short list of layers (a tone or noise, its pitch and glide, its shape, a filter, an echo, a repeat),
// plain settings the studio checks and renders on this Mac: nothing anyone writes here is ever run as code. Start from a
// ready recipe (a bell, a whoosh, a drum hit…) and change it. GET/POST voice-studio/sfx/…
const SX = { cat: null };
const SX_SOURCES = { sine: "Sine (a pure tone)", triangle: "Triangle (soft, hollow)", square: "Square (buzzy)", saw: "Saw (bright, rough)", "noise-white": "White noise (hiss)", "noise-pink": "Pink noise (soft wind)", "noise-brown": "Brown noise (rumble)" };
const SX_NUM = [   // [key, label, min, max, default, step, tip]
  ["freq", "Pitch (Hz)", 20, 12000, 440, 1, "How high it is. Noise ignores it"], ["freq_end", "Glides to (Hz)", 20, 12000, "", 1, "Leave empty for a steady pitch; fill it for a drop, a rise or a zap"],
  ["harmonics", "Harmonics", 1, 8, 1, 1, "A sine only: more of them make it brighter and richer"], ["wobble_rate", "Wobble (Hz)", 0.1, 30, "", 0.1, "How fast the pitch wavers (vibrato)"], ["wobble_depth", "Wobble (%)", 0, 50, 0, 1, "How far the pitch wavers"],
  ["start", "Starts at (s)", 0, 10, 0, 0.01, "When this layer begins"], ["dur", "Lasts (s)", 0.01, 10, "", 0.01, "Empty: to the end"], ["attack", "Attack (s)", 0, 5, 0.005, 0.001, "How long it takes to reach full volume"],
  ["hold", "Hold (s)", 0, 10, 0, 0.01, "How long it stays at full volume"], ["decay", "Decay (s)", 0.01, 10, 0.3, 0.01, "How fast it dies away (the time to fall to a third)"], ["release", "Fade-out (s)", 0, 5, 0.02, 0.01, "A gentle fade at its very end"],
  ["gain", "Volume (%)", 0, 100, 80, 1, "How loud this layer is against the others"]];
async function sxLoad() {
  if (!SX.cat) SX.cat = await fetch("/api/voice-studio/sfx/starters").then((r) => r.json()).catch(() => null);
  return SX.cat;
}
async function soundMaker(opts = {}) {
  const cat = await sxLoad();
  if (!cat) { toast("The sound maker can't be reached: is the voice studio add-on running?"); return; }
  const st = structuredClone(opts.start || cat.starters[0].recipe);
  if (!opts.start) st.seed = Math.floor(Math.random() * 1e9);
  const root0 = { open: new Set([0]) };
  const num = (l, [k, label, lo, hi, d, step, tip]) => `<label data-tip="${esc(tip)}">${esc(label)}<br><input type="number" data-k="${k}" min="${lo}" max="${hi}" step="${step}" value="${l[k] ?? ""}" placeholder="${d === "" ? "–" : d}" style="width:78px"></label>`;
  const sub = (l, g, k, label, lo, hi, d, step, tip) => `<label data-tip="${esc(tip)}">${esc(label)}<br><input type="number" data-g="${g}" data-k="${k}" min="${lo}" max="${hi}" step="${step}" value="${l[g]?.[k] ?? ""}" placeholder="${d}" style="width:78px"></label>`;
  const layerHtml = (l, i) => `<details class="sx-layer" data-i="${i}" ${root0.open.has(i) ? "open" : ""} style="border:1px solid var(--line);border-radius:8px;padding:8px;margin:6px 0">
      <summary style="cursor:pointer"><b>Layer ${i + 1}</b> · ${esc(SX_SOURCES[l.source] || l.source)}${l.freq_end ? ` · ${l.freq}→${l.freq_end} Hz` : l.source.startsWith("noise") ? "" : ` · ${l.freq} Hz`}</summary>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin-top:8px"><label>Sound<br><select data-k="source">${cat.sources.map((o) => `<option value="${esc(o)}" ${o === l.source ? "selected" : ""}>${esc(SX_SOURCES[o] || o)}</option>`).join("")}</select></label>
        ${SX_NUM.map((f) => num(l, f)).join("")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end;margin-top:8px"><label data-tip="Keeps only the low, the high or a band of the sound; the sweep moves it while the sound plays">Filter<br><select data-g="filter" data-k="type"><option value="">None</option>${cat.filters.map((o) => `<option value="${o}" ${l.filter?.type === o ? "selected" : ""}>${o === "low" ? "Low-pass (dull)" : o === "high" ? "High-pass (thin)" : "Band-pass (a band)"}</option>`).join("")}</select></label>
        ${sub(l, "filter", "freq", "Cutoff (Hz)", 20, 16000, 1000, 1, "Where the filter cuts")}${sub(l, "filter", "freq_end", "Sweeps to (Hz)", 20, 16000, "–", 1, "Empty: it stays; else the cutoff glides here")}${sub(l, "filter", "q", "Sharpness", 0.3, 12, 0.8, 0.1, "Higher: a narrower, more ringing filter")}
        ${sub(l, "echo", "delay", "Echo every (s)", 0.02, 1, "–", 0.01, "Empty: no echo")}${sub(l, "echo", "feedback", "Echo stays", 0, 0.85, 0.4, 0.05, "How much of each echo comes back (0 to 0.85)")}
        ${sub(l, "repeat", "count", "Repeat (times)", 2, 8, "–", 1, "Empty: once; else the layer plays this many times")}${sub(l, "repeat", "every", "…every (s)", 0.02, 5, 0.3, 0.01, "The gap between repeats")}
        ${st.layers.length > 1 ? `<button type="button" class="ghost small danger sx-del" data-tip="Take this layer out">🗑</button>` : ""}</div></details>`;
  modal(`<h2>🔊 A sound effect${opts.title ? ` ${esc(opts.title)}` : ""}</h2>
    <div class="muted" style="font-size:13px;margin-bottom:8px">Build a sound from layers: a tone or some noise, its pitch and shape, a filter, an echo. Start from a ready one and change it. Made on this Mac by code you can't break: these are settings, not a program. Same recipe, same sound.</div>
    <div class="row" style="gap:10px;flex-wrap:wrap;align-items:end"><label>Start from<br><select class="sx-start"><option value="">Pick a ready one…</option>${cat.starters.map((x) => `<option value="${esc(x.id)}" data-tip="${esc(x.about)}">${esc(x.name)}</option>`).join("")}</select></label>
      <label>Length (s)<br><input type="number" class="sx-length" min="0.1" max="10" step="0.1" style="width:78px"></label>
      <label data-tip="A room's echo over everything">Reverb (%)<br><input type="number" class="sx-reverb" min="0" max="60" style="width:78px"></label>
      <label data-tip="Noise layers use it: another seed, another hiss">Seed<br><span class="row" style="gap:4px"><input type="number" class="sx-seed" min="0" max="2147483647" style="width:110px"><button type="button" class="ghost small sx-dice" data-tip="Another seed">🎲</button></span></label></div>
    <div class="sx-layers"></div>
    <div class="row" style="gap:8px;align-items:center;margin-top:6px"><button type="button" class="ghost small sx-add">＋ A layer</button><button type="button" class="sx-hear">▶ Hear it</button><span class="muted sx-state" style="font-size:12px"></span></div>
    <audio class="sx-audio" controls style="width:100%;margin-top:8px" hidden></audio>
    <div class="row" style="gap:8px;margin-top:12px;flex-wrap:wrap;align-items:end"><label style="flex:1;min-width:180px">Name<br><input class="sx-name" maxlength="80" style="width:100%" value="${esc(opts.name || "")}"></label>
      <label style="flex:1;min-width:160px">Tags<br><input class="sx-tags" maxlength="200" placeholder="e.g. magic, door" style="width:100%"></label>
      <button type="button" class="sx-save">💾 Save to Catalog → Audios</button></div>`, () => true, { cls: "wide", nodirty: true });
  const root = $("#modal-body"), q = (c) => root.querySelector(c);
  const paint = () => {
    q(".sx-length").value = st.length; q(".sx-reverb").value = st.reverb || 0; q(".sx-seed").value = st.seed;
    q(".sx-layers").innerHTML = st.layers.map(layerHtml).join("");
    q(".sx-add").hidden = st.layers.length >= 8;
  };
  const clean = (l) => { for (const g of ["filter", "echo", "repeat"]) if (l[g] && !Object.keys(l[g]).length) delete l[g]; };
  const DEF = { filter: { type: "low", freq: 1000, q: 0.8 }, echo: { delay: 0.2, feedback: 0.4 }, repeat: { count: 2, every: 0.3 } };
  q(".sx-start").onchange = (e) => { const x = cat.starters.find((o) => o.id === e.target.value); if (!x) return; Object.assign(st, structuredClone(x.recipe), { seed: st.seed }); root0.open = new Set([0]); if (!q(".sx-name").value || q(".sx-name").dataset.auto === "1") { q(".sx-name").value = x.name; q(".sx-name").dataset.auto = "1"; } paint(); };
  q(".sx-name").oninput = (e) => { e.target.dataset.auto = "0"; };
  q(".sx-length").onchange = (e) => { st.length = Math.max(0.1, Math.min(10, Number(e.target.value) || 2)); paint(); };
  q(".sx-reverb").onchange = (e) => { st.reverb = Math.max(0, Math.min(60, Number(e.target.value) || 0)); paint(); };
  q(".sx-seed").onchange = (e) => { st.seed = Math.max(0, Math.min(2147483647, Math.floor(Number(e.target.value) || 0))); };
  q(".sx-dice").onclick = () => { st.seed = Math.floor(Math.random() * 1e9); paint(); };
  q(".sx-add").onclick = () => { st.layers.push({ source: "sine", freq: 440, decay: 0.3, gain: 60 }); root0.open = new Set([st.layers.length - 1]); paint(); };
  q(".sx-layers").addEventListener("toggle", (e) => { const d = e.target.closest?.(".sx-layer"); if (d) d.open ? root0.open.add(Number(d.dataset.i)) : root0.open.delete(Number(d.dataset.i)); }, true);
  q(".sx-layers").addEventListener("click", (e) => { const b = e.target.closest(".sx-del"); if (!b) return; st.layers.splice(Number(b.closest(".sx-layer").dataset.i), 1); root0.open = new Set([0]); paint(); });
  q(".sx-layers").addEventListener("change", (e) => {
    const t = e.target, l = st.layers[Number(t.closest(".sx-layer")?.dataset.i)];
    if (!l || !t.dataset.k) return;
    const g = t.dataset.g, k = t.dataset.k, v = t.value === "" ? undefined : t.tagName === "SELECT" ? t.value : Number(t.value);
    if (g) {
      if (v === undefined && (k === "type" || (g !== "filter" && ["delay", "count"].includes(k)))) delete l[g];
      else { l[g] = l[g] || structuredClone(DEF[g]); if (v === undefined) delete l[g][k]; else l[g][k] = v; }
      clean(l);
    } else if (v === undefined) delete l[k]; else l[k] = v;
    paint();
  });
  q(".sx-hear").onclick = async (e) => {
    e.target.disabled = true; q(".sx-state").textContent = "Making it…";
    const d = await call("POST", "voice-studio/sfx/render", { recipe: st }).catch(() => null);
    e.target.disabled = false; q(".sx-state").textContent = "";
    if (!d || !root.isConnected) return;
    const au = q(".sx-audio"); au.hidden = false; au.src = "/" + d.url + "?t=" + Date.now(); au.play().catch(() => {});
    q(".sx-state").textContent = `${d.duration.toFixed(1)} s, ready`;
  };
  q(".sx-save").onclick = async (e) => {
    const name = q(".sx-name").value.trim();
    if (!name) { toast("Give the sound a name first."); q(".sx-name").focus(); return; }
    e.target.disabled = true;
    const d = await call("POST", "voice-studio/sfx/save", { recipe: st, name, tags: q(".sx-tags").value.split(",").map((t) => t.trim()).filter(Boolean) }).catch(() => null);
    if (!d) { e.target.disabled = false; return; }
    toast(`“${name}” is in Catalog → Audios (a sound effect)`);
    MODAL.dirty = false; $("#modal").close(); opts.saved?.();
  };
  paint();
}

