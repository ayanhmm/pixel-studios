# Publishing to YouTube: addresses

`addresses.json`: Google's sign-in addresses (`googleAuth`, `googleToken`, `googleRevoke`) and YouTube Data API v3's
(`youtubeScopes`, `youtubeApi`, `youtubeUpload`, `youtubeThumbnail`). Change them only if Google moves them.
`youtubeWatchUrl` and `youtubeShortsUrl` are the links to a video once it is up (`{id}` = the video's id).

Read at start with the studio's config files (the studio's wins for the same name or id). Restart Pixel Studios after a change.
The shapes, and how to keep your own changes in `user-data/configs/addons/…`: `src/main/resources/configs/README.md`.
