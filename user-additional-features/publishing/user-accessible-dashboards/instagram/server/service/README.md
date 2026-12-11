# Publishing to Instagram: the work

Talking to Instagram and keeping its accounts.

## Classes

- `Instagram`: the Instagram Graph API: check, upload, stats.
- `InstagramAccountServiceImpl`: saves an account; a new one only once its ID and token work.
- `InstagramSettings`: its addresses in `resources/configs/addresses.json`.

## Depends on

`api`, `validation`, publishing's `api` and `channel`, and the studio's `config`, `http`, `store`, `util`, `videos`.

## Used by

The root package; `web` through `api`.

## Tests

`instagram/test/java/unit/`; anything that reaches Instagram: `src/test/java/pixelstudios/web/publishing/` (through the running studio).
