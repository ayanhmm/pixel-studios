// ---- Motion effects: what the add-on offers the studio (2026-12-12). The studio asks each add-on in ADDONS for
// sceneText (big text and captions as a scene is drawn) and castPath (a cast member's path as a curve); here both come
// from the effects that registered (core/registry.js). Without this add-on, or with every effect set to None, scenes
// are drawn exactly as before.
ADDONS["motion-effects"] = {
  sceneText: (ctx, part, info) => mfxSceneText(ctx, part, info),
  castPath: (path, route, at, o) => mfxCastPath(path, route, at, o),
  // a setting whose choices are this add-on's Catalog cards: its page, and the cards there (the "from the Catalog" button, ui/catalog-button.js)
  settingCards(key) {
    const e = mfxList().find((x) => x.looks.some((l) => Object.hasOwn(l.settings, key)));
    return e ? { page: `motion-effects/${e.id}`, name: e.name, pic: e.pic, cards: e.looks.map((l) => l.name), what: "Play each one there, or make a title text block of your own with it." } : null;
  },
  castPathFields: () => MFX_EFFECTS.some((e) => e.castPath),   // (the path panel shows Smooth curve and Turns along the way)
  effects: () => mfxList(),
};
