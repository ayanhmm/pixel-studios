// ---- Video styles: what the add-on offers the studio (2026-12-27). The studio asks each add-on in ADDONS for
// sceneSettings (here: the scene's style and its settings, from the scene, else its video, else its project),
// sceneFrames (how many pictures a second its movement jumps in) and sceneLook (the style's look over the pictures),
// and the Setup rows ask for styleField (the Style row: which style, and ⚙ its settings). Without this add-on, or with
// the Style left at None, scenes are drawn exactly as before.
const VST_ADDON = "video-styles";
// A scene's style as the scene drawing gets it: {id, settings (every one with a value), seed}, or null.
function vstForScene(r, c) {
  const p = typeof reelProject === "function" ? reelProject(r) : null;   // (its project as it was when its settings were kept, if they were)
  const picked = vstPicked(p, r, c), style = picked && vstOf(picked.id);
  if (!style) return null;
  const settings = vstSettings(style, picked.settings);
  return { id: style.id, settings, seed: vstSeed(r?.id, c?.id, settings.variation) };
}
// The style a scene's settings carry (sceneDoc's settings.video_style), if it's one that's here.
const vstInScene = (settings) => { const v = settings?.video_style, s = v && vstOf(v.id); return s ? { s, set: vstSettings(s, v.settings), seed: Number.isFinite(v.seed) ? v.seed : vstSeed("", "", 1) } : null; };

ADDONS[VST_ADDON] = {
  sceneSettings: (r, c) => { const v = vstForScene(r, c); return v ? { video_style: v } : null; },
  sceneFrames: (settings) => { const x = vstInScene(settings); return x ? x.s.frames?.(x.set) || 0 : 0; },
  sceneLook: (ctx) => { const x = vstInScene(ctx.settings); return x ? x.s.look?.(ctx, x.set, x.seed) || null : null; },
  styleField: (attr, own, aboveText) => vstStyleField(attr, own, aboveText),
  styles: () => vstList(),
  count: () => vstList().length,
};
