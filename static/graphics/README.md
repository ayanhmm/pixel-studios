# graphics

Every picture of the studio itself (2027-01-02, moved here without changing a file). The server still answers the old addresses (`/logo.svg`, `/icons/…`, `/guide/…`, `/template-samples/…`, `/site-logos/…`, `/brand/…`): it sends the browser on to the new one (`src/main/resources/configs/lists/old-addresses.json`, `web/OldAddresses.java`), so a picture saved in a template or bookmarked keeps working. `GraphicsTest` fails on a picture the code, a config or the guide names that isn't here.

| Folder | What | Format and size |
|---|---|---|
| `brand/` | the studio's logo: `logo.svg` (the page's and the browser tab's picture, the guide's Home) | SVG, square; `pixelstudios-avatar.png` 1080 × 1080 PNG |
| `app-icons/` | the pictures of the studio's pages, in the left menu, the tabs and the agents' avatars (by name: `images` is `app-icons/images.svg`) | SVG, 64 × 64 |
| `guide/` | the guide's pictures and short screen recordings (`docs/guide/` writes them `../../static/graphics/guide/<file>`, so GitHub shows them too); a recording's `-poster.jpg` is shown before it plays | JPG 1280 × 800 to 1440 × 900 (screens), SVG drawings, MP4 |
| `template-samples/` | the stand-in characters, place and things a template shows before it has its own | SVG: characters and things 200 × 200 or 200 × 400, the place 1080 × 1920 |
| `site-logos/` | the logo of one connection (a site, an API, a model), named in its config (`"logo": "kling"` is `site-logos/kling.png`) | PNG, 128 × 128 (a few 128 × 124) |
| `company-logos/` | a company's logo that several connections show, kept once (`google.png`, `hugging-face.png`) | PNG, 128 × 128 |

Logos: a connection names its logo by a short name (small letters, numbers and dashes). The one shared lookup (`connections.Logos`) looks in this order: the owner's own icon, an installed add-on's `logos/`, `company-logos/`, `site-logos/`, then what it did before (a model on this computer's own picture). A logo stays its owner's trademark: only ever used to say whose it is, never changed; new ones only from the company's own site or press page.

## Kept once (2027-01-02)

Logos that were exactly the same file under several names are kept once; each connection's config names the one kept, and the old address of a removed copy is sent on to it:

- `company-logos/hugging-face.png`: was `hugging-face-spaces-api.png`, and the same file as audiobox-aesthetics, background-removal-not-lain, background-remover-in-the-browser, birefnet, bria-rmbg-2-0, clipscore, hpsv2, imagereward, pickscore, rembg, vbench-leaderboard, video-background-removal, videoscore-2 and vqascore
- `company-logos/google.png`: was `youtube-audio-library.png`, and the same file as google-vids and the online models' and locally hosted models' `logos/google.png`
- `site-logos/capcut.png` (also capcut-captions), `kapwing.png` (kapwing-templates, kapwing-subtitler), `google-flow-veo.png` (google-flow-images), `creatomate.png` (creatomate-api), `krea.png` (krea-images), `meta-ai.png` (meta-ai-images), `canva-magic-media.png` (canva-background-remover), `shotstack.png` (shotstack-api)

## Not used (2027-01-02, kept)

- `brand/pixelstudios-avatar.png`: nothing names it
- `template-samples/thing-flute.svg`: nothing names it
