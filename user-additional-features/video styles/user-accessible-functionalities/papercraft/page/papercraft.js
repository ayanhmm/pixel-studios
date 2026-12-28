// ---- Video styles → Papercraft (2026-12-28): a 3D scene as a model folded from paper. It gives plain values only (look3d): what
// everything is made of (paper or card, the 3D player's own surfaces; a part with a surface of its own keeps it, so there is one grain,
// never two), folded faces, soft colours, a cut edge, the light and a paper sky. The studio passes them to whatever draws the 3D scene
// (the 3D player's stage-style.js); nothing here draws or names that code. A scene without a 3D scene behind it is left as it is.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "papercraft",
  frames: (set) => vstMovement(set.movement),
  look3d(set, seed) {
    return { made: set.paper === "Card" ? "card" : "paper", facets: !!set.facets, pastel: vstRound(set.soft / 100, 3), ink: vstRound(set.edges / 100, 3),
      light: vstRound(set.light / 100, 2), sky: set.sky, fps: vstMovement(set.movement), seed };
  },
});
