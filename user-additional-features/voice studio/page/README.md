# Voice studio: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope).

- `studio/open.js`: opening the studio, undo
- `studio/takes.js`: waveforms and takes
- `studio/recording.js`: recording
- `studio/polish.js`: the Clean, Voice, effects and Finish tabs
- `studio/wiring.js`: its buttons
- `studio/save.js`: hearing, saving, a voice card's effects
- `music-beds.js`: music beds
- `studio/backing.js`: (2026-12-30) backing music on the Recording page: played and timed on one audio clock
- `music-bed-beat.js`: (2026-12-30) the music bed's beat grid and each part's loudness
- `music-bed-tune.js`: (2026-12-30) the music bed's tune grid, which writes the ABC text
- `sound-player.js`: the play button with its wave, and the sliders, both used by the two windows below
- `equaliser.js`: the equalisers' list and menus, the filters, listening live
- `equaliser-curve.js`: the curve you drag, the parts of a sound in words, the picked point's panel (also in the Finish tab)
- `equaliser-window.js`: the 🎚 Equaliser window
- `equaliser-suggest.js`: which equaliser suits these voices: measured side by side, each with a play button
- `equaliser-catalog.js`: Catalog → Audio → Equaliser: the equalisers as cards, heard on your own sounds (2026-12-29)
- `voice-tuning.js`: the voice tunings: the list, hearing one on a sound, the picker and the window
- `voice-tuning-catalog.js`: Catalog → Audio → Voice tuning: the tunings as cards (2026-12-31)
- `sound-layers.js`: a sound effect's layers: their pictures and sliders
- `sound-recipes.js`: the Make a sound effect window
- `sound-tools.css`: the looks of both windows
- `sfxr.js`: sfxr sounds; registers the add-on
