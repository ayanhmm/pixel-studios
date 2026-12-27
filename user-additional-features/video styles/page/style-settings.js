// ---- Video styles: the template editor under Camera → Video style (2026-12-27). The studio's template editor has a Video style
// entry in Camera's side menu (static/js/template-editor/video-style.js); this add-on fills its box
// (editorPane): a menu of styles (what the level above has, None, or one of them) and, under it, the picked style's
// few controls. The choice is kept in two fields of the template or the scene: video_style (the style's id; empty = the
// level above's, "none" = no style) and video_style_settings (only the settings changed from the style's own defaults).
// (owner, 2026-12-27: picked in the template editor, not in Setup → Visuals. What a project or video kept from before
// still counts: a scene follows its template, then its video, then its project.)

// What an empty choice follows, in words: "Same as the template (Silent Film)"…; above = [template, video, project].
function vstAboveText(above, scene) {
  if (!scene) return "None (its scenes follow their video)";
  const p = vstPicked(above[2], above[1], null, above[0]);
  const at = above.findIndex((x) => typeof x?.video_style === "string" && x.video_style);
  if (at < 0) return "None (its template, video and project have none)";
  return `Same as ${["the template", "the video", "the project"][at]} (${p ? vstOf(p.id)?.name || p.id : "None"})`;
}
// The style's controls: one row per setting, from its addon.json.
function vstControls(style, values, ro) {
  const dis = ro ? " disabled" : "";
  return style.settings.map((x) => {
    const v = values[x.key], tip = x.help ? ` ${help(x.help)}` : "";
    if (x.type === "select") return `<label>${esc(x.label)}${tip}</label><select data-vst="${esc(x.key)}"${dis}>${(x.options || []).map((o) => `<option ${o === v ? "selected" : ""}>${esc(o)}</option>`).join("")}</select>`;
    if (x.type === "toggle") return `<label>${esc(x.label)}${tip}</label><label class="check" style="margin:0"><input type="checkbox" role="switch" data-vst="${esc(x.key)}" aria-label="${esc(x.label)}" ${v ? "checked" : ""}${dis}></label>`;
    if (x.type === "colour") return `<label>${esc(x.label)}${tip}</label><input type="color" data-vst="${esc(x.key)}" value="${esc(v)}"${dis}>`;
    return `<label>${esc(x.label)}${tip}</label><span class="vst-range"><input type="range" data-vst="${esc(x.key)}" min="${x.min ?? 0}" max="${x.max ?? 100}" step="${x.step ?? 1}" value="${esc(String(v))}"${dis}><span class="muted vst-v" style="font-size:var(--size-small)">${esc(String(v))}${x.unit ? " " + esc(x.unit) : ""}</span></span>`;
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
// The tab's box. o = {own: {video_style, video_style_settings}, above, scene, ro, onChange({video_style, video_style_settings}), has3d (2026-12-28:
// false when this scene has no 3D scene behind it, so a style made for 3D scenes says it changes nothing; left out on a template's page)}.
function vstEditorPane(host, o) {
  const list = vstList(), cur = o.own.video_style || "", missing = cur && cur !== "none" && !vstOf(cur);
  let set = { ...(o.own.video_style_settings || {}) };
  const opts = list.map((s) => `<option value="${esc(s.id)}" ${s.id === cur ? "selected" : ""}>${esc(s.name)}</option>`).join("");
  host.innerHTML = `<div class="muted" style="font-size:var(--size-small);margin:6px 0">A whole look for ${o.scene ? "this scene" : "this template's scenes"}: how the pictures look, and whether the movement jumps in whole frames like hand-made animation. The captions stay clear. Catalog → Templates → Video styles shows each one moving.</div>
    <div class="ss-grid"><label>Video style ${help("Empty follows the level above (a scene: its template, then its video, then its project). None turns styles off here.")} ${fromCatalog("video-styles", { what: "Each one plays a sample there." })}</label>
      <select class="vst-pick"${o.ro ? " disabled" : ""}><option value="" ${cur ? "" : "selected"}>${esc(vstAboveText(o.above || [], o.scene))}</option><option value="none" ${cur === "none" ? "selected" : ""}>None</option>${opts}${missing ? `<option value="${esc(cur)}" selected>${esc(cur)} (not here: kept, not applied)</option>` : ""}</select></div>
    <div class="vst-what muted" style="font-size:var(--size-small);margin:8px 0 4px"></div>
    <div class="ss-grid vst-controls"></div>
    <div class="row vst-foot" style="gap:6px;margin-top:8px"><button type="button" class="ghost small vst-reset"${o.ro ? " disabled" : ""}>Back to the style's own settings</button></div>`;
  const pick = $(".vst-pick", host), box = $(".vst-controls", host);
  const draw = () => {
    const style = vstOf(pick.value);
    $(".vst-what", host).textContent = style ? `${style.works === "3d" ? `For 3D scenes. ${o.has3d === false ? "This scene's picture behind isn't a 3D scene, so this style changes nothing here. " : ""}` : ""}${style.what || ""}` : "";
    box.innerHTML = style ? vstControls(style, vstSettings(style, set), o.ro) : "";
    $(".vst-foot", host).hidden = !style;
  };
  const tell = () => o.onChange({ video_style: pick.value, video_style_settings: vstOf(pick.value) ? set : {} });
  draw();
  if (o.ro) return;
  pick.onchange = () => { set = {}; draw(); tell(); };   // (another style's settings aren't carried over)
  const read = () => { const style = vstOf(pick.value); if (style) { set = vstReadControls(box, style); tell(); } };
  box.addEventListener("input", (e) => { const sv = e.target.matches("[type=range]") && e.target.parentElement.querySelector(".vst-v"); if (sv) sv.textContent = e.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); read(); });
  box.addEventListener("change", read);
  $(".vst-reset", host).onclick = () => { set = {}; draw(); tell(); };
}
// The style a draft in the template editor draws with: {id, settings, seed}, or null (none). st = the draft's
// {video_style, video_style_settings}; above = [template, video, project] (a template's own page: none); ids = [video, scene].
function vstForDraft(st, above, ids) {
  const picked = vstPicked(above[2], above[1], st, above[0]), style = picked && vstOf(picked.id);
  if (!style) return null;
  const settings = vstSettings(style, picked.settings);
  return { id: style.id, settings, seed: ids.length ? vstSeed(ids[0], ids[1], settings.variation) : vstSeed("sample", style.id, settings.variation) };
}
// A sample scene to play a style on: the Story card template (or the first one) with its sample pictures and words.
function vstSampleSlots() { const t = TPL(), story = tplOf("story-card") || t.templates?.[0]; return story ? story.slots : null; }
// (2026-12-28) a style made for 3D scenes plays on a template whose preview is a 3D scene, when there is one (Blocky town's); else on the
// usual sample, where it changes nothing. → {slots, sample (its pictures and words, or null: the usual), secs}, or null.
function vstSampleOf(style) {
  const t = style?.works === "3d" && typeof imageOf === "function" ? (TPL().templates || []).find((x) => imageOf(x.preview?.place)?.scene3d) : null;
  if (t) return { slots: t.slots, sample: tplSample(t), secs: tplSampleSecs(t) };
  const slots = vstSampleSlots(); return slots ? { slots, sample: null, secs: 4 } : null;
}
const vstPlay = (stage, style, saved, words) => { const at = vstSampleOf(style); if (!at) return; const set = vstSettings(style, saved), base = at.sample || (words ? tplSample({ slots: at.slots }) : null);
  tplPreview(stage, at.slots, { video_style: { id: style.id, settings: set, seed: vstSeed("sample", style.id, set.variation) } }, true, base ? { ...base, ...(words && !at.sample ? { text: words } : {}) } : null, at.secs); };
