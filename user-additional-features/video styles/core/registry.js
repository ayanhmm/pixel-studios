// ---- Video styles: the list of styles (2026-12-27). Each style is an add-on of its own in
// user-accessible-functionalities/<style>/: its addon.json is its manifest (its name, what it does, and under
// "video_style" its settings, whether it works on any scene, and the Creation style card it offers agents), and its
// page script calls vstRegister once with how it draws. Styles never use each other.
//
// A style: {id, look(ctx, set, seed) → {css, cam, camAnims, over, root}, frames(set) → 0, 10 or 15}
//   (2026-12-28) a style made for 3D scenes (its addon.json says works "3d") gives look3d(set, seed) → plain values for whatever
//   draws the 3D scene (the studio passes them on: scene-render/context.js, sceneAddOn3dLook). It is listed only when the 3D
//   player is installed, and on a scene without a 3D scene it changes nothing.
//   set: its settings for this scene, each one a value (its addon.json defaults, then what the person chose)
//   seed: a whole number fixed for this video and scene (and the style's Variation setting)
// The parts' class names come from the studio's SCENE_PART_CLASSES, never written out here.

// A style's script normally loads after this one; one that comes first leaves itself in VST_WAITING, taken in here.
const VST_STYLES = [];
function vstRegister(s) {
  if (!s?.id || VST_STYLES.some((x) => x.id === s.id)) return;
  VST_STYLES.push(s);
}
(globalThis.VST_WAITING || []).splice(0).forEach(vstRegister);
// What a style's addon.json says, from the studio's list of add-ons ({name, what, order, video_style}), or null.
const vstManifest = (id) => ((typeof S === "object" && S ? S.addons || [] : []).find((a) => a.id === id && !a.problem)) || null;
// Whether the 3D player is installed (from the studio's list of add-ons: its code is never used here).
const vst3dHere = () => !!vstManifest("3d-player");
// Only plain settings: a key, a label, and a number, a list to pick from, on/off or a colour.
const vstSettingOk = (x) => !!x && /^[a-z0-9_]{1,40}$/.test(x.key || "") && typeof x.label === "string" && ["number", "select", "toggle", "colour"].includes(x.type);
// The styles that are ready (registered and in the list of add-ons), in their order, each with its manifest's parts:
// {id, name, what, order, works ("any" or "artwork"), settings, creation_style, look, frames}.
function vstList() {
  return VST_STYLES.map((s) => ({ s, m: vstManifest(s.id) })).filter((x) => x.m && (x.m.video_style?.works !== "3d" || vst3dHere()))
    .map(({ s, m }) => ({ ...(m.video_style || {}), ...s, name: m.name || s.id, what: m.what || "", order: Number.isFinite(m.order) ? m.order : 50, settings: (m.video_style?.settings || []).filter(vstSettingOk) }))
    .sort((a, b) => a.order - b.order || a.name.localeCompare(b.name));
}
const vstOf = (id) => (typeof id === "string" && id ? vstList().find((x) => x.id === id) : null) || null;
// A style's settings for a scene: each one's default, then the value saved (only its own settings, each one checked).
function vstSettings(style, saved) {
  const out = {}, own = saved && typeof saved === "object" ? saved : {};
  for (const x of style?.settings || []) {
    let v = Object.hasOwn(own, x.key) ? own[x.key] : x.default;
    if (x.type === "number") {
      v = Number(v);
      if (!Number.isFinite(v)) v = Number(x.default) || 0;
      if (Number.isFinite(x.min)) v = Math.max(x.min, v);
      if (Number.isFinite(x.max)) v = Math.min(x.max, v);
    } else if (x.type === "select") { if (!(x.options || []).includes(v)) v = x.default; }
    else if (x.type === "toggle") v = v === true || v === "on";
    else if (x.type === "colour") { if (!/^#[0-9a-f]{6}$/i.test(String(v))) v = x.default; }
    out[x.key] = v;
  }
  return out;
}
// Which style a scene has, and its saved settings: the scene's own, else its template's, else its video's, else its project's ("" or
// nothing = the level above; "none" = no style, whatever the level above says). Settings come with the level that
// picked the style. null: no style.
function vstPicked(project, video, scene, template = null) {
  for (const x of [scene, template, video, project]) {
    const id = x?.video_style;
    if (id === "none") return null;
    if (typeof id === "string" && id) return { id, settings: x.video_style_settings && typeof x.video_style_settings === "object" ? x.video_style_settings : {} };
  }
  return null;
}
// The movement a style's "movement" setting asks for, in pictures a second (0: smooth, as without a style).
const VST_MOVEMENT = { "Smooth": 0, "15 a second": 15, "10 a second": 10 };
const vstMovement = (v) => VST_MOVEMENT[v] ?? 0;
// The seed of a scene: from its video's and its own ids (saved, so the same every time) and the Variation setting.
const vstSeed = (videoId, sceneId, variation) => vstHash(`${videoId || ""}/${sceneId || ""}/${Number(variation) || 1}`);
