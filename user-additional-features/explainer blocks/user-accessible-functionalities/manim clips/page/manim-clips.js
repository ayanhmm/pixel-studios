// ---- Smart overlays → Manim clips (2026-12-13, the owner): a short maths or diagram clip made by Manim (Community
// Edition, MIT) on this Mac, from a recipe and its numbers (an equation written out step by step, a graph drawn on its
// axes, shapes turning into one another, a number line), kept in Catalog → Videos and played in a box in the scene.
// Manim and its Python are the owner's own, set up once by the guide's steps in user-data/explainer-blocks/manim/; the
// studio ships no model and downloads nothing. A clip is made once (not at every render).
const XB_MANIM = { status: null };
const XB_MANIM_RECIPES = {
  equation: { name: "Equation, step by step", latex: true, fields: [["lines", "Lines (LaTeX, one per line, up to 4)", "textarea", "a^2 + b^2 = c^2\nc = \\sqrt{a^2 + b^2}"]] },
  graph: { name: "Graph on axes", latex: false, fields: [["expression", "y = (x, numbers, + - * / ** and sin cos tan exp log sqrt abs)", "text", "x**2 - 2"], ["x_min", "x from", "number", -3], ["x_max", "x to", "number", 3]] },
  shapes: { name: "Shapes turning into one another", latex: false, fields: [["shapes", "Shapes in order (circle, square, triangle, star, hexagon)", "text", "circle, square, triangle"]] },
  number_line: { name: "Number line", latex: false, fields: [["min", "From", "number", 0], ["max", "To", "number", 10], ["marks", "Marked numbers (comma-separated)", "text", "3, 7"]] },
};
async function xbManimStatus(again = false) {
  if (XB_MANIM.status && !again) return XB_MANIM.status;
  try { const r = await fetch("/api/explainer-blocks/manim"); XB_MANIM.status = r.ok ? await r.json() : { ready: false, why: "The Manim clips add-on didn't answer." }; } catch { XB_MANIM.status = { ready: false, why: "The studio didn't answer." }; }
  return XB_MANIM.status;
}
xbRegister({
  id: "manim-clips", name: "Manim clip", icon: "∑", order: 60,
  aspect: (d, lk) => (Number(d.width) > 0 && Number(d.height) > 0 ? Number(d.width) / Number(d.height) : 16 / 9) / (lk?.sz("height") || 1),
  panel: false,   // (what is drawn in the clip was coloured when Manim made it)
  colours: () => [["back", "Behind the clip", "#000000"], ["edges", "Edge", "#ffffff"]],
  sizes: (d, chosen = {}) => [["height", "Height", 50, 200], ["corners", "Round corners", 0, 400], ["edges", "Edge", 0, 100, chosen.edges ? 20 : 0]],   // (an edge given a colour shows)
  sample: null,   // (a clip is made on this Mac: the Catalog shows how to set it up)
  // (2026-12-18) the Catalog's card plays the newest clip made here, so it can be tried (✎ Change and try makes one too)
  sampleNow: () => { const v = (typeof S === "object" ? S.videos || [] : []).filter((x) => (x.tags || []).includes("manim")).sort((a, b) => String(b.created || "").localeCompare(String(a.created || "")))[0]; return v ? { clip: v.id } : null; },
  moments: () => [["end", "When the clip ends"]],
  draw(b, d) {
    if (!d.url) return "";
    const len = Math.max(0.2, Math.min(Number(d.duration) || b.t1 - b.t0, b.t1 - b.t0)), at = b.t0 + 0.2;
    b.ev("end", at + len);
    const preview = !!b.ctx.opts?.preview;
    return `<div style="position:absolute;inset:0;border-radius:${b.cq(2.5, "corners")};overflow:hidden;background:${b.col("back")}${b.raw("edges") ? `;border:${xbNum(b.raw("edges") * 0.03, 2)}cqw solid ${b.col("edges")};box-sizing:border-box` : ""}"><video class="xbv" src="${xbE(d.url)}#t=0" data-start="${xbNum(at, 3)}" data-duration="${xbNum(len, 3)}" muted playsinline ${preview ? "autoplay loop" : ""} style="width:100%;height:100%;object-fit:contain;display:block"></video></div>`;
  },
  form(d) {
    const vids = (typeof S === "object" ? S.videos || [] : []).filter((v) => (v.tags || []).includes("manim"));
    const st = XB_MANIM.status, rec = XB_MANIM_RECIPES[d.recipe] ? d.recipe : "equation", p = d.params || {};
    return `<label>Clip</label><select class="xbf-clip"><option value="">None yet</option>${vids.map((v) => `<option value="${xbE(v.id)}" ${v.id === d.clip ? "selected" : ""}>${xbE(v.name)} (${xbNum(v.duration || 0, 1)} s)</option>`).join("")}</select>
      <div class="xbf-manim" style="grid-column:1/-1;border-top:1px solid var(--line,#ddd);padding-top:8px;margin-top:4px"><b style="font-size:var(--size-note)">Make a new clip on this Mac</b>
        <div class="muted xbf-mstate" style="font-size:var(--size-small);margin:4px 0">${st ? (st.ready ? `Manim is ready${st.latex ? "" : " (no LaTeX: equations can't be made, the others can)"}.` : xbE(st.why || "Manim isn't set up on this Mac.")) : "Checking Manim on this Mac…"}</div>
        <div class="ss-grid"><label>Recipe</label><select class="xbf-recipe">${Object.entries(XB_MANIM_RECIPES).map(([k, x]) => `<option value="${k}" ${k === rec ? "selected" : ""}>${xbE(x.name)}</option>`).join("")}</select>
        ${Object.entries(XB_MANIM_RECIPES).map(([k, x]) => x.fields.map(([f, l, type, dflt]) => { const val = k === rec && p[f] != null ? (Array.isArray(p[f]) ? p[f].join(type === "textarea" ? "\n" : ", ") : p[f]) : dflt;
          return `<label class="xbf-r xbf-r-${k}" ${k === rec ? "" : "hidden"}>${xbE(l)}</label>${type === "textarea" ? `<textarea class="xbf-r xbf-r-${k}" data-f="${f}" rows="3" maxlength="400" ${k === rec ? "" : "hidden"}>${xbE(val)}</textarea>` : `<input class="xbf-r xbf-r-${k}" data-f="${f}" ${type === "number" ? 'type="number" step="any"' : 'maxlength="120"'} value="${xbE(val)}" ${k === rec ? "" : "hidden"}>`}`; }).join("")).join("")}
        <label>Shape</label><select class="xbf-shape"><option value="wide">Wide (16:9)</option><option value="square" ${d.shape === "square" ? "selected" : ""}>Square</option><option value="tall" ${d.shape === "tall" ? "selected" : ""}>Tall (9:16)</option></select></div>
        <button type="button" class="ghost small xbf-make" style="margin-top:6px">Make the clip</button></div>`;
  },
  wire(root, d) {
    const q = (s) => root.querySelector(s);
    xbManimStatus(true).then((st) => { const m = q(".xbf-mstate"); if (m) m.textContent = st.ready ? `Manim is ready${st.latex ? "" : " (no LaTeX: equations can't be made, the others can)"}.` : st.why || "Manim isn't set up on this Mac."; });
    q(".xbf-recipe")?.addEventListener("change", () => root.querySelectorAll(".xbf-r").forEach((x) => { x.hidden = !x.classList.contains(`xbf-r-${q(".xbf-recipe").value}`); }));
    q(".xbf-make")?.addEventListener("click", async () => {
      const recipe = q(".xbf-recipe").value, params = {};
      root.querySelectorAll(`.xbf-r-${recipe}[data-f]`).forEach((x) => { const f = XB_MANIM_RECIPES[recipe].fields.find(([k]) => k === x.dataset.f);
        params[x.dataset.f] = f[2] === "number" ? Number(x.value) : f[2] === "textarea" ? x.value.split("\n").map((s) => s.trim()).filter(Boolean) : ["shapes", "marks"].includes(x.dataset.f) ? x.value.split(",").map((s) => s.trim()).filter(Boolean).map((s) => (x.dataset.f === "marks" ? Number(s) : s)) : x.value.trim(); });
      const btn = q(".xbf-make"); btn.disabled = true; btn.textContent = "Making it (up to a few minutes)…";
      try {
        const v = await call("POST", "explainer-blocks/manim/render", { recipe, params, shape: q(".xbf-shape").value });
        if (typeof S === "object" && Array.isArray(S.videos) && !S.videos.some((x) => x.id === v.id)) S.videos.push(v);
        const sel = q(".xbf-clip"); sel.insertAdjacentHTML("beforeend", `<option value="${xbE(v.id)}">${xbE(v.name)}</option>`); sel.value = v.id; sel.dispatchEvent(new Event("change", { bubbles: true }));   // (2026-12-18) so the preview beside it plays the new clip
        d.recipe = recipe; d.params = params; d.shape = q(".xbf-shape").value;
        toast("The clip is made: it's in Catalog → Videos too.");
      } catch { /* the studio showed why */ } finally { btn.disabled = false; btn.textContent = "Make the clip"; }
    });
  },
  read(root, old = {}) { const q = (s) => root.querySelector(s); return { clip: q(".xbf-clip").value, ...(old.recipe ? { recipe: old.recipe, params: old.params, shape: old.shape } : {}) }; },
  resolve(d) {
    const v = d.clip && typeof vidOf === "function" ? vidOf(d.clip) : null;
    return v ? { ...d, url: vidUrl(v), duration: v.duration, width: v.width, height: v.height } : { ...d, url: "" };
  },
});
