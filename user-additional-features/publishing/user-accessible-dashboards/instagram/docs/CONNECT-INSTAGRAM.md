# Connect Instagram, step by step

Pixel Studios posts to Instagram through Meta's official **Instagram API with Facebook Login**. Meta only lets apps post for you through its developer system, so there are a few one-time steps: about **20–30 minutes** the first time. After that, only the token needs renewing, about **every 60 days** (a 2-minute job).

You don't need this to use the studio. Without it, make and build your videos as normal, press **Show in Finder** on the finished video, and post it yourself: AirDrop it to your phone and post it in the Instagram app, or post it from your computer at <https://business.facebook.com> (Meta Business Suite → Create reel), which can also schedule posts.

Pixel Studios never asks for your Instagram or Facebook password. You do every step below yourself, in your own browser.

## What you need

| You need | Why |
|---|---|
| An **Instagram account** switched to **Creator** or **Business** (free) | Meta only lets apps post to professional accounts. |
| A **Facebook account** | You sign in to Meta's developer site with it. |
| A **Facebook Page** linked to that Instagram account | The Facebook Login route reaches Instagram through the Page. |
| A **Meta developer** registration and an **app** (free) | That's what gets you a token. Your app stays in *Development* mode; no review is needed to post to your own account. |
| A **token** (lasts about 60 days) and your **Instagram user ID** (a number that never changes) | You paste these into Pixel Studios. |

## 1. Make your Instagram account a Creator or Business account

In the **Instagram app** on your phone, signed in as the account you want to post to:

1. Open your profile → **☰ menu** → **Settings and activity**.
2. **Account type and tools** → **Switch to professional account**.
3. Choose **Creator** (best for one person) or **Business**, pick a category, and finish.

If it already says *Switch to personal account*, it's already professional: skip to step 2.

## 2. Make a Facebook Page (skip if you have one)

