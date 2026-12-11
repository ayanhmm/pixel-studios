# Publishing to Instagram: addresses

`addresses.json`: Instagram's official API addresses (Instagram API with Facebook Login): `graphApi`, `graphUpload`,
`graphVersion`. Change them only if Meta moves them. Each Graph API version stops working about two years after release:
v26.0 came out 2026-07-29. Check <https://developers.facebook.com/docs/graph-api/changelog/versions> once a year and
raise `graphVersion`.

Read at start with the studio's config files (the studio's wins for the same name or id). Restart Pixel Studios after a change.
The shapes, and how to keep your own changes in `user-data/configs/addons/…`: `src/main/resources/configs/README.md`.
