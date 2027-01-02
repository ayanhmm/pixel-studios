# Config files

Every outside web address the studio uses is in a config file, never in the code. All of them are JSON.
**Restart Pixel Studios after changing one.** A file that can't be used stops the start with a message naming the file
and the field.

## What is here

| Folder or file | What it is |
|---|---|
| `server/server.json` | `host` and `port`: the studio opens at `http://<host>:<port>/`. `requestsPerMinute` and `heavyRequestsPerMinute` (builds, generations, background removal): the most one caller may ask in a minute; 0 = no limit. `maxBodyBytes` (32 MB) and `maxUploadBytes` (8 GB): the most one request may send, beyond it the page asks (a pop-up) and on a yes sends it again if memory or disk has room; 0 = no limit. |
| `sites/<category>/<id>.json` | One built-in site of Connections each: its address, what it gives, its default limit and watermark areas. The fields: `sites/README.md`. |
| `features/feature-flags.json` | Which add-ons, and features inside add-ons, the person may have on (`"addons": {"<id>": true or false}`). False: off for good, as if its folder were missing; its switch in Site Settings → Developer tools → Feature flags can't be turned on. Not named: allowed. (2026-12-21) |
| `catalog/<kind>/<id>.json` | (2027-01-02) The built-in Catalog cards, one file each: `movements/`, `poses/`, `aspects/` (parts), `deliveries/` (Dialogue delivery), `sound-cues/` (Sound cues). Each has its `id` (the file's name), its fields as the Catalog shows them and an `"order"` number (smaller first). The studio marks them built in. An add-on's go in its own `resources/configs/catalog/`. The fields: `catalog/README.md`. |
| `addresses.json` (optional, none shipped) | `{"name": "value"}`: an address set here wins over an add-on's of the same name. |

`host`: any name ending in `.localhost` is this Mac (no setup). The studio still listens only on 127.0.0.1 and refuses
requests for any other name.

## Add-ons

An add-on keeps its own in `<its folder>/resources/configs/`, in the same shapes (`sites/…`, `addresses.json`, and the
Auto-pilot's `providers.json`), so taking the folder out takes them away. Where the studio and an add-on have the same
site id or address name, the studio's wins.

## Your own changes, kept apart from the app

A file in `user-data/configs/` with the same path as a shipped one replaces it (the whole file), for example
`user-data/configs/server/server.json` or `user-data/configs/sites/video/kling.json`. For an add-on, put it under
`user-data/configs/addons/<the add-on's path under user-additional-features/>/`, for example
`user-data/configs/addons/publishing/user-accessible-dashboards/instagram/addresses.json`. These folders aren't made by
the studio: create the ones you need.

(The tests use one more folder over all of these: `PIXEL_STUDIOS_CONFIGS`.)
