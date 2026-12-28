// ---- Video styles → Cardboard Diorama (2026-12-28): a 3D scene as a cardboard world in a box. It gives plain values only (look3d):
// everything made of card (the 3D player's own surface; a part with a surface of its own keeps it, so one grain, never two), the colours
// pulled towards brown card, flat cut faces, a dark cut edge, one lamp over it and a card sky. The studio passes them to whatever draws the
// 3D scene (the 3D player's stage-style.js); nothing here draws or names that code. A scene without a 3D scene behind it is left as it is.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "cardboard-diorama",
  frames: (set) => vstMovement(set.movement),
  look3d(set, seed) {
    return { made: "card", facets: !!set.facets, tint: set.card, tint_mix: vstRound(set.brown / 100 * 0.6, 3), ink: vstRound(set.edges / 100, 3),
      spot: vstRound(set.lamp / 100, 3), light: 1.05, sky: set.sky, fps: vstMovement(set.movement), seed };
  },
});
