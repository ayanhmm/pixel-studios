# Dashboards, Instagram and YouTube

## Dashboards

Each platform has its own dashboard. **All publishing happens there.** (They're the **publishing add-on**, one folder per platform: see **Add-ons**.)

**How to:** to post a video, 1. add the account (**Dashboards → Instagram** or **YouTube → ＋ Add**), 2. tick it in the project (**Edit project → Publish to**), 3. build the video, 4. in the dashboard press **Upload**, or **⏰ Schedule…**. Posted it yourself instead? **Mark as posted** (this works without the add-on too).

- **Account menu** at the top: one button per Instagram account or YouTube channel (a dot shows its state: green connected, amber token expiring, red needs reconnecting, grey not connected), plus **＋ Add account / ＋ Add channel**, and for YouTube **⚙ Google app**. Pick an account and the rest of the page is about that account.
- **The account's card**: which projects publish to it (tick or untick them right there), its name in the studio, and (folded) its token or sign-in, **Test** and **Remove**.
- **Totals** for everything posted to that account (views, likes, comments, and for Instagram also reach, shares and saves) and **Refresh stats** for all of it.
- **The list**, with filters: *To post* (built and allowed there), *Posted*, *Uploading*, *Failed*, *Not built yet*, *Not suitable* (for example a landscape video on Instagram), *All*. You can filter by project and sort by newest, recently posted, most views, likes or comments, or title.
- **On each video:** its state; **Edit caption** (Instagram) or **Edit title, description and settings** (YouTube), starting from the project's templates, with **Reset to the project's template**; **Upload to Instagram/YouTube**, or **Try again** after a failure; **Build** if it isn't built; **Stats** and **View on …** once posted; and **Deleted there? Allow posting again** if you removed the post on the platform.
- **Mark as posted / Mark as not posted** (2026-11-30): posted a video there yourself? **Mark as posted** (with its link, if you like) records it, so it isn't offered for upload there again. A post marked by mistake (or deleted there) is put back with **Mark as not posted**. A video's **Publish** tab has the same buttons per account, and **Posted by hand → Mark as posted…** for a post made another way (another app, account or site, with where and a link): lists, filters and counts treat the video as posted.

Stats are fetched when you press the button, not automatically, and kept in the video's `publish/<platform>/<account>.json`.

### Several accounts, and which videos go where

- Add **as many Instagram accounts and YouTube channels as you like**, each from its dashboard's **＋ Add** button.
- Each **project** chooses where its videos may go: **Edit project → Publish to** has a checkbox per account (or tick projects on the account's card in the dashboard). **A video can only be uploaded to the accounts its project is ticked for**; others refuse.
- The first account you add on a platform is ticked for every project that has none yet. Later ones you tick yourself.
- Captions, titles and settings can differ per account: each account's list has its own **Edit caption / Edit title…** on every video.
- The video page and All generations show every account a video goes to, with its state; click one to open it in its dashboard.
- Removing an account unticks it everywhere; videos already posted there stay posted (and stay listed under that account until you remove them).

---

## Connect Instagram (about 15 minutes per account)

Instagram only lets outside apps post to **Business or Creator** accounts. That's free; switch in the Instagram app under Settings → Account type and tools. You do this setup yourself. Pixel Studios never asks for your Instagram password.

**The full step-by-step guide is in the studio under ⚙ ▾ → How to use → Connect Instagram** (the same text is in `user-additional-features/publishing/user-accessible-dashboards/instagram/docs/CONNECT-INSTAGRAM.md`), with what to do when a step looks different or fails. In short:

1. Make the Instagram account a **Creator** or **Business** account, and **link it to a Facebook Page** (Page → Settings → Linked accounts → Instagram).
2. Register as a Meta developer and **create an app** (use case **Other**, type **Business**; not "Manage messaging & content on Instagram").
3. In the **Graph API Explorer**, generate a token with `instagram_basic`, `instagram_content_publish`, `pages_show_list`, `pages_read_engagement` and `instagram_manage_insights`, ticking your Page and Instagram account.
4. Run `me/accounts?fields=name,instagram_business_account{id,username}` and copy the `id` inside `instagram_business_account` (it usually starts with **1784**). That's your **Instagram user ID**. Not the Page's own `id`, and not your Facebook user ID: the studio tells you if you did, and saves nothing until the ID and token work.
5. **Extend** the token to about 60 days in the **Access Token Debugger**.
6. In Pixel Studios: **Dashboards → Instagram → ＋ Add account** → name (optional), user ID, long token → **Add & test**.

For another account, link it to a Page and repeat steps 3–6 for it (the same Meta app can be used) and add it the same way. Each token is kept only in its `user-data/accounts/instagram/<account>.json`, readable only by your Mac user, and never shown on the page again. Replace each about every 60 days (paste the new one on the account's card → **Save & test**).

**Rules Instagram sets (checked against Meta's docs, 26 Nov 2026):**
- Up to 100 API posts per account in 24 hours (one part of Meta's docs still says 50, so stay under 50).
- Reels must be 3 seconds to 15 minutes and at most 300 MB. The studio checks this before uploading.
- Landscape videos aren't offered for Reels; send those to YouTube.
- It uses **Instagram API with Facebook Login** (`graph.facebook.com` and `rupload.facebook.com`), the only kind that can upload a video straight from your Mac.
- Upload steps: create a Reels container, send the file, check its status every 30 seconds for up to 5 minutes as Meta asks, then publish.
- **API version:** `graphVersion` in the Instagram publishing folder's `resources/configs/addresses.json` is `v26.0`. Meta switches off each version about two years after release. Raise it once a year; the changelog link is beside it.

---

## Connect YouTube (about 15 minutes once, then a minute per channel)

YouTube uploads go through Google's official YouTube Data API. You make a free "app" in Google Cloud that only you use, and sign in to it once. Pixel Studios never sees your Google password: you sign in on Google's own page.

1. Go to <https://console.cloud.google.com>, sign in with the Google account that owns your channel, and **create a project** (any name).
2. **APIs & Services → Library**: search for **YouTube Data API v3** and press **Enable**.
3. **APIs & Services → OAuth consent screen** (also called *Google Auth Platform*): choose **External**, fill in the app name and your email, and add yourself under **Test users**.
4. **Publish the app** (*Audience → Publish app*, or *Publishing status → In production*). **This matters:** while it stays in *Testing*, Google ends the sign-in every 7 days. Once published, Google shows "Google hasn't verified this app" when you sign in. That's expected for an app only you use: click **Advanced → Go to (your app)**.
5. **APIs & Services → Credentials → Create credentials → OAuth client ID → Application type: Desktop app**. Copy the **Client ID** and **Client secret**.
6. In Pixel Studios: **Dashboards → YouTube → ＋ Add channel** (the first time it asks for the **Google app**: paste both) → **Sign in with Google**. A Google tab opens: choose the account (or brand account) that owns the channel and allow. You come back to the studio, which says "connected to (your channel)".

**More channels:** **＋ Add channel** again and choose the other channel's account. All channels share the one Google app (and its 100 uploads a day); add each Google account under **Test users** while the app is in Testing. A channel is added only once Google's sign-in has worked and said which channel it is, so a cancelled or failed sign-in leaves nothing behind. Signing in to a channel that's already here just refreshes it. Reconnecting a channel's card with a *different* channel is refused (nothing changes): use **＋ Add channel** for that one. The Google app's secret is kept in `user-data/youtube-client.json` and each channel's sign-in in `user-data/accounts/youtube/<channel>.json`, readable only by your Mac user. **Remove channel** revokes its sign-in at Google and deletes it here.

**What YouTube does with your videos (checked against Google's docs, 26 Nov 2026):**
- **Shorts or normal video:** YouTube decides this from the video itself. A square or vertical video **up to 3 minutes** becomes a **Short**; wider (16:9) or longer videos are **normal videos**. The dashboard shows which one each video will be.
- **Visibility:** public, unlisted or private, set per project and per video. Google's docs say videos uploaded from unverified apps are not forced to private.
- **AI disclosure:** "Disclose as altered or synthetic content" is on by default. YouTube asks creators to disclose realistic AI-made content (for example realistic people, places or events that didn't happen). Turn it off for clearly unrealistic content such as cartoons.
- **Made for kids:** off by default. Turn it on if a project's videos are made for children.
- **Limits:** 100 uploads a day per Google Cloud project. Titles up to 100 characters, descriptions up to 5,000 bytes, tags up to 500 characters in total. `<` and `>` are removed, as YouTube requires. Videos over 15 minutes need a verified YouTube account.
- **Upload method:** resumable upload in 8 MB pieces. If the connection drops or YouTube has a hiccup, the studio asks YouTube how much arrived and carries on from there.

---
