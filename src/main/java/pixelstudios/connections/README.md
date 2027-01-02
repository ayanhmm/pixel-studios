# Sites outside the studio

What the studio keeps about outside sites: their settings, limits and icons, and the record of posts.

## Classes

- `Sites`: each site's limit, how much was used, and its icon.
- `SiteSettings`: the owner's own settings of a site.
- `KeysFile`: every connection's key in one owner-only file, `user-data/keys/keys.json` (2027-01-01): Auto-pilot's providers (`autopilot/<id>`), online models (`online-models/<id>`) and any later one ask it; an add-on's older file of keys is moved in once, at start.
- `UsageNotes`: a connection's usage notes: the owner's own, else the built-in ones (sites, models on this computer and AI providers all use it).
- `SiteFilesImpl`: where a site's record is, for other features (`api.SiteFiles`).
- `Posts`: records of posting, uploads cut off by a quit, and the clock for scheduled posts.

## Depends on

`addons`, `config`, `connections.api`, `store`, `store.dao`, `util`.

## Used by

`app`, `connections.service`, `connections.validation`, `videos`, `web`. Add-ons: `addons.autopilot`, `addons.onlinemodels`, `addons.publishing`.

## Tests

API tests: `src/test/java/pixelstudios/web/connections/` (`SitesTests`, `SiteUsageTests`); scheduling is in `src/test/java/pixelstudios/web/publishing/` (`ScheduleTests`). Unit tests: `src/test/java/pixelstudios/connections/` (`KeysFileTest`), `…/service/` and `src/test/java/pixelstudios/connections/validation/`.

Sub-packages: `api` (what can be asked), `validation` (checks), `service` (carrying it out).
- `Logos` (2027-01-02): a connection's picture: the owner's own icon, else the logo its config names (`AddOns.logo`: an add-on's `logos/`, then `static/graphics/company-logos/`, `site-logos/`), else a model on this computer's own.
