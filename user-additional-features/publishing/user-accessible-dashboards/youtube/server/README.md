# Publishing to YouTube: server

YouTube's side of publishing. Delete the platform's folder and the rest keeps working.

## Classes

- `YouTubeAddOn`: the add-on's entry and its side of publishing: title, description and settings, project settings, the thumbnail.

## Depends on

`service`, `validation`, `web`, publishing's `api` and `channel`, and the studio's `addons`, `http`, `store`, `util`, `videos`.

## Used by

The studio's add-on loader (named in `addon.json`); publishing, as a `Channel`.

## Tests

`src/test/java/pixelstudios/web/publishing/` (through the running studio).
