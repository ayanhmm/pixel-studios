# core

What every video style shares. Page scripts in the studio's shared scope, loaded before the styles. Names start `vst`/`VST_`.

- `seeded.js`: `vstHash` and `vstNumbers` (numbers from a seed, the same every run), `vstRound`, `vstFrameLoop` (one held
  keyframe per frame, so a pattern changes every picture), `vstSvgUrl`, `vstGrainImage` and `vstPaperImage` (grain and
  paper as small SVG pictures made in code), `vstCaptionEdge` (a dark edge that keeps white captions readable on a light
  look: every light style adds it) `vstBackgroundLeft` (how much of the background stays: at least three quarters
  when it is a 3D scene, since its people are in it) and `vstOutline` (a thin outline round a cut-out picture).
- `pixels.js`: `vstPixels` (square pixels and few colours as three SVG filters sized in parts of the picture, one
  each for wide, square and tall pictures, picked by the scene frame's container query) and `vstLevels`/`vstLevel` (the few shades, each near the middle of what it stands for); for Pixel Art
  and Dark Pixel Grunge.
- `registry.js`: `vstRegister` and `VST_STYLES` (styles loaded first wait in `VST_WAITING`), `vstList` (each style's
  `addon.json` merged with what it registered, in `order`), `vstOf`, `vstSettings` (saved settings checked and filled
  from the defaults), `vstPicked` (scene, then template, then video, then project; "none" is off), `vstMovement` and `vstSeed`.
