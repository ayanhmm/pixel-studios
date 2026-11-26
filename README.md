# Pixel Studios

A small website that runs only on your Mac. It brings your AI video sites (Kling, Seedance, PixVerse and 14 more, free or paid) into one place, and publishes the results to **Instagram Reels** and **YouTube** (Shorts and normal videos):

1. Write your idea once. Pixel Studios adds the project's fixed words around it, so every video in a project looks the same.
2. One click copies the full prompt and opens the video site. Paste it in, press Generate, then press Download.
3. Pixel Studios finds the new video by itself, checks which site it came from, and files it under that site and video. It cuts off the watermark strip and fits the clip to the project's shape: **vertical 9:16** (1080×1920) or **landscape 16:9** (1920×1080).
4. Join the clips into one video. Then, in **Dashboards**, upload it to Instagram and YouTube and follow its stats.

It's light: one small Java program (it keeps itself under 256 MB of memory and usually uses far less), plus ffmpeg for a few seconds while it crops or joins clips. It doesn't install anything else or run any AI on your Mac.

---

## Start it

Double-click **`start.command`** in Finder. The studio opens in your browser at <http://127.0.0.1:8765>.
(The first time, macOS may block it: right-click → Open → Open.)

Or from Terminal:

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios" && ./run.sh --open
```

To stop it, close that Terminal window or press `Ctrl+C`.

**Needs:** Java 21 or newer and ffmpeg. Both are already on this Mac. Elsewhere, install a JDK 21 (for example `brew install openjdk@21`) and `brew install ffmpeg`.

The first start (and the first start after the Java code changes) builds the app into `build/`, which takes a few seconds. There's nothing else to install: no libraries, no Maven.

Open the studio in **the browser where you're signed in to the video sites**, so they open with your account.

---

## The left column

| Section | What's there |
|---|---|
| **Home** | The front page (it opens first, and the logo at the top leads back to it): what the studio does, a few counts, and how to get started. |
| **Script inbox** | Video scripts written by an AI agent, waiting for you to read, change and turn into videos. |
| **Idea Board** | Notes for later: a title, text, links and pictures. Pin, colour-tag, search, and turn an idea into a video. |
| **All generations** | Every video from every project: where it is (script, in progress, built) and whether it's on Instagram and YouTube. Click a platform to jump to its dashboard. |
| **Projects** | Your projects. Each has one video site, one shape and one look. Make new videos here. |
| **Catalog → Video sites** | The 17 built-in sites plus your own. Add a site, mark it free or paid, or start a project from one. |
| **Dashboards → Instagram / YouTube** | Everything to do with that platform: an account menu at the top (as many accounts and channels as you like), connecting each one, what's ready to post, captions and titles, uploading, and stats. |
| **Instructions → How to use / For AI agents** | This guide, and the guide for AI agents (`AGENTS.md`), inside the studio, with contents and search. The agents page has a ready message to hand the job to an AI agent such as Claude Code, and a button to copy the whole guide. |

Click a group's header (**Projects**, **Catalog**, **Dashboards**, **Instructions**) to fold it away or open it again. The studio remembers which ones you closed. A closed header still shows its count, and a small blue dot when the page you're on is inside it.

**☰** (top left, or `⌘\`) hides the whole left column to give the page more room, and brings it back. On a wide window the studio remembers your choice; on a narrow one the column floats over the page and closes by itself once you pick a page.

**Cards fold like dropdowns.** On most pages each box (a site in the catalog, **New video**, **Videos in this project**, a video's **Clips** and **Final video**, the Idea Board's **New idea** box and each idea, and so on) has a ▸ in its heading: click the heading to fold the box away or open it again. The studio remembers this per kind of page. Catalog sites start folded, so the list stays short; open one to read about it.

**⚙ Settings ▾** (top right) is a small menu:
- **Storage…**: your data folder, the downloads inbox, extra folders to watch.
- **Appearance**: **◐ Auto** follows your Mac's light or dark appearance (the default), **☀ Light** and **☾ Dark** fix it. Your choice is remembered in the browser.
- **Autosave**: **Off**, or after **30 seconds**, **1 minute** (the default) or **5 minutes**.
- **How to use**: opens this guide.

### Saving

Small edits don't go to disk straight away: typing a video's title or script, a clip idea, a caption or YouTube title in a dashboard, pinning an idea, a picture caption, moving or adding a clip, ticking which accounts a project publishes to. The studio uses them at once, but saves them together, so the files and their kept versions aren't rewritten on every keystroke.

- **Save** (top right, or `⌘S`) shows how many changes are waiting, for example **Save (3)**, and turns into **Saved** once they're on disk.
- **Autosave** saves by itself once the oldest waiting change is that old. Turn it off in **⚙ Settings ▾** if you'd rather only save by hand.
- **Real actions save everything first**: *Create & start making clips*, *Save script for later*, *Save idea*, saving a project or site, building, uploading, importing a clip, deleting anything.
- Stopping the studio normally (Ctrl+C, or closing its Terminal window) saves what's waiting. Only a crash or a forced quit loses unsaved edits.
- Downloads being picked up, uploads, sign-ins and stats are always saved straight away.

### Loading

The page doesn't load everything at once. It keeps a short outline (titles, states, counts) and asks the studio every 2 seconds only *what changed*. The answer is tiny when nothing did. A video's clips, script and captions load when you open it (or open its **Edit** box in a dashboard), and an idea's full notes load when you press **Show all**. Searching the Idea Board searches the full notes. Long lists show 50 videos with **Show more**, and video previews load only when they scroll into view. The page checks less often after 5 idle minutes, and not at all while its tab is hidden.

---

## Where your data lives

**Everything you make is kept in one folder, `user-data/`, and nowhere else.** The rest of this folder is the app. Back up or move `user-data/` and you have moved all your work. Delete it and the studio starts fresh with the example projects.

Inside it, each thing has its own small file:

```
user-data/
  settings.json                    your choices: which folders to pick up downloads from
  accounts/instagram/<account>.json   one file per Instagram account: user ID, token, name (readable only by you, never versioned)
  accounts/youtube/<channel>.json     one file per YouTube channel: its sign-in, channel, name (readable only by you, never versioned)
  youtube-client.json              the Google Cloud app every channel signs in through (readable only by you, never versioned)
  projects/<project>.json          one file per project
  images/projects/                 project pictures (resized to 320 px, never versioned)
  ideas/<idea>.json                one file per idea on the Idea Board
  images/ideas/                    the Idea Board's pictures (at most 1600 px, never versioned)
  sites/<site>.json                one file per video site you added yourself
  reels/<title>--<id>/             one folder per video
      reel.json                    title, project, stage, clip order, build details
      script.md                    its script (voiceover, on-screen text, notes), plain text
      clips/<clip>.json            one file per clip: its idea, status and which videos belong to it
      cropped/<clip>.mp4           the clip fitted to the project's shape
      final.mp4                    the joined video
      publish/instagram/<account>.json   per Instagram account: its caption, upload state, link and stats there
      publish/youtube/<channel>.json     per YouTube channel: its title, description, tags, visibility, upload state, link and stats
  downloads/                       inbox: set your browser to download here (see below)
  downloads/<site>/<title>--<id>/  the original downloads, by site, then by video
      <video title> - clip <n>.mp4   (renamed when picked up; the site's own file name is kept in the clip's record)
  versions/<file path>/<time>.json the last 20 earlier versions of every file above (not the connection files)
