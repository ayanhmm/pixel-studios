// ---- Video styles → Low Poly Neon 3D (2026-12-28): a 3D scene as a night of glowing lines. It gives plain values only (look3d): flat
// faces, the colours pushed towards a night blue, a neon edge, glowing floor lines and a dark sky. The studio passes them to whatever draws
// the 3D scene (the 3D player's stage-style.js); nothing here draws or names that code. A scene without a 3D scene behind it is left as it is.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "low-poly-neon-3d",
  frames: (set) => vstMovement(set.movement),
  look3d(set, seed) {
    const glow = set.glow / 100, dark = set.darkness / 100;
    return { facets: !!set.facets, tint: "#0c1030", tint_mix: vstRound(dark * 0.85, 3), rim: set.neon, rim_glow: vstRound(glow, 3),
      ...(set.grid ? { grid: set.grid_colour, grid_glow: vstRound(glow * 0.9, 3) } : {}), sky: set.sky, light: vstRound(1 - dark * 0.5, 2), fps: vstMovement(set.movement), seed };
  },
});
