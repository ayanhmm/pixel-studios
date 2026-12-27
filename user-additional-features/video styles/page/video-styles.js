// ---- Video styles: what the add-on offers the studio (2026-12-27). The studio asks each add-on in ADDONS for
// sceneSettings (here: the scene's style and its settings, from the scene, else its template, else its video, else its
// project), sceneFrames (how many pictures a second its movement jumps in) and sceneLook (the style's look over the
// pictures), and the template editor under Camera → Video style asks for editorPane (its box), forDraft (what its preview
// draws with) and styleName. Without this add-on, or with the style left at None, scenes are drawn exactly as before.
const VST_ADDON = "video-styles";
// A scene's style as the scene drawing gets it: {id, settings (every one with a value), seed}, or null.
function vstForScene(r, c) {
  const p = typeof reelProject === "function" ? reelProject(r) : null;   // (its project as it was when its settings were kept, if they were)
  const t = c?.template_effective && typeof tplOf === "function" ? tplOf(c.template_effective) : null;   // (2026-12-27) a template may have one
  const picked = vstPicked(p, r, c, t), style = picked && vstOf(picked.id);
  if (!style) return null;
  const settings = vstSettings(style, picked.settings);
  return { id: style.id, settings, seed: vstSeed(r?.id, c?.id, settings.variation) };
}
// The style a scene's settings carry (sceneDoc's settings.video_style), if it's one that's here.
const vstInScene = (settings) => { const v = settings?.video_style, s = v && vstOf(v.id); return s ? { s, set: vstSettings(s, v.settings), seed: Number.isFinite(v.seed) ? v.seed : vstSeed("", "", 1) } : null; };

// (2026-12-28) a style made for 3D scenes changes only a scene with a 3D scene behind it; on any other it changes nothing
const vstFits = (s, content) => s.works !== "3d" || !!content?.stage3d;

ADDONS[VST_ADDON] = {
  sceneSettings: (r, c) => { const v = vstForScene(r, c); return v ? { video_style: v } : null; },
  sceneFrames: (settings, content) => { const x = vstInScene(settings); return x && vstFits(x.s, content) ? x.s.frames?.(x.set) || 0 : 0; },
  sceneLook: (ctx) => { const x = vstInScene(ctx.settings); return x && vstFits(x.s, ctx.content) ? x.s.look?.(ctx, x.set, x.seed) || null : null; },
  // (2026-12-28) a style made for 3D scenes: its plain values for whatever draws the 3D scene (the studio checks and passes them on)
  scene3dLook: (settings, content) => { const x = vstInScene(settings); return x && vstFits(x.s, content) ? x.s.look3d?.(x.set, x.seed) || null : null; },
  editorPane: (host, o) => vstEditorPane(host, o),
  forDraft: (st, above, ids) => vstForDraft(st, above, ids),
  styleName: (id) => (id === "none" ? "None" : vstOf(id)?.name || ""),
  // what the template editor's Camera → Video style → Instruction says; v = forDraft's {id, settings}, or null
  instruction: (v) => {
    const s = v && vstOf(v.id); if (!s) return "Video style: none.";
    const values = s.settings.map((x) => `${x.label}: ${x.type === "toggle" ? (v.settings[x.key] ? "on" : "off") : `${v.settings[x.key]}${x.unit ? " " + x.unit : ""}`}`);
    return `Video style: ${s.name}. ${s.what || ""}${values.length ? `\nIts settings: ${values.join("; ")}.` : ""}`;
  },
  styles: () => vstList(),
  count: () => vstList().length,
};
