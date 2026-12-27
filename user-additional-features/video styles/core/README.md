# core

What every video style shares. Page scripts in the studio's shared scope, loaded before the styles. Names start `vst`/`VST_`.

- `seeded.js`: `vstHash` and `vstNumbers` (numbers from a seed, the same every run), `vstRound`, `vstFrameLoop` (one held
  keyframe per frame, so a pattern changes every picture), `vstSvgUrl`, `vstGrainImage` and `vstPaperImage` (grain and
  paper as small SVG pictures made in code).
- `pixels.js`: `vstPixels` (square pixels and few colours as three SVG filters sized in parts of the picture, one
  each for wide, square and tall pictures, picked by the scene frame's container query) and `vstLevels`; for Pixel Art
  and Dark Pixel Grunge.
- `registry.js`: `vstRegister` and `VST_STYLES` (styles loaded first wait in `VST_WAITING`), `vstList` (each style's
  `addon.json` merged with what it registered, in `order`), `vstOf`, `vstSettings` (saved settings checked and filled
  from the defaults), `vstPicked` (scene, then template, then video, then project; "none" is off), `vstMovement` and `vstSeed`.
