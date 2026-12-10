# Publishing to Instagram: server

Instagram's side of publishing. Delete the platform's folder and the rest keeps working.

## Classes

- `InstagramAddOn`: the add-on's entry and its side of publishing: the caption, what can be a Reel, what the page sees of an account.

## Depends on

`service`, `validation`, `web`, publishing's `api` and `channel`, and the studio's `addons`, `config`, `http`, `store`, `util`, `videos`.

## Used by

The studio's add-on loader (named in `addon.json`); publishing, as a `Channel`.

## Tests

`src/test/java/pixelstudios/web/publishing/` (through the running studio).
