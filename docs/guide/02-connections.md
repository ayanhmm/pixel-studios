# Connections and config files

## Connections: sites, your files and local models

**Resources → Connections** (2026-11-29) has three tabs along the top, **Video based**, **Image based** and **Audio based**, and each has its sections as tabs under it, plain like a project's tabs (2026-11-30; they remember the one you last opened):

| Tab | Its sections | Address |
|---|---|---|
| **Video based** | **Generation** (AI sites that make video from your words, 17 built in, plus yours), **Clipping** (sites that cut a long video into shorts: see **Clipping projects**), **Renderers** (2026-11-30: tools that turn a described scene into a video: 13 built-in renderer websites and open APIs, such as Shotstack, Creatomate, JSON2Video, Remotion and Kapwing templates, plus **Locally hosted** renderers such as **HyperFrames**), **Scoring** (scorers for videos), **Background removal** (removers for videos: websites and open APIs that take a clip's background away) | `/connections/video/generation`, `…/video/clipping`, `…/video/renderers`, `…/video/scoring`, `…/video/background-removal` |
| **Image based** | **Generation** (sites and **Locally hosted** models that make pictures; your own pictures, Wikimedia Commons and LottieFiles are in Catalog → Images), **Scoring** (scorers for pictures), **Background removal** (removers for pictures, such as **Apple Vision** on this Mac) | `/connections/image/generation`, `…/image/scoring`, `…/image/background-removal` |
| **Audio based** | **Generation** (sites to find or make audio, and **Locally hosted** voices and music makers; your own audio files and Openverse are in Catalog → Audios), **Captions** (sites that caption a finished video, and **Locally hosted** word-timing models), **Scoring** (scorers for sounds, such as Audiobox Aesthetics) | `/connections/audio/generation`, `…/audio/captions`, `…/audio/scoring` |

**Generators and renderers are apart** (2026-11-30): a generator makes video from words (Kling, Veo…); a renderer turns a described scene (a template, a JSON timeline, HTML or code) into a video (HyperFrames on this Mac, which draws the studio's own scenes, and renderer websites such as Shotstack). Renderers have their own sub-tab; a project can still be made on one (Edit project → Video generation lists the generators, then **Renderer websites** and **On this Mac**). The built-in renderers are config files (`sites/render/`, see **Config files** below), each checked on its own pricing page on 2026-11-30, with their logos (from each site's own address; Leonardo, Rendi, Revideo and Motion Canvas show a letter where no usable logo was found).

Scoring and background removal are listed per kind of file: each scorer or remover **works on** pictures, videos or sounds (a built-in one by its config file, see below; your own one by **Works on** when you add it with **＋**; a locally hosted one by **Works on** in its form). Catalog → ✎ Edit only offers the ones for that kind of file: a picture's Accuracy score lists picture scorers, and Remove background lists picture removers. Older addresses (`/connections/video`, `/connections/scoring`, `/sites`…) still open the matching section. Each page has **Instructions ?** at the top (this guide), and **＋** to add your own website or open API (a **Type** choice).

Every site and every locally hosted model shows as a card: click one to open it in a pop-up (a site: its limit, usage and watermark areas; a local model: tabs along the top, **Overview** (start or stop it, its folder and languages), **Test**, **Log**, **Settings** (edit it, copy its folder's path, watermark areas for a renderer) and **Remove**).

Every page lists its sites in separate groups: **Your websites** (ones you added, kept in `user-data/connections/sites/`), **Built-in websites** (from the config files, below), **Open APIs** (free services the studio or a model can call, built in and your own) and **Locally hosted**. Click a site's card for its pop-up: notes, limit and how much is used, where its downloads are recognised from, the projects that use it, and its watermark areas and start/end marks. Built-in sites show their own logo where one could be had (a few block automated downloads, so they show their first letter; set your own icon by clicking the logo in its pop-up).

**Testing an open API:** an open API's pop-up has a **Test** section, like a local model's: **▶ Test** asks it a small question (its **Test address**, a short search) and shows whether it **works**, its answer code, how long it took, the kind and size of what came back, and the first few lines. Its card shows the last result (*✓ answered in 300 ms*, or *✕ didn't answer*). Only the result is kept. When you add your own open API, give it a **Test address** (optional; empty = its address).

**Locally hosted** lists tools and models running on your own Mac, each with its logo (or the icon of what it does, when it has none). The role you give one decides which page it's on: voices and music in **Audio based → Generation**, word timing in **Audio based → Captions**, image makers in **Image based → Generation**, renderers and the rest in **Video based → Generation**; scorers and background removers in the **Scoring** or **Background removal** section of what they **work on** (pictures when not said). Its title has its own **Instructions ?**, for the **Local models** guide. The page's **＋ Create** adds everything (2026-12-30), a tab each: **Website**, **Open API** and **Agents**, for tools and models on this Mac. Agents has **Quick setup**, the models that come with the app and aren't in use yet (press one to see its exact version, size and where it comes from; nothing is downloaded before you say so), and under it **Your own model**: press **Add**, choose its folder, and a `pixel-host.json` in it fills in the rest.

**Online models** (2027-01-01) run at a company's own computers and answer with your key. Today there is one: **Google Gemini voices**, 30 voices that act in Hindi, Hinglish, English and more.

**How to connect it**
1. Open **Connections → Audio based → Generation → ＋ Create → Agents**. Under **Online models**, press **Connect**.
2. Press **Get one from Google ↗** and make a key there. Paste it in **Key**. Use one made for this, not Auto-pilot's.
3. Type a line in **Words**, say how in **How to say it** (for example: frightened, whispering), pick a **Voice**, and press **Make the voice**. **Save to Library** keeps what you hear.
4. Press **Add**. Its card appears on the page, under **Online models**.
5. In a project's or video's voices, pick **Google Gemini voices** as a card's model, then one of its voices.

Good to know:
- It speaks only where you picked it. When nothing is picked, a model on this computer speaks.
- Each spoken line is one request. When Google's limit is reached, the studio shows what Google said and that voice isn't made.
- The words are sent to Google. On the free tier Google may use them to improve its products.
- If your Google project has billing on, Google can charge you. Use a project without billing to stay free.
- Your key stays on this computer, in a file only you can open. To change it: the card → **Settings**. **Remove** deletes it.

**Any other online model** (2027-01-01): a model at any company's computers that you reach with your own key.
1. On any Connections page, open **＋ Create → Agents**. Under **Your own model**, next to **Any other online model**, press **Add**.
2. Give it a **Name**. **What it does** is set from the page you opened it on; change it if you need to.
3. Type its **Web address** (it must start with `https://`), paste your **Key**, and type the **Model name** the way the company writes it.
4. Pick a **Request format**. **Works like OpenAI** fits the many companies that copy OpenAI's API. **Works like a model on this Mac** sends the same request the studio sends a locally hosted model. For a voice, list its voices, with commas between them.
5. Press **Test**. It sends one small request and shows what came back. **Add** works only once Test worked, with exactly what is typed.

Good to know:
- Your key is sent only to the address you typed. If you change the address on its card, paste the key again.
- It is used only where you pick it. What it is asked goes to that company, and its price is the company's.

**Limits** (2027-01-01): an online model's card has a **Limits** box on its **Settings** tab: requests a minute, **Wait and carry on** or **Stop and tell me** at the daily limit, the time the daily limit resets (also shown in your own time), which of your online connections share the limit, **Save**, **Back to default** and a link to the service's limits page. The connection comes with defaults (Gemini voices: 3 a minute, resetting at midnight Pacific); what you save wins, at once, also for voices already waiting. With no number set, it sends one request at a time. If the service refuses at your number, the studio slows down by itself and suggests a lower number here; it never changes your number.

**More online models** (2027-01-01): 21 more, each on the page of what it does. On that page open **＋ Create → Agents**: under **Online models** are the ones for this page, and the rest under **For other pages**.
- **Video:** Gemini Omni 1.2 Flash, MiniMax H3 Max (on fal.ai). **Clipping:** Vizard, OpusClip. **Renderers:** Shotstack, Creatomate. **Video background removal:** Bria, VEED (both on fal.ai).
- **Scoring:** Gemini judge (videos, pictures, sounds), Sightengine (pictures). **Images:** Cloudflare Workers AI (FLUX), Nano Banana 3. **Picture background removal:** Photoroom.
- **Voices:** Sarvam Bulbul v3, ElevenLabs. **Music:** Lyria 4, ElevenLabs Music. **Captions:** Gemini Transcribe, Groq Whisper. **Semantic index:** Gemini Embedding 2, Voyage multimodal 3.5.

**How to connect one**
1. Press **Connect** beside it. **Before you connect** shows its price, whether it has a free tier, whether you may use what it makes in your videos, and what the company does with what you send, as read on the company's own pages that day, with links to them.
2. Make a key at the company and paste it in **Key**. One Google key works for every Gemini model, one fal.ai key for MiniMax, Bria and VEED, one ElevenLabs key for its voices and music: after the first, you don't paste it again. Cloudflare also asks your **Account id**, Sightengine your **API user**.
3. Most have a small test: press **Send a small test** to see that the key works. ElevenLabs' voices come from your account, so you try them on its card.
4. Press **Add**.

**Making a video, clips, music or a render** (2027-01-01): Gemini Omni, MiniMax, Vizard, OpusClip, Shotstack, Creatomate, Lyria, ElevenLabs Music, Bria and VEED make something you keep, so they are used from their card's **Make** tab, never by themselves.
1. Open its card and fill in what to make (words, seconds, size and shape for a video; an address for clipping or background removal; the company's JSON for a renderer).
2. Read what it will cost: it shows before anything is made, and changes with the seconds and size. The company charges your account when you press **Make it**.
3. Press **Make it**. When it's made, press **Watch** or **Listen**, then **Save to Library**. What isn't saved is deleted after a day.

Good to know:
- Each one is used only where you picked it, never by default.
- Prices change: check them on the company's page before you spend.

**Scoring** collects the places that can judge a generation, for later: nothing is wired to projects or videos yet. Each built-in one says what it scores (**Images:** CLIPScore, VQAScore, ImageReward, PickScore, HPSv2; **Video:** the VBench leaderboard, VideoScore 2; **Audio:** Audiobox Aesthetics) and whether it was running when last checked (2026-11-28; many free demo pages on Hugging Face break now and then). **Open APIs:** a public Hugging Face Space (a Gradio app) also answers its own free API with no account: its page's **Use via API** link at the bottom lists the calls (for example with the `gradio_client` Python package); it's listed under **Open APIs** as **Hugging Face Spaces API**. Add your own with **＋**, or a scorer on this Mac under **Locally hosted** (role **Scorer**).

**Video based → Background removal** (`/connections/video/background-removal`) lists places that take a video's background away (checked 2026-11-29): websites **Kapwing**, **CapCut**, **VEED**, **Media.io**, **Cutout.pro**, **VideoBGRemover**, **FlexClip** and **Canva** (Pro; it replaced Unscreen, which shut down in December 2025), and open APIs on Hugging Face: **BiRefNet Video Background Removal** (MIT), **Remove Video Background (InSPyReNet)** and **MatAnyone** (non-commercial only). None is free and unlimited without a watermark: each is a trial, a short preview, a few credits, or paid. The studio lists them for now; it doesn't remove a catalog video's background itself yet.

**Image based → Background removal** (`/connections/image/background-removal`) lists the ways to cut a picture's subject out, so a photo works as a prop (things and characters need no background: see **Props need no background**):
- **On this Mac (best):** a **Background remover** under **Locally hosted**, such as **Apple Vision** (built into macOS 14 and later: nothing to download, about 0.4 s a picture, your pictures never leave the Mac). Its **Test** cuts a sample apple out and shows the result on a checkerboard. Setting it up: **Local models → Background remover: Apple Vision**.
- **Websites:** remove.bg, Photoroom, Clipdrop, Adobe Express, Pixlr, Erase.bg, Removal.ai, Fotor, Picsart, Canva (Pro), and a remover that runs in your own browser (the picture stays on your Mac). Most give a free smaller result and charge for full resolution; each card says.
- **Open APIs:** free Hugging Face Spaces running open models: **BiRefNet** (the most accurate, MIT), **Background Removal** (BiRefNet), **RemBG** (rembg's models), **BRIA RMBG 2.0** (very good, but non-commercial only: not for monetised videos) and **Video background removal**. Each has a **Test** (it checks the Space is running). They're free demos: they can be slow, busy or offline.

## Config files: Connections sites and outside addresses

Every address outside your Mac that the app uses is in a config file, never in the code. The studio's are in **`src/main/resources/configs/`** (its `README.md` says what is where): `server/server.json` (the host and port) and the **catalog of sites**, one file each, `sites/<category>/<id>.json`:

```json
{
  "id": "kling",
  "name": "Kling",
  "url": "https://app.klingai.com/global/",
  "freePlan": "About 66 free credits a day … watermark.",
  "plan": "free + paid",
  "order": 90,
  "kind": "video",
  "type": "website"
}
```

All the fields (download domains, an open API's Test address, the default limit and watermark areas, …) are explained in `sites/README.md` beside them. An add-on keeps its own in `<its folder>/resources/configs/`, e.g. the open APIs' cards and addresses, and Instagram's and YouTube's API and sign-in addresses in their publishing folders; the studio's wins over an add-on's. To change one without touching the app's files, copy it to the same path under `user-data/configs/` (an add-on's under `user-data/configs/addons/<its path>/`). Restart Pixel Studios after a change.

The built-in open APIs: Openverse and CREMA-D (audio), Wikimedia Commons, LottieFiles, Openverse images and NASA pictures (images), Wikimedia Commons videos and NASA videos (video), and the Hugging Face Spaces API (scoring); their files are in the **open apis** add-on.

The 17 built-in sites: Kling, Seedance (Dreamina), PixVerse, Hailuo (MiniMax), Google Flow (Veo), Google Vids, Wan (Alibaba), Vidu, Krea, Leonardo, Pika, Luma Dream Machine, Runway, Higgsfield, Grok Imagine, Meta AI, Hedra.

![Connections: one page, a menu at the top for its kinds](../../static/graphics/guide/catalog.jpg)

![A site's pop-up: its limit, how much is used, and where its watermark is](../../static/graphics/guide/site-popup.jpg)

**Connections** shows each site as a small card with its logo (kept with the app in `static/graphics/site-logos/`, or with its open API's folder), its plan and how much of its limit is used. Click a card to open the site in a pop-up: **Limit** and **Usage notes** on top, then two closed sections, **Its watermark** and **Projects and downloads** (which projects use it, and where downloads are recognised from). Click its icon to give it your own picture (**↺ icon** goes back to its logo; yours are kept in `user-data/connections/site-icons/`).

**Limits:** every site has a limit, like *6 a day* or *2 a week*, so you know when to stop and switch sites. Defaults are estimates from each free plan (`limits` in its config file); change one in the site's pop-up if you pay for more (**Use the default** goes back; empty or 0 = no limit; yours are kept in `user-data/connections/site-settings/`). Everything that arrives from a site counts (videos, captioned versions, pictures); in the pop-up, **Made today** has **−** and **+** for things made outside the studio, or type the number (uses on another device, or before you started); it is kept at once. **The most you can make** is the limit itself: change it and **Save limit** appears. The counts stay current by themselves: a download that arrives, or an hour or day going by, shows within half a minute, on the cards and in an open pop-up. Day and month counts start at midnight and on the 1st; hour and week counts are the last 60 minutes and 7 days. At the limit, its card turns red and **Copy prompt & open** asks before going on.

**Usage notes:** every connection's pop-up (a site, an open API, a model on this Mac, an AI provider) has **Usage notes**: what it's good for, what to watch out for, how you like to use it. The app comes with notes for its own connections, marked *built in*. Change them and press **Save notes**, and they are *yours*; **Use the built-in notes** puts the app's back. For a voice model, write a line for each voice (`en_sameer: deep and even, for serious stories`); the box says which voices have none yet. Auto-pilot and assistants connected over MCP read these notes when they choose a site, a model or a voice.

**Watermark marks:** each video site's pop-up shows where it puts its watermark on downloads, drawn on a picture: drag an area to move it and its corner to resize it, **+ Add an area**, × removes one. The tabs above the picture are the shapes: **All shapes** is used for every shape, and when a site puts its watermark elsewhere on, say, landscape downloads, pick **16:9** and press **Give this shape its own** to mark it there (a dot shows on that tab; **↺ Same as all shapes** forgets it). Crop boxes show the areas for the downloaded clip's shape; then **Save** (**Use the default** forgets yours). **When in the video** lists the parts of a site's videos with a mark on the whole picture: an intro logo, an end card, or a logo that flashes in the middle. Add one per time it shows (**+ Add a time**), each **from … to … s**, counted **from the start** or **before the end** (2 to 0 before the end = the last 2 s). New clips from that site are trimmed or cut there by default. Researched in November 2026: only CapCut has one (its Ending clip, about 2 s); for the others the mark is constant (cropped, not cut) or unknown, and each site's **?** says which.

**Adding your own site, free or paid:** **Connections → Video** (or **Clipping**) **→ ＋**, choose its **Type** (a website, or an open API) and its **kind**: video or clipping. Once saved it shows under **Your websites** (or **Open APIs**) on the page for its kind (a clipping site in Clipping), and the studio takes you there. Give it a name and the address of the page where you make videos, and choose its **plan** (free, free + paid, or paid). A paid site works exactly like a free one; you just pay on the site itself. It's saved in `user-data/connections/sites/`. The "extra download domains" box is only needed when a site serves its videos from a different domain than its address (see below). The free-plan notes come from late-2026 review sites; free plans change often, so check each site.

---
