# Publishing to Instagram (add-on)

The Instagram dashboard: accounts connected with a user ID and token, Reels, scheduling (the studio posts at the time)
and stats.

```
addon.json
resources/configs/addresses.json   Instagram's API addresses and Graph API version
docs/CONNECT-INSTAGRAM.md          the step-by-step guide (⚙ ▾ → How to use → Connect Instagram)
server/InstagramAddOn.java         the entry: the caption; project setting
server/web/, server/service/       adding and changing accounts, the guide; the Instagram Graph API (check, upload, stats)
server/api/, server/validation/    the account service's interface; checks
test/java/unit/                         unit tests
page/instagram.js                  its parts of the pages
```

## How to

**Connect an account:** follow the guide, then Dashboards → Instagram → ＋ Add account → user ID and token → Add & test.
Each account is kept in `user-data/accounts/instagram/`. Renew its token about every 60 days (the account's card → Save
& test). Raise `graphVersion` in `resources/configs/addresses.json` about once a year.
