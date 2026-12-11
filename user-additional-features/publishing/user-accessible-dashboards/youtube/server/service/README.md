# Publishing to YouTube: the work

Talking to YouTube and keeping its accounts.

## Classes

- `YouTube`: the YouTube Data API: upload, thumbnail, stats.
- `YouTubeSignIn`: signing in with Google, and calling it as the signed-in channel.
- `YouTubeAccountServiceImpl`: saves the Google app; gives the sign-in address.
- `YouTubeSettings`: its addresses in `resources/configs/addresses.json`.

## Depends on

`api`, `validation`, publishing's `api` and `channel`, and the studio's `config`, `http`, `store`, `util`, `videos`.

## Used by

The root package and `web`.

## Tests

`youtube/test/java/unit/`; anything that reaches YouTube: `src/test/java/pixelstudios/web/publishing/` (through the running studio).
