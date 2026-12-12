# Publishing to YouTube (add-on)

The YouTube dashboard: channels signed in with Google, Shorts and normal videos, custom thumbnails, scheduling (the
studio's, or YouTube's own "private until then") and stats.

```
addon.json
resources/configs/addresses.json   Google's sign-in and YouTube's API addresses, and the links to a posted video
server/YouTubeAddOn.java           the entry: title, description and settings; project settings
server/web/, server/service/       the Google app and signing in; the YouTube Data API (upload, thumbnail, stats)
server/api/, server/validation/    the account service's interface; checks
test/java/unit/                         unit tests
page/youtube.js                    its parts of the pages
```

## How to

**Connect a channel:** make a free Google Cloud app once (the studio's How to use → Connect YouTube, `docs/guide/11-publishing.md`), then Dashboards →
YouTube → ＋ Add channel → Sign in with Google. The Google app is kept in `user-data/youtube-client.json` and each
channel's sign-in in `user-data/accounts/youtube/`.
