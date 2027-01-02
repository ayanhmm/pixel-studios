# Config files

This add-on's own config files, read at start with the studio's (see the studio's `src/main/resources/configs/README.md`). They go when the add-on goes.

- `lists/`: its entries in the lists the page and the server share.
- `catalog/<kind>/<id>.json` (2027-01-02): its built-in Catalog cards, one file each, read by the studio with its own (`config/CardFiles`): `equalisers/` (the ready-made equalisers; `order` keeps the order they are shown in).
  `voice-tuning/` (the ready-made voice tunings of Catalog → Audio → Voice tuning: `name`, `picture` (an emoji shown before it), `voice` (the settings that differ), `description`, `tags`; sent to the page with yours by GET voice-studio/voices, as `ready`).
