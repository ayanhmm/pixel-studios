// Blocky world: "Block by block" (2026-12-25): a grid to paint a prop in, one layer (one height) at a time, like building with blocks. The grid is
// 8, 12 or 16 blocks each way; the layer shown is seen from above, the one below shows faintly. Any block of the set can be painted, a mirror
// paints both sides at once, and any recipe can be loaded as a start to change. bwBlockEditor(host, {note, alive, changed, start: a prop {cells, boxes} to begin from}). Names start with bw.

let BW_COLS = null;
/** The average colour of each block's top picture (for the grid) and side picture (for the palette). */
function bwColours() {
  if (BW_COLS) return BW_COLS;
  const g = bwAtlas().getContext("2d"), avg = (tile) => { const i = bwTile(tile), d = g.getImageData((i % 8) * 16, Math.floor(i / 8) * 16, 16, 16).data; let r = 0, gg = 0, b = 0; for (let k = 0; k < d.length; k += 4) { r += d[k]; gg += d[k + 1]; b += d[k + 2]; } const n = d.length / 4; return `rgb(${Math.round(r / n)},${Math.round(gg / n)},${Math.round(b / n)})`; };
  return (BW_COLS = BW_BLOCKS.map((b) => (b ? { top: avg(b[1]), side: avg(b[3]) } : null)));
}

