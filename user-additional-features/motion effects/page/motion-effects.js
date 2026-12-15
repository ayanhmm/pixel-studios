// ---- Motion effects: what the add-on offers the studio (2026-12-12). The studio asks each add-on in ADDONS for
// sceneText (big text and captions as a scene is drawn) and castPath (a cast member's path as a curve); here both come
// from the effects that registered (core/registry.js). Without this add-on, or with every effect set to None, scenes
// are drawn exactly as before.
ADDONS["motion-effects"] = {
  sceneText: (ctx, part, info) => mfxSceneText(ctx, part, info),
  castPath: (path, route, at, o) => mfxCastPath(path, route, at, o),
  castPathFields: () => MFX_EFFECTS.some((e) => e.castPath),   // (the path panel shows Smooth curve and Turns along the way)
  effects: () => mfxList(),
};
