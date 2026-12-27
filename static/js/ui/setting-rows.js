// ---- The settings of something made from sliders (a prop, a movement…), the studio's and its add-ons' (2026-12-26: they were written
// again in six places). A setting: {key, label, def} with min, max, step (a slider and its number; integer: whole numbers), or options
// (a choice; names: {option: what it is called}; sets: [[a heading, [option, …]], …] shows them under headings), or type "color", or "text" (a box to write in:
// max letters, lines). group (2026-12-27): settings that share one are shown under its name, once. Look: styles/popups/maker-parts.css (.setting-row).

/** One setting's row, at a value. number: false shows the number without letting it be typed. */
function settingRow(p, value = p.def, { number = true } = {}) {
  const k = esc(p.key), row = (inner) => `<label class="setting-row">${esc(p.label)}${inner}</label>`;
  const named = (list) => optionList(list.map((o) => [o, p.names?.[o] || o]), value);
  if (p.options && p.sets) { const inSet = new Set(p.sets.flatMap(([, l]) => l)); return row(`<select data-k="${k}">${named(p.options.filter((o) => !inSet.has(o)))}${p.sets.map(([g, l]) => `<optgroup label="${esc(g)}">${named(l)}</optgroup>`).join("")}</select>`); }
  if (p.options) return row(`<select data-k="${k}">${named(p.options)}</select>`);
  if (p.type === "text") return row(`<textarea data-k="${k}" rows="${Math.min(p.lines || 1, Math.max(1, String(value).split("\n").length))}" maxlength="${p.max}">${esc(value)}</textarea>`);
  if (p.type === "color") return row(`<input type="color" data-k="${k}" value="${esc(value)}">`);
  const span = `min="${p.min}" max="${p.max}" step="${p.step}"`;
  return row(`<input type="range" data-k="${k}" ${span} value="${value}">${number ? `<input type="number" data-n="${k}" ${span} value="${value}">` : `<output data-n="${k}">${value}</output>`}`);
}
const settingRows = (params, values = {}, opts) => params.map((p, i) => (p.group && p.group !== params[i - 1]?.group ? `<div class="setting-group">${esc(p.group)}</div>` : "") + settingRow(p, values[p.key] ?? p.def, opts)).join("");
/** Keeps values in step with the rows in box (any field with data-k, a tick too), then calls changed(key). A slider and its number follow each other. */
function wireSettingRows(box, values, changed) {
  const at = (name, k) => box.querySelector(`[data-${name}="${CSS.escape(k)}"]`);
  box.querySelectorAll("[data-k]").forEach((el) => { el.oninput = el.onchange = () => {
    const k = el.dataset.k, n = at("n", k);
    values[k] = el.type === "checkbox" ? el.checked : el.type === "range" ? Number(el.value) : el.value;
    if (n) n.value = el.value;
    changed(k);
  }; });
  box.querySelectorAll("input[data-n]").forEach((el) => { el.onchange = () => { const k = el.dataset.n, r = at("k", k); r.value = el.value; el.value = r.value; values[k] = Number(r.value); changed(k); }; });
}
/** The values something is made with: the settings' own, then the given ones, every number held to its slider's range, every choice to its list, every colour to #rrggbb. */
function heldValues(params, given = {}) {
  return Object.fromEntries((params || []).map((p) => {
    const v = given[p.key];
    if (p.options) return [p.key, p.options.includes(v) ? v : p.def];
    if (p.type === "text") return [p.key, String(v ?? p.def).split("\n").slice(0, p.lines || 1).join("\n").slice(0, p.max)];
    if (p.type === "color") return [p.key, /^#[0-9a-f]{6}$/i.test(String(v)) ? String(v).toLowerCase() : p.def];
    if (p.type && p.type !== "number") throw new Error("A recipe slider has a kind the maker doesn't know: " + p.type);
    const n = v === "" || v == null ? NaN : Number(v);
    return [p.key, Number.isFinite(n) ? Math.max(p.min, Math.min(p.max, p.integer ? Math.round(n) : n)) : p.def];
  }));
}
