// ---- Video styles → Hand Puppet Theater (2026-12-28): a 3D scene as a hand-puppet show. It gives plain values only (look3d): the cast
// bobbing like puppets, everything made of felt (the 3D player's own surface; a part with its own keeps it), one stage lamp, warm colours,
// stage curtains and a dark back cloth. The studio passes them to whatever draws the 3D scene (the 3D player's stage-style.js); nothing here
// draws or names that code. A scene without a 3D scene behind it is left as it is.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "hand-puppet-theater",
  frames: (set) => vstMovement(set.movement),
  look3d(set, seed) {
    return { ...(set.felt ? { made: "felt" } : {}), ...(set.curtains ? { curtain: set.curtain } : {}), bob: vstRound(set.bob / 100, 3), spot: vstRound(set.spot / 100, 3),
      tint: "#ffb070", tint_mix: vstRound(set.warmth / 100 * 0.35, 3), light: 0.9, sky: set.sky, fps: vstMovement(set.movement), seed };
  },
});
