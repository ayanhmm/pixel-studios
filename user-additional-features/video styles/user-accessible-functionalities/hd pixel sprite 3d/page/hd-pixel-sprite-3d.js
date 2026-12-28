// ---- Video styles → HD Pixel Sprite 3D (2026-12-28): a 3D scene as a modern pixel game. It gives plain values only (look3d): how many big
// pixels down the picture, how many shades of each colour, a dark outline, the light and a sky. The studio passes them to whatever draws the
// 3D scene (the 3D player's stage-style.js), which makes its pixels itself: this style adds no pixel filter of its own, so there is only
// ever one. Nothing here draws or names that code. A scene without a 3D scene behind it is left as it is.
(globalThis.vstRegister || ((s) => (globalThis.VST_WAITING ||= []).push(s)))({   // (see core/registry.js)
  id: "hd-pixel-sprite-3d",
  frames: (set) => vstMovement(set.movement),
  look3d(set, seed) {
    return { pixels: Math.round(set.pixels), shades: Math.round(set.shades), ink: vstRound(set.outline / 100, 3), light: vstRound(set.light / 100, 2),
      sky: set.sky, fps: vstMovement(set.movement), seed };
  },
});