1. Go to <https://www.facebook.com/pages/create>.
2. Give it a name (for example your channel's name) and a category, then **Create Page**. Everything else (picture, bio) is optional.

Facebook may offer to turn on **Professional mode** for your personal profile. You don't need that: say no or skip it.

## 3. Link Instagram to the Page

This is the step most people miss. On Facebook, on a computer:

1. Click your profile picture (top right) and **switch to the Page** (it appears at the top of the list).
2. Click **Settings & privacy** → **Settings**.
3. In the left menu, under **Permissions**, click **Linked accounts**. (Can't see it? Type "linked" in the search box at the top of Settings.)
4. Next to **Instagram**, click **Connect** (or **View** → **Connect account**).
5. If it asks whether Instagram messages may appear in your inbox, either choice is fine. Press **Continue**.
6. Log in to Instagram as the account from step 1 and confirm.
7. **Linked accounts** should now show your Instagram account.

**Other ways to link, if your screens look different** (they all do the same thing):
- The Page's **Professional dashboard** → **Linked accounts** → Instagram → **Connect**.
- **Meta Business Suite**: <https://business.facebook.com> → **Settings** → **Instagram accounts** → **Connect**.
- In the **Instagram app**: **Edit profile** → **Page** → **Connect an existing Page** → choose your Page.

## 4. Register as a Meta developer

1. Go to <https://developers.facebook.com/async/registration> and log in with the Facebook account that manages the Page.
2. Accept the terms and confirm your email or phone number.
3. If it asks for your role, pick **Developer** (or **Creator**).

This doesn't change your personal profile or make anything public.

## 5. Create your app

1. Go to <https://developers.facebook.com/apps> → **Create app**.
2. **App name**: anything, for example `Pixel Studios Poster`. **Contact email**: yours.
3. **Use case**: choose **Other** (near the bottom), then **Next**.
4. **App type**: choose **Business**, then **Next**.
5. If it asks about a **business portfolio**, choose *"I don't want to connect a business portfolio yet"*.
6. **Create app**, and type your Facebook password again if asked.

⚠️ **Don't pick the use case called "Manage messaging & content on Instagram".** That one is the newer *Instagram Login* API, which can't upload a video straight from your Mac.

Leave the app in **Development** mode. You're its admin, so it can post to your own accounts without Meta reviewing it.

## 6. Generate a token

1. Open the **Graph API Explorer**: <https://developers.facebook.com/tools/explorer>.
2. Top right, **Meta App**: choose the app from step 5.
3. **User or Page**: choose **User Token**.
4. Under **Permissions**, add each of these:

   | Permission | Needed for |
   |---|---|
   | `instagram_basic` | Reading your account (its name, the test) |
   | `instagram_content_publish` | **Posting Reels** |
   | `pages_show_list` | Finding the Page your Instagram is linked to |
   | `pages_read_engagement` | Reading through that Page |
   | `instagram_manage_insights` | **Stats** (views, reach, likes) in the dashboard |

5. Click **Generate Access Token**. A Facebook window opens:
   - Click **Continue as …** (or **Edit access**).
   - **Tick your Page and your Instagram account** when it asks which ones to allow. This matters: if they aren't ticked, the next step finds nothing.
   - Allow, then **Done**.
6. The **Access Token** box now holds a long token starting with `EAA`. Keep this tab open.

Treat the token like a password: never post it, send it in a chat, or paste it anywhere except Pixel Studios.

## 7. Find your Instagram user ID

Still in the Graph API Explorer:

1. Make sure the method on the left says **GET**.
2. In the long box at the top (it shows something like `me?fields=id,name`), replace everything with exactly:
   ```
   me/accounts?fields=name,instagram_business_account{id,username}
   ```
3. Click **Submit**. You should see something like:
   ```json
   {
     "data": [
       {
         "name": "Your Page",
         "instagram_business_account": {
           "id": "17841400000000000",
           "username": "yourinstagram"
         },
         "id": "1530000000000000"
       }
     ]
   }
   ```
4. Copy the `id` **inside `instagram_business_account`**: the one next to your Instagram `username`. It usually starts with **1784**. That's your **Instagram user ID**.

Don't copy the outer `"id"` at the bottom: that's the **Facebook Page's** ID. And the number the Explorer shows before you run the query is **your Facebook profile's** ID. Pixel Studios tells you if you paste either of those by mistake.

**If it doesn't look like that:**

| You see | What it means | Fix |
|---|---|---|
| `"data": []` | No Page was allowed for this token. | Step 6 again: **Generate Access Token** and tick the Page. |
| Your Page, but no `instagram_business_account` | Instagram isn't linked to the Page yet (or isn't professional). | Steps 1 and 3, then step 6 again (new token, tick both). |
| Several Pages | You manage more than one. | Use the one whose `username` is the Instagram account you want. |
| Only `name` and `id` of your profile | The box still had the default query. | Paste the query above exactly, with the curly brackets. |

To check one Page directly, put `<the Page's id>?fields=name,instagram_business_account{id,username}` in the box and **Submit**.

## 8. Make the token last 60 days

The Explorer's token stops working after about **an hour**. To get a 60-day one:

1. Copy the token from the Explorer's **Access Token** box.
2. Open the **Access Token Debugger**: <https://developers.facebook.com/tools/debug/accesstoken>.
3. Paste it and click **Debug**.
4. At the bottom, click **Extend Access Token** (Facebook may ask for your password).
5. Copy the **new, longer token** it shows. That's the one to use.

The debugger also lists the token's permissions (**Scopes**) and when it **Expires**: a quick way to check you ticked everything in step 6.

## 9. Add the account in Pixel Studios

1. **Dashboards → Instagram → ＋ Add account**.
2. **Name** (optional, just for you), **Instagram user ID** from step 7, and the **long token** from step 8.
3. Press **Add & test**. It should say **connected · @yourinstagram**.

   If the test fails, **nothing is saved**: read the message, fix the ID or token, and press **Add & test** again.
4. On the account's card, under **Projects that publish here**, tick the projects whose videos should go to this account.

The token is kept only in `user-data/accounts/instagram/<account>.json`, readable only by your Mac user, and never shown on the page again.

**More accounts:** link each Instagram account to a Page (step 3), then repeat steps 6–9 for it. The same app works for all of them.

## 10. Every ~60 days: a new token

Pixel Studios warns you from day 50 (amber dot), and shows a red "needs reconnecting" box if the token has stopped working. Uploads and stats pause until it's fixed, so nothing half-posts.

1. Graph API Explorer → your app → **Generate Access Token** (same permissions, tick the Page and account).
2. Access Token Debugger → **Extend Access Token** → copy the long token.
3. Pixel Studios: **Dashboards → Instagram** → the account → **Name, token, test or remove** → paste the token → **Save & test**.

Your **Instagram user ID never changes**, so you only need the new token. A password change or removing the app's access in Facebook settings also ends a token early; do the same three steps.

## Extra permissions for later (optional)

You don't need these now. Add them whenever the studio gains a feature that uses them, by generating a new token (step 6) with the extra boxes ticked.

| Permission | Would let the studio |
|---|---|
| `instagram_manage_comments` | Read, reply to, hide or delete comments on your Reels. |
| `pages_manage_posts` | Post the same videos to your Facebook Page too. |
| `read_insights` | Show Facebook Page stats. |
| `business_management` | Needed only if your Page and Instagram account sit inside a **Meta Business portfolio**; posting can fail without it then. |

## When something goes wrong

| Message or problem | What to do |
|---|---|
| "That ID is a Facebook user, not an Instagram account" | You pasted your Facebook profile's ID. Do step 7 and copy the `1784…` number. |
| "That ID isn't an Instagram account (it's probably the Facebook Page)" | You copied the outer `id`. Copy the one inside `instagram_business_account`. |
| "Instagram doesn't know that ID with this token" | The ID is wrong, or the token was made without ticking that Page/account. Redo steps 6–8. |
| Code **190**, "Session has expired", "Error validating access token" | The token expired or was revoked. Do step 10. |
| Upload fails with a **permission** error (code 10 or 200) | The token lacks `instagram_content_publish`. Step 6 again, tick it, then steps 8 and 10. |
| Stats show "views/reach need the `instagram_manage_insights` permission" | Add that permission to a new token (steps 6, 8, 10). |
| Facebook keeps asking you to "become a creator" / turn on Professional mode | Not needed. Only the developer registration (step 4) is required. |
| The menus look different | Meta moves these screens around often. Look for the same words (*Linked accounts*, *Graph API Explorer*, *Extend Access Token*) or use the search box on the page. |

**Limits Meta sets:** stay under **50 posts per account per 24 hours**. Reels must be **3 seconds to 15 minutes** and at most **300 MB**, and landscape videos aren't offered as Reels (send those to YouTube). Pixel Studios checks these before uploading.