```

- Every JSON file carries `"_v"` (format version) and `"_at"` (when it was written). Ids are random (`r-3f9a2c`, `c-k3f9q2`), so names never clash.
- Saving writes only the file that changed, and the old copy goes to `versions/` first. Get a version back by copying it over the file while the studio is stopped.
- A video's folders are named after its title when it is made, and keep that name even if you rename it.
- `.gitignore` keeps `user-data/` out of git.

**App files** (not your data): `src/main/java/pixelstudios/` (the server, in Java), `run.sh` and `start.command` (build and start), `static/` (the page), `defaults/projects/` (the example projects copied in on first start), `settings.txt`, `tests/` (the test suite), this README and `AGENTS.md`. `build/` holds the compiled app and can always be deleted.

---

## settings.txt: the site catalog and outside addresses

Every address outside your Mac that the app uses is in **`settings.txt`**, never in the code: the port, Instagram's and YouTube's API addresses, Google's sign-in addresses, and the **catalog of video sites**. Each site is one line:

```
site = Kling | https://app.klingai.com/global/ | About 66 free credits a day … watermark.
```

The 17 built-in sites: Kling, Seedance (Dreamina), PixVerse, Hailuo (MiniMax), Google Flow (Veo), Google Vids, Wan (Alibaba), Vidu, Krea, Leonardo, Pika, Luma Dream Machine, Runway, Higgsfield, Grok Imagine, Meta AI, Hedra.

**Adding your own site, free or paid:** **Catalog → Video sites → + Add your own site**. Give it a name and the address of the page where you make videos, and choose its **plan** (free, free + paid, or paid). A paid site works exactly like a free one; you just pay on the site itself. It's saved in `user-data/sites/`. The "extra download domains" box is only needed when a site serves its videos from a different domain than its address (see below). The free-plan notes come from late-2026 review sites; free plans change often, so check each site.

---

## Projects: one site, one shape, one look

Three examples come built in: Cinematic Nature (Kling), Anime Shorts (Seedance) and Funny Animals (PixVerse). A project holds:

- **Picture.** **Edit project → Choose a picture…** (or click the project's circle on its page). JPEG, PNG, HEIC from an iPhone, WebP or GIF; it's resized to 320 px and kept in `user-data/images/projects/`. It replaces the coloured dot in the left column. Without one, the project shows its first letter in its colour. Only project pictures are yours to set: the studio's own logo and the pictures for Home, All generations and the Idea Board are part of the app (in `static/`), not your data.
- **Video site.** Where its clips are made.
- **Shape.** **Vertical 9:16** goes to Instagram Reels, and to YouTube as a Short (if 3 minutes or less) or a normal video (if longer). **Landscape 16:9** goes to YouTube as a normal video. Changing the shape re-crops every clip in the project.
- **Style words before and after every prompt.** Keep these the same and every video in the project shares a look. You only type the idea, like "a fox crossing a frozen river".
- **Watermark crop.** How much (%) to cut from each edge. Look where the site puts its watermark (often a bottom corner) and cut that edge. The small picture shows what gets cut, in red. The clip is then filled back out to the project's shape, so cut as little as you can. After changing it, press **Re-crop** on each clip.
- **Instagram caption template** and **YouTube title, description, tags, visibility, category**, the **AI-content disclosure** and **made for kids**. `{title}` becomes the video's title and `{script}` its script. Each video starts from these; you can change any of them for one video in its dashboard.

> Some free plans' terms don't allow removing their watermark. Read the site's terms before you post cropped clips, especially if your page earns money.

---

## Making a video

1. Pick a project → **New video**. Type a title, an optional **script** (voiceover, on-screen text, notes), and one clip idea per line (most videos are 3–6 clips of 5 seconds). Then either:
   - **Create & start making clips**, or
   - **Save script for later**: keeps the title, script and clip ideas and starts nothing. Open it any time and press **Start making clips** (or **Back to script only** to park it again).
2. On a clip, click **Copy prompt & open Kling** (or whichever site). The site opens in a new tab with the full prompt on your clipboard.
3. On the site: paste (`⌘V`), choose the project's shape (9:16 or 16:9) if it has the option, generate, then **download** the video.
4. Back in the studio, the clip changes from *waiting* → *processing* → *ready* on its own.
   - You can start several clips at once.
   - Downloaded the video some other way? Use **or add a file…** on the clip (it copies the file in).
   - **↑ ↓** change the clip order.
5. When the clips are ready, click **Build**. They're joined in order into `final.mp4`. If you change clips afterwards, the page tells you to rebuild.
6. The video's page shows where it can go. Press **Open Instagram dashboard** or **Open YouTube dashboard** to post it.

### Where downloads go, and how the studio knows which site they're from

**Set your browser to download into the studio's inbox, `user-data/downloads/`.** In Chrome: Settings → Downloads → Location → Change… (**Settings → Storage… → Copy path** gives you the full path). Or turn on "Ask where to save each file" and pick that folder. You can add other folders to watch in **Settings → Storage…**.

**Each video is matched to its site.** Your Mac tags every downloaded file with where it came from (Finder → Get Info → "Where from"). When a new video lands in the inbox:

1. The studio reads that tag and finds the **waiting clip whose site it is**. A Kling download goes to the Kling clip even if a PixVerse clip has been waiting longer.
2. It moves the original to **`user-data/downloads/<site>/<video>/`**, and the clip shows *✓ Downloaded from Kling (app.klingai.com)*.
3. A video from a site **no waiting clip uses** (say a Canva export) is **left alone** in the inbox.
4. A video **with no tag** (rare) goes to the oldest waiting clip, marked *Source unknown, check it's the right video*. Turn that off in **Settings → Storage…** to make the studio skip untagged videos.

It only looks while a clip is *waiting*, only at video files (`.mp4 .mov .webm .m4v`) that appeared after you clicked *Copy prompt & open*, and never inside subfolders. If a site's downloads stay *waiting*, its videos probably come from another domain: check "Where from" in Get Info and add that domain to the site.

**Tip:** for voiceover, music or on-screen captions, open `final.mp4` in the free CapCut app first, then add the edited file back to a clip.

---

## Script inbox: scripts from an AI agent

Let an AI agent (such as Claude Code) write scripts, then decide yourself which become videos.

1. Open **Script inbox**. Under **Ask an AI agent for scripts**, pick the project and how many scripts you want, press **Copy message**, and paste it to your agent. It tells the agent where the rules are (`AGENTS.md`) and to only write into the inbox.
2. The agent's scripts appear in the inbox by themselves (within a couple of seconds), one card each: title, script, clip ideas, Instagram caption and YouTube text, plus the agent's **notes** (sources, doubts, questions). The left menu shows how many are waiting.
3. Read and change anything. Pick a **Project** if the agent didn't (or named one you don't have). **Save changes** keeps your edits in the script's file for later.
4. Then:
   - **Create & start making clips**: makes the video and starts it, like *Create & start making clips* in a project.
   - **Save as script for later**: makes a script-only video you can start later.
   - **Set aside**: you don't want it. Nothing is deleted: it moves to `user-data/agent-scripts/discarded/`.

   Made videos open straight away. The caption and YouTube text go to every account the project posts to (you can still change them per account in the dashboards). Used scripts move to `user-data/agent-scripts/done/`.

Nothing is created or posted until you press one of the Create buttons. An agent can also drop script files into `user-data/agent-scripts/` while the studio is closed; they'll be waiting next time.

## Idea Board

**Idea Board** (just under All generations) is a place for things you might make later.

- **Write an idea** in the box at the top: an optional title, notes (links become clickable), a colour, and optionally the project it's for. **Add pictures** with the button, by **dropping** them on the box, or by **pasting** a screenshot (⌘V). Press **Save idea**. The box keeps what you typed if the page refreshes.
- **Fonts and formatting** in the notes: the bar above the notes has **Font** (Sans-serif, Serif, Typewriter, Monospace, Handwriting, Marker, Display, Rounded, Elegant), **Size** (Small to Giant), **B** bold, **I** italic, **U** underline, **S** strike-through, **A** text colour, **ab** highlight, bullet and numbered lists, **🔗** link, and **Tx** to clear formatting. Select words, then press a button. **With nothing selected, Font and Size change the whole note.** ⌘B, ⌘I and ⌘U work too. Pasted text keeps the words but drops the source's formatting. The fonts are ones built into macOS, so nothing is downloaded.
- **Each idea is a card** showing its pictures (click one to see it large, with ← →), its notes, its project and date. **☆/★ pins** it to the top.
- **Edit** changes the title, notes, colour, project and pin, adds pictures, gives them captions or removes them.
- **Make a video** creates a **script-only** video in a project you pick: the idea's title becomes the video's title and its notes become the script. You can add clip ideas there too. Nothing is generated until you press **Start making clips** on the video. The card then links to the videos made from it.
- **Find ideas** with the search box (titles, notes and captions), the filters (Pinned, With pictures, Made into videos, Not used yet), a project, and the sort (recently changed, newest, oldest, title).

Pictures are shrunk to at most 1600 px (never enlarged) and kept in `user-data/images/ideas/`. HEIC from an iPhone works too. Deleting an idea deletes its pictures; videos made from it stay.

---

## Dashboards

Each platform has its own dashboard. **All publishing happens there.**

- **Account menu** at the top: one button per Instagram account or YouTube channel (a dot shows its state: green connected, amber token expiring, red needs reconnecting, grey not connected), plus **＋ Add account / ＋ Add channel**, and for YouTube **⚙ Google app**. Pick an account and the rest of the page is about that account.
- **The account's card**: which projects publish to it (tick or untick them right there), its name in the studio, and (folded) its token or sign-in, **Test** and **Remove**.
- **Totals** for everything posted to that account (views, likes, comments, and for Instagram also reach, shares and saves) and **Refresh stats** for all of it.
- **The list**, with filters: *To post* (built and allowed there), *Posted*, *Uploading*, *Failed*, *Not built yet*, *Not suitable* (for example a landscape video on Instagram), *All*. You can filter by project and sort by newest, recently posted, most views, likes or comments, or title.
- **On each video:** its state; **Edit caption** (Instagram) or **Edit title, description and settings** (YouTube), starting from the project's templates, with **Reset to the project's template**; **Upload to Instagram/YouTube**, or **Try again** after a failure; **Build** if it isn't built; **Stats** and **View on …** once posted; and **Deleted there? Allow posting again** if you removed the post on the platform.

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

1. In Instagram, switch to a **Creator** or **Business** account and **link it to a Facebook Page** (make a Page if you don't have one).
2. Go to <https://developers.facebook.com> → **My Apps → Create app** → choose **Business** (or the "Instagram / content management" use case). For posting to your own account, the app can stay in *Development* mode. No review is needed.
3. Open **Tools → Graph API Explorer**. Pick your app, click **Generate Access Token**, and allow these permissions:
   `instagram_basic`, `instagram_content_publish`, `pages_show_list`, `pages_read_engagement`, and `instagram_manage_insights` for stats. If your account is managed in Meta Business Manager, add `ads_read`.
4. Still in the Explorer, run `me/accounts?fields=instagram_business_account{id,username}`. Copy the **instagram_business_account id**, a long number. That's your **Instagram user ID**. It usually starts with **1784**. Don't use the Facebook Page's own `id` or your Facebook user ID: the studio tells you if you did, and saves nothing until the ID and token work.
5. The Explorer token expires in about an hour. Open **Tools → Access Token Debugger**, paste the token, and click **Extend Access Token**. That gives a token that lasts about **60 days**.
6. In Pixel Studios: **Dashboards → Instagram → ＋ Add account** → a name (optional), the user ID and the token → **Add & test**. Its button turns green and the card says "connected · @yourname".

For another account, repeat steps 1, 4 and 5 for it (the same Meta app can be used) and add it the same way. Each token is kept only in its `user-data/accounts/instagram/<account>.json`, readable only by your Mac user, and never shown on the page again. Replace each about every 60 days (paste the new one on the account's card → **Save & test**).

**Rules Instagram sets (checked against Meta's docs, 26 Nov 2026):**
- Up to 100 API posts per account in 24 hours (one part of Meta's docs still says 50, so stay under 50).
- Reels must be 3 seconds to 15 minutes and at most 300 MB. The studio checks this before uploading.
- Landscape videos aren't offered for Reels; send those to YouTube.
- It uses **Instagram API with Facebook Login** (`graph.facebook.com` and `rupload.facebook.com`), the only kind that can upload a video straight from your Mac.
- Upload steps: create a Reels container, send the file, check its status every 30 seconds for up to 5 minutes as Meta asks, then publish.
- **API version:** `graphVersion` in `settings.txt` is `v26.0`. Meta switches off each version about two years after release. Raise it once a year; the changelog link is in `settings.txt`.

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

## Tested how

Instagram and YouTube uploads, sign-in and stats were tested against stand-in servers that behave the way Meta's and Google's docs describe. That included an upload interrupted halfway, which resumed, and a forged sign-in link, which was refused. **They have not yet been tried with your real accounts.** Your first real post on each is the real test: if it fails, the video's row in the dashboard says why.

---

## Why it can't use the sites' "free API" or your cookies

The video sites' pages talk to private servers that only answer your logged-in browser. Pasting your cookies into Pixel Studios would hand it a full login to your account (anyone who copies that file can use your account), and the sites also check that requests come from their own page and a real browser. Getting around that means defeating their bot protection, which breaks their terms; accounts get banned and lose their free credits, and it breaks whenever the site changes. So Pixel Studios only uses the sites the normal way, in your browser, plus Instagram's and YouTube's official APIs.

## When something expires or fails

Problems show as **boxes under the top bar**, on every page. They stay until you close them (✕) or the problem is fixed:

| Box | What it means | What to do |
|---|---|---|
| ⛔ **Instagram / YouTube needs reconnecting** | The sign-in expired or was removed (Instagram tokens last about 60 days; a password change or removed access ends them sooner; YouTube sign-ins end after 7 days while your Google Cloud app is in *Testing*). Uploading and stats are paused, so nothing half-posts. | **Reconnect** opens the dashboard's connection box. Paste a new Instagram token, or press *Sign in with Google*. **Check again** re-tests the sign-in. |
| ⚠ **Your Instagram token is N days old** | It stops working at about 60 days. Shown from day 50. | **Renew token**: make a new one (Connect Instagram, steps 3 and 5) and paste it in. |
| ⛔ **Pixel Studios isn't responding** | The studio stopped, or the Mac was asleep. Changes can't be saved meanwhile. | Start it again with `start.command`; the box goes away by itself. |
| ⛔ *anything else* (an upload refused, a bad file…) | The action didn't happen; the box says why. Repeats are counted (×2). | Fix what it says and try again. |

The studio checks both sign-ins about 20 seconds after it starts and every 6 hours after, and also every time an upload or a stats fetch fails. So an expired sign-in usually shows up **before** you try to post. The dashboards show it too: the connection badge turns red ("needs reconnecting"), and the left column says "⚠ reconnect needed".

**Video site logins expire too** (Kling, PixVerse…). The studio can't see those, but if a clip has waited **15 minutes or more** for its download, the clip shows how long it has waited. It also suggests signing in on the site again, checking that the browser saves into the studio's downloads folder, or adding the file by hand.

---

## Problems

| Problem | Fix |
|---|---|
| Clip stays *waiting* | Is the browser saving into `user-data/downloads/`? The file must end in `.mp4`, `.mov`, `.webm` or `.m4v`. If the video sits in the inbox untouched, it came from a domain the site doesn't list: check Get Info → "Where from" and add it as an extra download domain. Or use **or add a file…**. |
| "Couldn't copy" | Click the grey prompt text, then copy it (it selects in one click). |
| The site didn't open | Your browser blocked the pop-up. Allow pop-ups for `127.0.0.1`. |
| Watermark still visible | Raise that edge's crop % in **Edit project**, then **Re-crop**. |
| "Instagram API 400: (code 190) …" | The token expired or was revoked. Make a new one (Connect Instagram, steps 3 and 5). |
| "Instagram API …: (code 10)" or "(code 200)" | A permission is missing. Generate the token again and tick all the permissions. |
| YouTube: "sign-in has expired" every week | Your Google Cloud app is still in *Testing*. Publish it (Connect YouTube, step 4), then sign in again. |
| YouTube: "redirect_uri_mismatch" | The client isn't a **Desktop app** client. Make a new one of that type (step 5). |
| YouTube: "access_denied" or "unverified app" | Sign in with the account you added as a test user, and click **Advanced → Go to (your app)**. |
| YouTube: "quotaExceeded" | You've used today's 100 uploads. It resets at midnight Pacific time. |
| A site is missing or moved | Edit its line in `settings.txt` and restart. |
| Page won't load | Is the Terminal window still open? Start it again with `start.command`. |
| Nothing starts, or "Operation not permitted" | macOS may ask whether Terminal (or java) may use files in your Desktop folder. Click **Allow**, or turn it on in System Settings → Privacy & Security → Files and Folders. |
| "javac: command not found" or Java errors on start | Install a JDK 21 or newer (`brew install openjdk@21`), then start again. |

Only this Mac can reach the studio (`127.0.0.1`). Requests from other websites are refused. The page can play your videos, but never reads your settings or connection files.
