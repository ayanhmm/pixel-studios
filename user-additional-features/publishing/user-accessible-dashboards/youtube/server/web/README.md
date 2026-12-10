# Publishing to YouTube: routes

The requests only YouTube has.

## Classes

- `YouTubeRoutes`: the Google app and signing channels in.
- `SignInPage`: the page Google sends the browser back to.

## Depends on

`api`, `service` (the sign-in page finishes a sign-in), publishing's `api`, and the studio's `config`, `http`, `store`, `util`.

## Used by

The root package.

## Tests

`src/test/java/pixelstudios/web/publishing/` (through the running studio).