function bwBlockEditor(host, api) {
  let N = 12, grid = new Uint8Array(N ** 3), layer = 0, block = BW.planks, tool = "paint", mirror = false, looked = 0, timer = 0, thin = [], busy = false, again = false, down = false;
  const seen = { ...BW_CORNER }, cols = bwColours(), q = (c) => $(c, host), at = (x, y, z) => (y * N + z) * N + x;
  host.innerHTML = `<div class="row" style="gap:8px;flex-wrap:wrap;align-items:end;margin-bottom:8px">
      <label>Grid <select class="be-n"><option value="8">8 blocks</option><option value="12" selected>12 blocks</option><option value="16">16 blocks</option></select></label>
      ${[["paint", "🖌 Paint"], ["erase", "🧽 Erase"], ["pick", "💧 Pick a block"]].map(([k, l]) => `<button type="button" class="bw-card be-tool ${k === "paint" ? "on" : ""}" data-t="${k}"><b>${l}</b></button>`).join("")}
      <label class="check" style="margin:0"><input type="checkbox" role="switch" class="be-mirror"> Mirror left–right</label>
      <label>Start from <select class="be-from"><option value="">Empty</option>${BW_GROUPS.map((g) => `<optgroup label="${esc(g)}">${optionList(BW_PROPS.filter((p) => p.group === g))}</optgroup>`).join("")}</select></label></div>
    <div class="row" style="gap:18px;flex-wrap:wrap;align-items:flex-start"><div><canvas class="be-grid" width="384" height="384" style="width:384px;max-width:100%;border-radius:var(--round-box);background:var(--panel2);cursor:crosshair;touch-action:none"></canvas>
        <label class="setting-row">Height <input type="range" class="be-layer" min="0" max="${N - 1}" value="0"><output class="be-lay">1</output></label>
        <div class="row" style="gap:6px"><button type="button" class="ghost small be-up">Copy this layer up</button><button type="button" class="ghost small be-clr">Clear this layer</button><button type="button" class="ghost small be-all">Clear everything</button><button type="button" class="ghost small be-thin" hidden data-tip="Parts thinner than a block (a leg, a plank) stay as they are: they can't be painted, only taken off">Take off the thin parts</button></div></div>
      <div style="flex:1;min-width:min(300px,100%)"><canvas class="be-view" width="340" height="340" style="width:340px;max-width:100%;border-radius:12px;background:var(--panel2)"></canvas><div class="be-angles" style="max-width:340px">${p3AngleBar(seen)}</div><div class="muted be-state" style="font-size:var(--size-small)"></div>
        <div class="bw-pal" style="display:flex;flex-wrap:wrap;gap:4px;margin:8px 0">${BW_BLOCKS.map((b, i) => (b && i !== BW.water ? `<button type="button" class="be-pal" data-b="${i}" data-tip="${esc(b[0])}" style="width:26px;height:26px;border-radius:var(--round-small);border:2px solid transparent;background:${cols[i].side}"></button>` : "")).join("")}</div>
        </div></div>`;
  const prop = () => { const h = Math.floor(N / 2), cells = []; for (let y = 0; y < N; y++) for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) { const b = grid[at(x, y, z)]; if (b) cells.push([x - h, y, z - h, b]); } return { cells, boxes: thin }; };
  const draw = () => {
    const c = q(".be-grid"), g = c.getContext("2d"), cs = c.width / N;
    g.clearRect(0, 0, c.width, c.height);
    for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
      const here = grid[at(x, layer, z)], below = layer ? grid[at(x, layer - 1, z)] : 0;
      g.fillStyle = (x + z) % 2 ? "rgba(128,128,128,.10)" : "rgba(128,128,128,.18)"; g.fillRect(x * cs, z * cs, cs, cs);
      if (below && !here) { g.globalAlpha = 0.35; g.fillStyle = cols[below].top; g.fillRect(x * cs, z * cs, cs, cs); g.globalAlpha = 1; }
      if (here) { g.fillStyle = cols[here].top; g.fillRect(x * cs, z * cs, cs, cs); g.strokeStyle = "rgba(0,0,0,.35)"; g.strokeRect(x * cs + 0.5, z * cs + 0.5, cs - 1, cs - 1); }
    }
    q(".be-lay").textContent = String(layer + 1);
  };
  const preview = async () => {
    if (busy) { again = true; return; }
    busy = true; again = false; const p = prop();
    try {
      const v = q(".be-view"), g = v.getContext("2d"); g.clearRect(0, 0, v.width, v.height);
      q(".be-thin").hidden = !thin.length; if (!p.cells.length && !thin.length) { q(".be-state").textContent = "Paint a block to start."; return; }
      g.drawImage(await bwThumb(p, 340, seen), 0, 0); q(".be-state").textContent = `${p.cells.length} blocks${thin.length ? ` and ${thin.length} thin parts` : ""}`;
    } catch (e) { q(".be-state").textContent = "✗ " + String(e.message || e).slice(0, 120); }
    finally { busy = false; if (again && api.alive()) preview(); }
  };
  const later = (ms = 250) => { clearTimeout(timer); timer = setTimeout(() => { preview(); api.changed?.(); }, ms); };
  const mark = () => $$(".be-pal", host).forEach((b) => { b.style.borderColor = +b.dataset.b === block ? "var(--accent, #2f6fdb)" : "transparent"; });
  const cell = (e) => { const c = q(".be-grid"), r = c.getBoundingClientRect(), cs = r.width / N; return [Math.floor((e.clientX - r.left) / cs), Math.floor((e.clientY - r.top) / cs)]; };
  const set = (x, z) => {
    if (x < 0 || z < 0 || x >= N || z >= N) return;
    if (tool === "pick") { const b = grid[at(x, layer, z)]; if (b) { block = b; mark(); tool = "paint"; $$(".be-tool", host).forEach((t) => t.classList.toggle("on", t.dataset.t === "paint")); } return; }
    const v = tool === "erase" ? 0 : block; grid[at(x, layer, z)] = v; if (mirror) grid[at(N - 1 - x, layer, z)] = v;
  };
  const grid$ = q(".be-grid");
  grid$.onpointerdown = (e) => { down = true; grid$.setPointerCapture(e.pointerId); set(...cell(e)); draw(); };
  grid$.onpointermove = (e) => { if (down) { set(...cell(e)); draw(); } };
  grid$.onpointerup = () => { if (down) { down = false; later(); } };
  const resize = (n) => { N = n; grid = new Uint8Array(N ** 3); thin = []; layer = 0; const l = q(".be-layer"); l.max = String(N - 1); l.value = "0"; draw(); later(0); };
  q(".be-n").onchange = (e) => resize(+e.target.value);
  q(".be-layer").oninput = (e) => { layer = +e.target.value; draw(); };
  p3AngleWire(q(".be-angles"), seen, () => { clearTimeout(looked); looked = setTimeout(preview, 60); });
  q(".be-mirror").onchange = (e) => { mirror = e.target.checked; };
  $$(".be-tool", host).forEach((b) => b.onclick = () => { tool = b.dataset.t; $$(".be-tool", host).forEach((x) => x.classList.toggle("on", x === b)); });
  $$(".be-pal", host).forEach((b) => b.onclick = () => { block = +b.dataset.b; tool = "paint"; $$(".be-tool", host).forEach((t) => t.classList.toggle("on", t.dataset.t === "paint")); mark(); });
  q(".be-up").onclick = () => { if (layer + 1 >= N) return; for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) grid[at(x, layer + 1, z)] = grid[at(x, layer, z)]; layer++; q(".be-layer").value = String(layer); draw(); later(); };
  q(".be-clr").onclick = () => { for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) grid[at(x, layer, z)] = 0; draw(); later(); };
  q(".be-thin").onclick = () => { thin = []; draw(); later(0); };
  q(".be-all").onclick = () => { grid.fill(0); thin = []; draw(); later(0); };
  const load = (made, name) => {
    const h = Math.floor(N / 2); grid.fill(0); let lost = 0;
    for (const [x, y, z, b] of made.cells) { const X = x + h, Z = z + h; if (X >= 0 && X < N && Z >= 0 && Z < N && y >= 0 && y < N) grid[at(X, y, Z)] = b; else lost++; }
    api.note(lost ? `${lost} blocks of “${name}” didn't fit this grid: choose a bigger grid.` : made.boxes?.length ? `“${name}” loaded. Its thin parts stay as they are; its blocks can be changed.` : `“${name}” loaded: change it block by block.`); thin = made.boxes || [];
    layer = 0; q(".be-layer").value = "0"; draw(); later(0);
  };
  q(".be-from").onchange = (e) => { const p = bwPropById(e.target.value); if (p) load(bwMake(p), p.name); };
  mark(); draw(); later(0);
  if (api.start) {   // a saved one: the smallest grid that holds it
    const far = Math.max(0, ...api.start.cells.flatMap(([x, y, z]) => [x >= 0 ? (x + 1) * 2 : -x * 2, y + 1, z >= 0 ? (z + 1) * 2 : -z * 2])), n = [8, 12, 16].find((k) => k >= far) || 16; q(".be-n").value = String(n); resize(n); load(api.start, "This prop");
  }
  /** What was built, for the window's own Save button; null (and a word about it) while there is nothing. */
  return { prop: (quiet) => { const p = prop(); if (p.cells.length || thin.length) return p; if (!quiet) toast("Paint something first."); return null; } };
}
