# Testing, limits and problems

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


**The studio's log.** What the studio writes in its terminal is also kept in `user-data/logs/studio.0.log`, with the time of each line (older lines move to `studio.1.log` and `studio.2.log`). It helps when something went wrong while the terminal was closed. For more detail, add `"log_level": "debug"` to `user-data/configs/server/server.json` and restart; `"warn"` or `"error"` keep it shorter. The default is `"info"`.
---

## Problems

| Problem | Fix |
|---|---|
| Clip stays *waiting* | Is the browser saving into `user-data/downloads/`? The file must end in `.mp4`, `.mov`, `.webm` or `.m4v`. If the video sits in the inbox untouched, it came from a domain the site doesn't list: check Get Info → "Where from" and add it as an extra download domain. Or use **or add a file…**. |
| "Couldn't copy" | Click the grey prompt text, then copy it (it selects in one click). |
| The site didn't open | Your browser blocked the pop-up. Allow pop-ups for `pixelstudios.localhost`. |
| Watermark still visible | Drag the crop box further in on the project's page (or **✎ Crop** on that clip), save, then **Rebuild**. Correct the site's **Watermark areas** in Connections so the box shows where it is. |
| "Instagram API 400: (code 190) …" | The token expired or was revoked. Make a new one (Connect Instagram, steps 3 and 5). |
| "Instagram API …: (code 10)" or "(code 200)" | A permission is missing. Generate the token again and tick all the permissions. |
| YouTube: "sign-in has expired" every week | Your Google Cloud app is still in *Testing*. Publish it (Connect YouTube, step 4), then sign in again. |
| YouTube: "redirect_uri_mismatch" | The client isn't a **Desktop app** client. Make a new one of that type (step 5). |
| YouTube: "access_denied" or "unverified app" | Sign in with the account you added as a test user, and click **Advanced → Go to (your app)**. |
| YouTube: "quotaExceeded" | You've used today's 100 uploads. It resets at midnight Pacific time. |
| A site is missing or moved | Edit its file in `src/main/resources/configs/sites/` and restart. |
| Page won't load | Is the Terminal window still open? Start it again with `start.command`. |
| Nothing starts, or "Operation not permitted" | macOS may ask whether Terminal (or java) may use files in your Desktop folder. Click **Allow**, or turn it on in System Settings → Privacy & Security → Files and Folders. |
| "javac: command not found" or Java errors on start | Install a JDK 21 or newer (`brew install openjdk@21`), then start again. |
| "This ffmpeg was built without…" on start, or "No such filter" when you build a video | Your ffmpeg is missing a part the studio uses. Install one with them: `brew tap homebrew-ffmpeg/ffmpeg && brew install homebrew-ffmpeg/ffmpeg/ffmpeg --with-librubberband --with-libwebp`. Everything that doesn't need that part keeps working. |
| "That request is over 32 MB" | The page sent more than the studio takes in one go. Send it in smaller pieces; `maxBodyBytes` in `server.json` changes the limit. |
| A pop-up "That request is bigger than usual" | A request or file is over the usual size (32 MB for data, 8 GB for a file). **Send it anyway** sends it again if there is room (memory for data, disk for a file); **Cancel** drops it. |
| A pop-up "ffmpeg is taking a long time" | A tool has run longer than its usual 30 minutes (6 hours for a video build). **Keep waiting** asks again after another while; **Stop it** ends it and that step fails. With no one to answer, it just keeps running. |

Only this Mac can reach the studio: it listens on `127.0.0.1` and answers only to its own names (`pixelstudios.localhost`, `localhost`, `127.0.0.1`). Requests from other websites are refused. The page can play your videos, but never reads your settings or connection files.
