# Config files

This add-on's own config files, read at start with the studio's (see the studio's `src/main/resources/configs/README.md`). They go when the add-on goes.

- `lists/`: its entries in the lists the page and the server share. `sound-parts.json` (2027-01-02): the names of its instruments (`instruments`) and sound sources (`sources`), `{id, name, about}` each, as the page shows them; the ids are the ones the server plays (`api/Moods`, `api/RecipeFormat`), and each one's picture stays in the page, found by its id.
- `catalog/<kind>/<id>.json` (2027-01-02): its built-in Catalog cards, one file each, read by the studio with its own (`config/CardFiles`): `equalisers/` (the ready-made equalisers; `order` keeps the order they are shown in).
  `music-moods/` (2027-01-02: the music beds' moods: `name`, `about`, `key` (a note name), `tempo`, `instruments`, `scale` and `chords` (notes above the key), `chord_bars`, `tabla` (its pattern), `reverb`, `tabla_volume`, `piano_density`, `deep_piano_bars` (the piano's bars an octave lower), `beat` (a ready beat's id, or null); read by `dao/MoodCards`).
  `sound-starters/` (2027-01-02: the ready recipes a sound effect starts from: `name`, `about`, `recipe` (the same as a saved recipe, with its `seed`, so it sounds the same every time); read by `validation/ReadySounds`).
  `voice-tuning/` (the ready-made voice tunings of Catalog → Audio → Voice tuning: `name`, `picture` (an emoji shown before it), `voice` (the settings that differ), `description`, `tags`; sent to the page with yours by GET voice-studio/voices, as `ready`).
