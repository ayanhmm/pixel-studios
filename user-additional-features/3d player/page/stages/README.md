# 3D scenes: the player

Plays a 3D scene: a land, a cast walking and talking on it, and the camera's shots with cuts between them. The maker (`user-accessible-features/3d scenes`) makes them; this folder plays them everywhere, so a video keeps working without the maker.

- `stage-data.js`: what a 3D scene is made of (`st3Clean` makes one whole and safe), when a word is said (`st3Said`), what the player needs to play it (`st3Play`) and the box a scene's background gets (`st3Backdrop`). (2026-12-28) A play also carries the saved materials it names (`surfaces`, from `st3SavedSurfaces`), and the backdrop lists their map pictures, so a render packs them.
- `stage-ground.js`: where one can stand and walk: free ground, its height, and the way round houses and trees.
- `stage-movers.js`: things that move by themselves (go, fly, spin, hop, grow, fall over, appear): where one is at a moment.
- `stage-rides.js`: riding: the rider's place is the carrier's place with a seat on top (measured on the model); who carries is planned before who rides.
- `stage-props.js`: things people use: who holds which, when (`st3Carry`), where each one is at a moment (`st3Things`), and the arms that carry them.
- `stage-gestures.js`: what a body does beyond walking: sit, lie, bow, jump, point, shake the head, and where the head looks.
- `stage-actors.js`: when each step happens, where somebody is and faces at a moment, and how their body stands.
- `stage-effects.js`: fire, smoke, confetti and the like: many small flat pictures, each worked out from the moment alone.
- `stage-sounds.js` (2026-12-28): when each step's, thing step's and effect's sound plays (`st3Sounds`), on the same schedule as the picture; its movement's own sounds, a chosen one (looped with soft ends for walks, rides, things that move and fire) or none; the suggestions (`st3SoundHints`). Only for a scene with `sounds: true`.
- `stage-lens.js`: how a shot is filmed: a soft background, colours, light rays from the sun (2026-12-27), live corner shading from the depth it already has (2026-12-28), circling, leaning, hand-held, and melting into the next shot. A shot without them is drawn exactly as before.
- `stage-style.js` (2026-12-28): a video style for 3D scenes, given as plain values with the scene's backdrop (`look`): `st3StyleOf` keeps only what it knows (`facets` flat faces; `tint`+`tint_mix`, `pastel`, `ink` darker edges, `rim`+`rim_glow` a glowing edge, `grid`+`grid_glow` lines on the floor, `light` 0.2–2, `sky`, `made` paper/card/felt, `fps` 10 or 15, `seed`; over the drawn picture `pixels` 60–480, `shades` 2–32, `spot` a lamp, `curtain` stage curtains; `bob` the cast bobbing), `st3Styled` puts it on the built scene (a land or thing with its own Surface keeps it), `st3StyleTime` steps the time, `st3StyleBob` bobs the cast and `st3StyleOver` draws the pixels, lamp and curtains on the canvas above the picture (where rain is drawn). None, or nothing usable, draws the scene as before.
- `stage-play.js`: `st3Stage` builds it and answers `show(t)`; `PS3D.mountLands` plays the ones in the studio's previews, `PS3D.stillLands` holds them at one moment as still pictures (a cover), `PS3D.bootLands` the one in a scene being rendered. (2026-12-28) `st3KeepSurfaces` adds a play's saved materials to the list of pictures where it lacks them (a render has none).

**A scene that carries on** (`bg.same`): the words it gets are those of every scene it plays through, on its own clock (0 = where it began), and `from` says how far it has played. So a cue has one moment, whichever of the scenes is drawn.

**Everything follows from the time alone** (no randomness, nothing kept from the frame before), so a preview and a render are the same picture and any moment can be drawn first.

**A name that only the studio's page has must not be used while these files, or a land's own scripts, load**: `server/service/LandPacker.java` puts them alone into a scene being rendered, and one missing name leaves a still picture. A page check (`selftest/scenes-3d.js`) starts them alone.

A 3D scene is kept as `scene3d` on a picture of the library (see `docs/creation-context/data-and-names.md`); the picture is one moment of it.
