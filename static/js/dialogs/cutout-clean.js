// ---- Clean up a cut-out (2026-12-29), in the Background tab under the cut-outs. Before (the uncleaned cut-out) and After
// side by side on the same background (dark, light, or a place from the library when there is one); Strength redraws
// After (a look only, nothing is kept); Save keeps it as the same variant, its uncleaned file beside it; "Back to the
// uncleaned version" puts that back. The studio's /images/<id>/cutout/clean does the work.
const CC_SHOW = [["dark", "Dark"], ["light", "Light"]];
const ccPlaces = () => (S.images || []).filter((y) => y.kind === "picture" && deskModeOf(y) === "scene" && y.url).slice(0, 40);
function cleanCutoutHtml(v, places) {
  const before = v.uncleaned ? `user-data/${v.uncleaned}` : v.url;
  const show = CC_SHOW.concat(places.length ? [["scene", "Scene"]] : []);
  return `<section class="cut-cleaning" aria-label="Clean up ${esc(v.name)}">
    <div class="cc-pair">
      <figure><figcaption>Before</figcaption><div class="cc-view cc-dark"><img class="cc-before" src="/${esc(before)}" alt="${esc(v.name)} before the clean-up"></div></figure>
      <figure><figcaption>After</figcaption><div class="cc-view cc-dark"><img class="cc-after" src="/${esc(before)}" alt="${esc(v.name)} after the clean-up"></div></figure>
    </div>
    <div class="row cc-controls" style="gap:12px;flex-wrap:wrap;align-items:center">
      <span role="radiogroup" aria-label="Show on" class="row" style="gap:6px;align-items:center">Show on
        ${show.map(([k, l], i) => `<label class="cc-on"><input type="radio" name="cc-show" value="${k}" ${i === 0 ? "checked" : ""}> ${l}</label>`).join("")}</span>
      ${places.length ? `<select class="cc-place" aria-label="Which place" hidden>${places.map((p) => `<option value="${esc(p.url)}">${esc(p.name)}</option>`).join("")}</select>` : ""}
      <label class="row" style="gap:6px;align-items:center">Strength <input type="range" class="cc-strength" min="0" max="100" step="5" value="${v.cleaned?.strength ?? 50}" aria-label="Strength of the clean-up"></label>
    </div>
    ${ccBrushHtml()}
    <div class="muted cc-note" role="status" style="font-size:var(--size-small);margin:4px 0"></div>
    <div class="row" style="gap:8px;flex-wrap:wrap"><button type="button" class="cc-save">Save</button>
      ${v.uncleaned ? `<button type="button" class="ghost cc-undo">Back to the uncleaned version</button>` : ""}
      <button type="button" class="ghost cc-close">Close</button></div>
  </section>`;
}
/** What a look or a save did, in plain words. */
function cleanSaid(d) {
  if (!d) return "";
  const parts = [];
  if (d.opened) parts.push(d.opened === 1 ? "opened a gap" : `opened ${d.opened} gaps`);
  if (d.specks) parts.push(d.specks === 1 ? "took away a speck" : `took away ${d.specks} specks`);
  if (d.edges) parts.push("softened the edge");
  const did = parts.length ? `It ${parts.join(", ")}.` : "Nothing to clean at this strength.";
  return d.skipped ? `${did} ${d.skipped}` : did;
}
function cleanCutoutView(box, x, vid, onSaved) {
  const v = (x.variants || []).find((y) => y.id === vid);
  if (!v) return;
  $(".cut-cleaning", box)?.remove();
  const places = ccPlaces();
  $(".cut-have-box", box).insertAdjacentHTML("afterend", cleanCutoutHtml(v, places));
  const root = $(".cut-cleaning", box), note = $(".cc-note", root), after = $(".cc-after", root), path = `images/${x.id}/cutout/clean`;
  const strength = () => Number($(".cc-strength", root).value);
  let asked = 0, timer = 0;
  const look = () => {   // the newest look only: an older answer that comes late is dropped
    const n = ++asked;
    note.textContent = "Cleaning…"; note.classList.remove("err");
    call("POST", path, { variant: vid, strength: strength(), preview: true }).then((d) => {
      if (n !== asked) return;
      after.src = d.url; note.textContent = cleanSaid(d);
    }).catch((e) => { if (n === asked) { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); } });
  };
  const paint = () => {
    const k = $('input[name="cc-show"]:checked', root)?.value || "dark", place = $(".cc-place", root);
    if (place) place.hidden = k !== "scene";
    root.querySelectorAll(".cc-view").forEach((el) => {
      el.className = `cc-view cc-${k}`;
      el.style.backgroundImage = k === "scene" && place ? `url("/${place.value.replace(/"/g, "%22")}")` : "";
    });
  };
  root.addEventListener("change", (e) => { if (e.target.name === "cc-show" || e.target.classList.contains("cc-place")) paint(); });
  const brushes = ccBrushes(root, {   // (2026-12-29) Erase and Bring back: the strength is kept once something is drawn
    full: () => call("POST", path, { variant: vid, strength: strength(), preview: true, max: 0 }).then((d) => d.url),
    original: "/" + (v.cut_from ? `user-data/${v.cut_from}` : x.url),
    changed: (n) => { const s = $(".cc-strength", root); s.disabled = n > 0; s.title = n > 0 ? "Undo the brush strokes to change the strength" : ""; },
  });
  $(".cc-strength", root).addEventListener("input", () => { clearTimeout(timer); timer = setTimeout(() => { brushes.reset(); look(); }, 250); });
  const keep = (body, said) => {
    root.querySelectorAll("button").forEach((b) => { b.disabled = true; });
    call("POST", path, { variant: vid, ...body }).then((d) => {
      toast(said); root.remove(); onSaved(d.image);
    }).catch((e) => {
      root.querySelectorAll("button").forEach((b) => { b.disabled = false; });
      note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err");
    });
  };
  $(".cc-save", root).onclick = async () => {
    if (!brushes.strokes()) return keep({ strength: strength() }, `“${v.name}” is cleaned up`);
    root.querySelectorAll("button").forEach((b) => { b.disabled = true; });
    const png = await brushes.blob();
    upload(`images/${x.id}/cutout/brushed?variant=${encodeURIComponent(vid)}&strength=${strength()}`, png, "cleaned.png").then((d) => {
      toast(`“${v.name}” is cleaned up`); root.remove(); onSaved(d.image);
    }).catch((e) => { root.querySelectorAll("button").forEach((b) => { b.disabled = false; }); note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); });
  };
  $(".cc-undo", root)?.addEventListener("click", () => keep({ undo: true }, `“${v.name}” is back to its uncleaned version`));
  $(".cc-close", root).onclick = () => { asked++; root.remove(); };
  paint(); look();
}
