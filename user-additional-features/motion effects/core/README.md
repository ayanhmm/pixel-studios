# core

What every motion effect shares. Page scripts in the studio's shared scope, loaded before the effects (the add-on is the
outer folder). Names start `mfx`/`MFX_`.

- `timing.js`: easings by name (`MFX_EASINGS`: Spring, Smooth, Gentle, Snappy, Back, Elastic, Bounce, Linear; `mfxEase`),
  `mfxBezier`, an analytic spring (`mfxSpring`), `mfxStagger` (delays for many parts, from the start, centre or end),
  `mfxTween` (keyframes), `mfxBake` (samples a frame function into `@keyframes` stops) and `mfxAnim` (the animation
  shorthand). `mfxNum` writes numbers with fixed decimals so output is the same every run.
- `geometry.js`: `mfxSmooth` (a curve through the points), `mfxAlong` (point and direction at a share of a path's
  length), `mfxUnwrap` (headings as one continuous turn), `mfxUpright` (a tilt that is never upside down and never flips), `mfxResample`, `mfxAlign` and `mfxBlendPts` (for morphing), `mfxPathD` (an SVG path).
- `registry.js`: `mfxRegister` and `MFX_EFFECTS` (effects loaded first wait in `MFX_WAITING`), `mfxPick` (a look by a saved
  name, own entries only); `mfxSceneText` chains the effects for one big text or caption group;
  `mfxCastPath`; `mfxKeyframes` names keyframes per scene; `mfxList` lists the effects for the Catalog and agents.
