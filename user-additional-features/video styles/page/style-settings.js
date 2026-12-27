// ---- Video styles: the Style row and its settings (2026-12-27). The row the studio's Setup → Visuals shows for a
// project, a video or a scene (styleField): a menu of styles (the level above's, None, or one of them) and ⚙ Settings,
// which opens the style's few controls with the scene playing beside them. The choice is kept in two fields of the
// project, video or scene: video_style (the style's id; empty = the level above's, "none" = no style) and
// video_style_settings (its settings, only the ones changed from the style's own defaults).

// The Style row: attr is "ss" (a project's or video's Setup) or "sc" (a scene's fields); own = its saved values;
// aboveText = what empty means ("Same as the project (None)"…).
function vstStyleField(attr, own = {}, aboveText = "None (default)") {
  const list = vstList(), cur = typeof own.video_style === "string" ? own.video_style : "", set = own.video_style_settings && typeof own.video_style_settings === "object" ? own.video_style_settings : {};
  const missing = cur && cur !== "none" && !list.some((s) => s.id === cur);
  const opts = list.map((s) => `<option value="${esc(s.id)}" ${s.id === cur ? "selected" : ""}>${esc(s.name)}</option>`).join("");
  return `<label>Video style ${help("A whole look for the scenes: Silent Film, Paper Cutout Puppet and more (Catalog → Templates → Video styles shows each one moving). It changes how the pictures look and can make the movement jump in whole frames; the captions stay clear. ⚙ Settings has the style's few controls. Empty follows the level above; None turns it off here.")}</label>
    <span class="row vst-field" style="gap:6px"><select data-${attr}="video_style" class="vst-pick"><option value="" ${cur ? "" : "selected"}>${esc(aboveText)}</option><option value="none" ${cur === "none" ? "selected" : ""}>None</option>${opts}${missing ? `<option value="${esc(cur)}" selected>${esc(cur)} (not here: kept, not applied)</option>` : ""}</select>
      <input type="hidden" data-${attr}="video_style_settings" value="${esc(JSON.stringify(set))}">
      <button type="button" class="ghost small vst-set" ${list.some((s) => s.id === cur) ? "" : "hidden"} data-tip="The style's own settings, with a scene playing beside them">⚙ Settings</button></span>`;
}
// The style's controls: one row per setting, from its addon.json.
function vstControls(style, values) {
  return style.settings.map((x) => {
    const v = values[x.key], tip = x.help ? ` ${help(x.help)}` : "";
    if (x.type === "select") return `<label>${esc(x.label)}${tip}</label><select data-vst="${esc(x.key)}">${(x.options || []).map((o) => `<option ${o === v ? "selected" : ""}>${esc(o)}</option>`).join("")}</select>`;
    if (x.type === "toggle") return `<label>${esc(x.label)}${tip}</label><label class="check" style="margin:0"><input type="checkbox" data-vst="${esc(x.key)}" ${v ? "checked" : ""}> On</label>`;
    if (x.type === "colour") return `<label>${esc(x.label)}${tip}</label><input type="color" data-vst="${esc(x.key)}" value="${esc(v)}">`;
    return `<label>${esc(x.label)}${tip}</label><span class="row" style="gap:6px"><input type="range" data-vst="${esc(x.key)}" min="${x.min ?? 0}" max="${x.max ?? 100}" step="${x.step ?? 1}" value="${esc(String(v))}"><span class="muted vst-v" style="font-size:var(--size-small);min-width:3em">${esc(String(v))}${x.unit ? " " + esc(x.unit) : ""}</span></span>`;
  }).join("");
}
// What the controls say, keeping only what differs from the style's defaults (so a default changed later still applies).
function vstReadControls(root, style) {
  const out = {};
  for (const x of style.settings) {
    const f = root.querySelector(`[data-vst="${CSS.escape(x.key)}"]`);
    if (!f) continue;
    const v = x.type === "toggle" ? f.checked : x.type === "number" ? Number(f.value) : f.value;
    if (v !== x.default) out[x.key] = v;
  }
  return out;
}
// A sample scene to play a style on: the Story card template (or the first one) with its sample pictures and words.
function vstSampleSlots() { const t = TPL(), story = tplOf("story-card") || t.templates?.[0]; return story ? story.slots : null; }
const vstPlay = (stage, style, saved, words) => { const slots = vstSampleSlots(); if (!slots) return; const set = vstSettings(style, saved); tplPreview(stage, slots, { video_style: { id: style.id, settings: set, seed: vstSeed("sample", style.id, set.variation) } }, true, words ? { ...tplSample({ slots }), text: words } : null, 4); };
// ⚙ Settings: the style's controls and a scene playing beside them; OK writes them into the row (saved with the rest).
function vstSettingsDialog(row) {
  const pick = row.querySelector(".vst-pick"), keep = row.querySelector('input[type=hidden]'), style = vstOf(pick.value);
  if (!style) return;
  let saved = {};
  try { saved = JSON.parse(keep.value || "{}") || {}; } catch { saved = {}; }
  modal(`<h2>${esc(style.name)}: settings</h2><div class="muted" style="font-size:var(--size-note)">${esc(style.what)}</div>
    <div class="bk-ed"><div class="ss-grid vst-controls">${vstControls(style, vstSettings(style, saved))}</div><div>${previewBox("tp-mid")}</div></div>
    <div class="row window-buttons"><button type="button" class="ghost vst-reset">Back to the style's own</button><span class="grow"></span><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="ok">OK</button></div>`,
  () => { keep.value = JSON.stringify(vstReadControls($("#modal-body"), style)); ["input", "change"].forEach((ev) => keep.dispatchEvent(new Event(ev, { bubbles: true }))); },
  { cls: "wide", nodirty: true, onClose: () => $("#modal-body .tp-stage")?._stop?.() });
  const root = $("#modal-body");
  const pv = wirePreviewBox($(".tp-pv", root), () => [vstSampleSlots(), { video_style: (() => { const set = vstSettings(style, vstReadControls(root, style)); return { id: style.id, settings: set, seed: vstSeed("sample", style.id, set.variation) }; })() }, null, 4]);
  const again = () => { clearTimeout(again.t); again.t = setTimeout(pv.refresh, 250); };
  root.addEventListener("input", (ev) => { const sv = ev.target.matches("[data-vst][type=range]") && ev.target.parentElement.querySelector(".vst-v"); if (sv) sv.textContent = ev.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); again(); });
  root.addEventListener("change", again);
  $(".vst-reset", root).onclick = () => { $(".vst-controls", root).innerHTML = vstControls(style, vstSettings(style, {})); again(); };
  $(".tp-pv-play", root)?.click();
}
// The row's menu shows ⚙ Settings for a style that's here; a new style starts with its own settings.
document.addEventListener("change", (e) => {
  const pick = e.target.closest?.(".vst-pick");
  if (!pick) return;
  const row = pick.closest(".vst-field"), keep = row.querySelector("input[type=hidden]");
  row.querySelector(".vst-set").hidden = !vstOf(pick.value);
  if (keep.value !== "{}") { keep.value = "{}"; keep.dispatchEvent(new Event("change", { bubbles: true })); }   // (another style's settings aren't carried over)
});
document.addEventListener("click", (e) => { const b = e.target.closest?.(".vst-set"); if (!b) return; e.preventDefault(); vstSettingsDialog(b.closest(".vst-field")); });
