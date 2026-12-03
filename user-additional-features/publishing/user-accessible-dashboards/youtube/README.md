# Publishing to YouTube (add-on)

The YouTube dashboard: channels signed in with Google, Shorts and normal videos, custom thumbnails, scheduling (the
studio's, or YouTube's own "private until then") and stats.

```
addon.json
settings.txt                       Google's sign-in and YouTube's API addresses, and the links to a posted video
server/YouTubeAddOn.java           title, description and settings; project settings; the Google app; signing in
server/YouTube.java                the YouTube Data API: sign-in, upload, thumbnail, stats
page/youtube.js                    its parts of the pages
```

## How to

**Connect a channel:** make a free Google Cloud app once (the studio's README → Connect YouTube), then Dashboards →
YouTube → ＋ Add channel → Sign in with Google. The Google app is kept in `user-data/youtube-client.json` and each
channel's sign-in in `user-data/accounts/youtube/`.
