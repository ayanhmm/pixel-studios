# Publishing (add-on)

Everything about posting finished videos: the dashboards, accounts, uploading, scheduling, stats and sign-in checks. The
platforms are folders of their own in `user-accessible-dashboards/` (`youtube/`, `instagram/`). A folder only loads from
its proper place; put elsewhere it's ignored.

```
addon.json                         "holds": "user-accessible-dashboards"
server/PublishingAddOn.java        the entry (the folders below are in server/; each has a README)
server/web/                        the routes every platform shares (upload, schedule, forget, stats, rename, test, remove, check)
server/service/                    uploading, stats, scheduled posts, sign-in checks, accounts
server/channel/                    Channel = what a platform folder must give; what it may call here
server/api/, server/validation/    the services' interfaces; checks
test/java/unit/                         unit tests
page/dashboards.js                 the dashboards and their accounts
page/dashboard-rows.js             one video's row on a dashboard
page/publishing.js, publishing.css sign-ins and the posting places on videos, projects and Edit project
user-accessible-dashboards/        one folder per platform
```

## How to

- **Post a video:** Dashboards → the platform → ＋ Add the account; tick it in Edit project → Publish to; build the video;
  Upload, or ⏰ Schedule… (the studio must be running then, except YouTube's own "private until then").
- **Remove publishing, or one platform:** stop the studio, take this folder (or the platform's) out, start with
  `./run.sh`. The Dashboards entries stay and say "Publishing cannot connect. Ask the administrator."; Mark as posted,
  thumbnails and posting history keep working; schedules that come due are marked failed with those words.
- **Put it back:** the folder into the same place, then `./run.sh`.

## Kept elsewhere

Sign-ins stay in the studio's `user-data/accounts/` and `user-data/youtube-client.json` (an agreed exception to an
add-on keeping its data in its own folder), and each video's records in its `publish/<platform>/<account>.json`. The
studio itself keeps the platforms' ids and names, the account files, posting history, Mark as posted, thumbnails, the
caption and hashtag library and the clock for scheduled posts.

## Adding a platform

The studio knows the platforms by id and name (`Store.PLATFORMS`, `Accounts`, the page's `PLAT`), so a new one needs a
line there as well as a folder here with `addon.json` (id `publishing-<platform>`), a server class implementing
`AddOns.Server` and `channel.Channel` (publishing's `server/channel/`), and a page script registering `ADDONS["publishing-<platform>"]`.
