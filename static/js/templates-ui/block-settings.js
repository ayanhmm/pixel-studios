// ------------------------------------------------------------ A block's settings, as fields (its own file and look since 2026-12-27)
// (owner: "improve ui of following sections": Title text → Settings, Captions → Settings) The block's own settings first, two beside each
// other where there is room, a name over each; then what add-ons add to the block (the motion effects), each a line that folds and says
// what it is set to. While an effect is off (its first choice is None) only that choice shows: the rest does nothing then.
/** One line that folds, with a picture, a name and what it is set to: the settings here, and Element-wise's Motion and Moves. attrs: more for the <details>. */
const setSection = ({ pic, name, says = "", on = false, open = false, body, attrs = "" }) => `<details class="cc-sec set-sec ${on ? "in-use" : ""}" ${attrs} ${open ? "open" : ""}><summary><span class="set-pic" aria-hidden="true">${lineIcon(pic, 16) || lineIcon("effects", 16)}</span><b>${esc(name)}</b><span class="set-say">${esc(says)}</span></summary><div class="cc-sec-b">${body}</div></details>`;
const BS_OPEN = new Set();   // the add-ons' groups left open
// The fields for a block's settings (numbers with sliders, colours, choices, fonts); values = what's set now.
// pics: the pictures a picture setting may name ({id, name}); a scene's editor passes only its video's and project's own
// (code review 2026-12-02 #21: the server refuses others there); elsewhere every Catalog picture
function blockSettingsFields(b, values = {}, attr = "data-bs", disabled = false, pics = null) {
  const all = b.settings || [];
  if (!all.length) return `<div class="muted" style="font-size:var(--size-small)">This block has no settings.</div>`;
  const now = (s) => values[s.key] ?? s.default;
  const field = (s) => {
    const v = now(s), a = `${attr}="${esc(s.key)}" ${disabled ? "disabled" : ""}`;
    const input = s.type === "number" ? `<span class="bs-slide"><input type="range" ${a} min="${esc(s.min)}" max="${esc(s.max)}" step="${esc(s.step)}" value="${esc(v)}"><span class="bs-v">${esc(v)}${esc(s.unit ? " " + s.unit : "")}</span></span>`
      : s.type === "colour" ? `<input type="color" ${a} value="${esc(v)}">`
      : s.type === "select" ? `<select ${a}>${s.options.map((o) => `<option ${o === v ? "selected" : ""}>${esc(o)}</option>`).join("")}</select>`
      : s.type === "image" ? `<select ${a}><option value="">The scene's place</option>${optionList((pics || S.images || []), v)}${v && pics && !pics.some((x) => x.id === v) ? `<option value="${esc(v)}" selected>${esc(imageOf(v)?.name || v)} (not this video's: pick another)</option>` : ""}</select>`
      : s.type === "audio" ? `<select ${a}><option value="">Picked by the mood</option>${(S.audio || []).filter((x) => x.kind !== "voice").map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)}${x.license ? ` (${esc(licenceCode(x))})` : ""}</option>`).join("")}</select>`
      : s.type === "font" ? `<select ${a}>${(S.watermark_fonts || []).map((f) => `<option value="${esc(f.id)}" ${f.id === v ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>` : "";
    const cards = s.type === "select" ? settingFromCatalog(s) : "";   // (ui/catalog-button.js)
    return `<div class="bs-f ${s.type === "colour" ? "bs-colour" : ""}"><label>${esc(s.label)}${cards ? " " + cards : ""}</label>${input}</div>`;
  };
  const fields = (list) => `<div class="bs-fields">${list.map(field).join("")}</div>`, own = all.filter((s) => !s.addon), addons = [...new Set(all.map((s) => s.addon).filter(Boolean))];
  return `<div class="bs-all">${own.length ? fields(own) : ""}${addons.length && own.length ? `<div class="bs-more muted">Effects</div>` : ""}${addons.map((name) => {
    const list = all.filter((s) => s.addon === name), main = list[0].type === "select" && list[0].default === "None" ? list[0] : null, off = !!main && now(main) === "None";
    return setSection({ pic: Object.values(ADDONS).map((x) => x.settingCards?.(list[0].key)?.pic).find(Boolean) || "effects", name, says: main ? (off ? "Off" : now(main)) : "", on: !!main && !off, open: BS_OPEN.has(name) || (!own.length && addons.length === 1),
      attrs: `data-bs-group="${esc(name)}" ${main ? `data-main="${esc(main.key)}"` : ""} ${off ? "data-off" : ""}`,
      body: main ? fields([main]) + (list.length > 1 ? `<div class="bs-rest">${fields(list.slice(1))}</div>` : "") : fields(list) });
  }).join("")}</div>`;
}
document.addEventListener("toggle", (e) => { const d = e.target; if (d.matches?.(".set-sec[data-bs-group]")) BS_OPEN[d.open ? "add" : "delete"](d.dataset.bsGroup); }, true);
document.addEventListener("change", (e) => {   // the line says what was picked, and what hangs on it shows
  const d = e.target.closest?.(".set-sec[data-main]"); if (!d || e.target !== $(".cc-sec-b select", d)) return;
  const off = e.target.value === "None"; d.toggleAttribute("data-off", off); d.classList.toggle("in-use", !off); $(".set-say", d).textContent = off ? "Off" : e.target.value;
}, true);
const readBlockFields = (root, b, attr = "bs") => Object.fromEntries((b.settings || []).map((s) => { const f = root.querySelector(`[data-${attr}="${CSS.escape(s.key)}"]`); return [s.key, s.type === "number" ? Number(f.value) : f.value]; }));
