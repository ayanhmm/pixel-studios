# Local models

## Local models: tools and models on your own Mac

Pixel Studios comes with **no models**. You add the ones you want, and they run on your Mac only (at `127.0.0.1`). The studio doesn't know any particular model. It knows **roles** and what each role's address answers, so any model that answers the same way can be plugged in, and swapped later without changing the app.

Local models are an add-on, **locally hosted models**, in `user-additional-features/locally hosted models/` (2026-12-13): this chapter is its own (`guide/08-local-models.md` there), and the hosts that come with the app are in its `user-accessible-models/`. Without that folder, Connections → Locally hosted says "Locally hosted models cannot connect. Ask the administrator.", and making a voice, timing words, rendering a scene, or using a picture maker, scorer or background remover on this Mac stops with the same message. Your model folders (`user-data/models/`) and their cards (`user-data/connections/local-models/`) stay as they are, and work again as soon as the folder is back (then `./run.sh`).

**Models set up on this Mac** (all free, all running locally):

| Model | Role | What it is | Folder |
|---|---|---|---|
| **goonj-1-82M** | Voice | Kokoro-82M fine-tuned for Hindi, Indian English and Hinglish, 15 voices (BH-Builds, Apache 2.0). PyTorch on the CPU. | `user-data/models/goonj-voice/` (about 1.4 GB) |
| **Kokoro-82M** (ONNX int8) | Voice | A small, fast voice, best in English, with four Hindi voices (hexgrad, Apache 2.0), run with onnxruntime and espeak-ng. | `user-data/models/kokoro-voice/` (about 300 MB) |
| **whisper.cpp** + the *base* model | Word timing | Finds when each word is said, for captions and sound cues (ggml-org, MIT). Built from source with Metal. | `user-data/models/whisper-timing/` (about 250 MB) |
| **HyperFrames** + its headless Chrome | Renderer | Turns an HTML scene into an MP4 (HeyGen, Apache 2.0). Needs Node 22+ and ffmpeg. | `user-data/models/hyperframes-render/` (about 340 MB) |
| **Anything V3** (Draw Things build) | Image maker | Anime-style pictures from words (Stable Diffusion 1.5), run with **draw-things-cli** on the M1, offline. About 30–45 s a picture. | `user-data/models/anything-v3/` (about 3.5 GB) |

The macOS voices (Lekha for Hindi; Rishi, Aman and Tara for Indian English) are also free and already on a Mac. They'd need a small host, like the others, to be added.

### Roles and what they answer

Every model is reached at `http://127.0.0.1:<its port>` and answers the same way for its role:

| Role | Address | Gets | Gives back |
|---|---|---|---|
| All | `GET /health` | | `200` and `{"ok": true, …}` once it's ready |
| **Voice** | `POST /speak` | JSON `{"text", "language": "hi" \| "en" \| "hinglish" \| "auto", "voice", "speed": 0.5–2}` | the audio (`audio/wav` or `audio/mpeg`) |
| **Word timing** | `POST /timings` | the audio as the body, header `X-Language` | JSON `{"words": [{"word", "start", "end"}], "text"}`, times in seconds |
| **Renderer** | `POST /render` | JSON `{"html", "width", "height", "fps", "duration", "files"?}`: the scene's HTML and CSS animations; `files` names videos it plays (`{"bg-0.mp4": "/path/on/this/Mac.mp4"}`), to copy next to it | the video (`video/mp4`) |
| **Background remover** | `POST /cutout` (`?crop=1` trims to the subject) | the picture's bytes as the body (JPEG, PNG, HEIC, WebP…) | a PNG of the subject on a see-through background (`image/png`); `422` when it finds no subject |
| **Image maker** | `POST /generate` | JSON `{"prompt", "width", "height"}` | a picture (`image/png`), or JSON `{"images": [base64 PNG, …]}` (the first is used); Generate uses it |
| **Scorer** | `POST /score` | JSON `{"kind", "title", "description", "text", "file", "mime"}`: `file` is the path of the picture, video or recording on this Mac | JSON `{"score", "scale"}` (such as `"0-1"` or `"1-5"`), optionally `"details"`; the card's **Test** scores a sample |
| **Embedder** | `POST /embed` | JSON `{"texts": ["…", …]}` (up to 32 at a time) | JSON `{"vectors": [[number, …], …]}`, one list of numbers a text, all the same length; texts that mean the same thing come out close. Semantic search uses it (Connections → AI agents → Semantic index); one comes with the app, `multilingual-e5-small` yet |
| Music maker, Other | `GET /health` | | for later roles; added and checked the same way |

A model can also be a **web page** of its own (for example a local image tool with its own screen). Then the studio starts it, and **Open ↗** opens its page.

### A model's folder

Each model lives in **its own folder**, normally inside `user-data/models/`, with everything it needs:

```
user-data/models/goonj-voice/
  pixel-host.json   ← describes it to the studio
  serve.py          ← the small host: loads the model, answers its role's address
  model/            ← the model's files
  .venv/            ← its own Python packages (so models never clash)
```

`pixel-host.json`:

```json
{
  "name": "goonj voice (Hindi, Indian English, Hinglish)",
  "role": "voice",
  "type": "service",
  "start": "./.venv/bin/python serve.py --port {port}",
  "port": 9103,
  "health": "/health",
  "idle_minutes": 10,
  "start_timeout": 180,
  "languages": ["hi", "en", "hinglish"],
  "voices": ["hi_meera", "en_priya"],
  "note": "Anything you want to remember about it"
}
```

**`usage_notes`** (optional, a list of text lines): what the model is good for and, for a voice model, a line for each voice, its id, a colon, then what it sounds like and suits. They show in the card's **Usage notes** tab, where you can write your own over them, and Auto-pilot and MCP read them to choose a voice. A model set up before its folder had notes takes the ones of the app's own host with the same folder name.

| Field | Meaning |
|---|---|
| `role` | `voice`, `timing`, `render`, `image`, `music`, `embedder` or `other` |
| `type` | `service` (answers the role's address) or `page` (has a web page; add `"page_path": "/"`) |
| `start` | The command that starts it, run inside its folder. `{port}` is replaced with its port, and `{folder}` with its folder (also in `$PS_FOLDER`), which works inside quotes too, as in `"{folder}/venv/bin/python" serve.py`. `{hosts}` is the app's own `user-accessible-models/` folder (`$PS_HOSTS`): a model whose program runs from there needs no copy of it in its folder (all that come with the app). Leave it empty if you start it yourself. |
| `port` | Its port on `127.0.0.1` (1024–65535), fixed and yours to choose. If something else is using it, the card says so: change it here. |
| `health` | The address that says it's ready, usually `/health` |
| `idle_minutes` | Stop it after this long unused (0 = never) |
| `start_timeout` | How long to wait for it to be ready, in seconds (big models take a while to load) |
| `logo` | Optional: the name of a picture in the add-on's `logos/` folder (`"qwen"`), shown on its card. Without one, the card shows the icon of what it does |
| `needs_gb` | Optional: the free memory it wants, in GB. The card's Overview shows it beside what is free now |
| `settings` | Optional: the model's own settings, a list of `{key, name, choices: [{value, name, needs_gb?}], default, help?}`. They are pick lists in the card's **Settings** tab; its program gets each as `PS_SET_<KEY>` when it starts. A change is taken up the next time it's used |
| `languages`, `voices` | What it offers, shown in Connections and in Try (voices) |

**Rules for a host:** listen only on `127.0.0.1`, on the port it's given; answer `/health` quickly once it's ready; stop cleanly when told to; keep its packages inside its own folder; do one job at a time if it's heavy.

### Adding one

1. Put the model and its host in a folder (for one that comes with the app: **Setting up a model that comes with the app**, below).
2. **Connections → Locally hosted → ＋** on the page for its role (voices and music in **Audio**, word timings in **Captions**, renderers in **Video**, image makers in **Images**). Its **Role** decides that page.
3. Type the folder (a name inside `user-data/models/`, or a full path), or press **📂 Choose…** to pick it in a Finder window. **Autofill** reads the folder's `pixel-host.json` and fills in the fields (name, role, port, start command, voices…); choosing a folder that has one fills them in straight away. Or fill them in yourself. **Start time limit** (with its **?**) is how long the studio waits for it to be ready after starting it. Press **Add**.
4. Press **Test**. The studio starts it if needed and tries a tiny sample: a voice says a line (**Try** lets you pick the text, language and voice), word timing times a short recording, a renderer renders a 2-second scene. The result plays on the card.

**On the card:** its status (stopped, starting, running, working, problem), **▶ Start** / **⏹ Stop**, **Test**, **Open ↗** for pages. Its **⋮** menu has Edit, Show its folder, Its log (what it printed: useful when it won't start) and Remove from Connections (its folder stays). The studio stops each model it started after its idle minutes, and all of them when the studio quits.

**Safety:** the studio only connects to `127.0.0.1`, and only runs start commands you saved. It never writes into a model's folder. Only add commands you trust.

**A renderer's watermark areas and times:** a local renderer's card has **⋮ → 🔲 Watermark areas & times**, the same editor as a video site's: if its videos carry a mark (a logo, an intro or an end card), set where and when, and new projects made on it start with a crop that cuts the areas away, and the marked parts of each clip are trimmed.

**Choosing them elsewhere:** a renderer can be a **new project's site** (Video generation → *On this Mac*, after the online sites) and can make single scenes (**Scene → Made → Another video site or model…**). Voices from voice models are offered in **Voice & style → Voice**. Where the next step is *opening a site* (caption sites, “make one on” audio and image sites), only online sites and local tools of the **web page** kind are listed: a voice or word-timing service has no page to open. **In a video's Clip tab**, a scene made on this Mac shows **Copy scene instructions** (the frame, its words, its images and its template's instructions, ready for an AI model or agent) instead of *Copy prompt & open*, and says which model makes it. A model a project uses can't be removed, or have its role changed, until that project uses something else.

**Generate on this Mac:** in a video's **Clip** tab, a scene made on this Mac (its project's site is a local renderer, or **Scene → Made** names one, or the studio makes it) has **▶ Generate on this Mac**. The studio draws the scene from its **template** (with this scene's own settings), its **place and character pictures** (the ones picked in its Images tab, else the ones ticked in Idea) and its **words** (on-screen text, and the narration as captions), then sends it to the renderer, which makes the clip's video at the project's size. A 5-second 1080×1920 scene takes about 15 seconds with HyperFrames. The clip then works like any downloaded one: crop, trim, Build. The ▶ previews on Catalog → Templates and in **Scene → Change the template… → Settings for this scene** are drawn the same way, so what you see there is what's made. **Not in it yet:** a voice (the narration is shown, not spoken) and real word timings (the captions are spread evenly over the scene); those come next. A scene needs a template; one without its pictures is made with that part left empty (it asks first).

**What a renderer gets** (for anyone writing a host for the `render` role): one piece of HTML that fills its frame (`position:absolute; inset:0`), with every movement as a **CSS animation** timed from 0 s and **no scripts**, so frame N looks the same every time it's drawn. Sizes are in `cqh`/`%` of the frame; pictures are inside it as `data:` addresses. The host sizes it to `width` × `height` and records `duration` seconds at `fps`.

**Together:** **Compile** uses them in turn for each scene that needs it: its voice, then its word timings (for the subtitles and the talking mouths), then its render; then it joins the scenes.

### Setting up a model that comes with the app

Seventeen models have their program in the app (seven added on 2026-12-31), in `user-additional-features/locally hosted models/user-accessible-models/<name>/` (2026-12-30: all of them run from there). A model's own folder, `user-data/models/<name>/`, holds only what is downloaded or built for it, so nothing of the app's is copied and an update of the app is all it needs.

**With the button:** Connections → the model's page → under **Locally hosted**, the ones you don't use yet stand below your own cards. Press one. The window says its exact version, its licence, where it is downloaded from, the room and memory it needs, and any program to install first. Nothing is downloaded until you press **Download and set up**. You can close the window meanwhile, or press **Stop**: what is downloaded stays, and setting it up again goes on from there. When it is done the model is in Connections: press **Test** on its card.

**In a terminal**, from the Pixel Studios folder (on Windows `python` for `python3`):

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py"
```

lists them; with a name at the end, such as `kokoro-voice`, it sets that one up. Then **＋**, type its name, **Autofill**, **Add**, **Test**.

**The exact versions the app works with.** The setup fetches these, never the newest, and checks each model file it downloads itself against its checksum:

| Folder | Version | Room | Port |
|---|---|---|---|
| `anything-v3` | Anything V3 as Draw Things packs it (anything_v3_f16.ckpt), with draw-things-cli 26.1023.0; on Windows stable-diffusion.cpp master-1352-400a530 | about 2.2 GB | 9106 |
| `apple-vision-cutout` | Apple's Vision framework, as built into macOS 14 and later (nothing to download) | about 0.1 GB | 9105 |
| `birefnet-lite-cutout` | BiRefNet lite, 16-bit ONNX (onnx-community), revision de15b22ba131, with onnxruntime 1.32.0 | about 0.5 GB | 9113 |
| `clip-match-score` | CLIP ViT-B/32, 8-bit ONNX (Xenova), revision 6b7c523703ae, with onnxruntime 1.32.0 | about 0.5 GB | 9114 |
| `dnsmos-voice-score` | DNSMOS sig_bak_ovr.onnx from microsoft/DNS-Challenge, commit 785ab12275d5, with onnxruntime 1.32.0 | about 0.2 GB | 9115 |
| `dreamshaper-v8` | DreamShaper 8 as Draw Things packs it (dreamshaper_v8_f16.ckpt), with draw-things-cli 26.1023.0 | about 2.2 GB | 9117 |
| `embeddinggemma-300m` | EmbeddingGemma 300M, 4-bit ONNX (onnx-community), revision 5090578d9565, with onnxruntime 1.32.0 | about 0.5 GB | 9116 |
| `goonj-voice` | goonj-1-82M, revision 7056ccc1a0b5, with kokoro 0.9.4 and torch 2.15.0 | about 1.4 GB | 9103 |
| `hyperframes-render` | HyperFrames 0.9.102 (npm), with the exact packages in package-lock.json | about 1.3 GB | 9104 |
| `indic-mio-voice` | Indic-Mio, revision 25feace00ca7, with MioCodec 25Hz 24kHz (3a737f0de2c6) and WavLM Base+ (98fd61b9c652) | about 3.6 GB | 9109 |
| `kokoro-voice` | Kokoro-82M v1.0, int8 ONNX (kokoro-onnx release model-files-v1.0), with kokoro-onnx 0.6.1 | about 0.3 GB | 9101 |
| `indextts-voice` | IndexTTS 2.5, 8-bit MLX (vanch007/mlx-indextts2-2.5-8bit), with mlx-indextts be20a330eafc | about 3.6 GB | 9118 |
| `multilingual-e5-small` | multilingual-e5-small, 8-bit ONNX (Xenova), revision 761b726dd34f, with onnxruntime 1.32.0 | about 0.4 GB | 9110 |
| `qwen3-tts-small-copy` | Qwen3-TTS 12Hz 0.6B Base, 8-bit MLX (mlx-community), revision 50f45ef0047c, with mlx-audio 0.6.13 | about 2.7 GB | 9112 |
| `qwen3-tts-small-voices` | Qwen3-TTS 12Hz 0.6B CustomVoice, 8-bit MLX (mlx-community), revision 049ef77fe881, with mlx-audio 0.6.13 | about 2.7 GB | 9111 |
| `qwen3-tts-voice` | Qwen3-TTS 12Hz 1.7B VoiceDesign, 4-bit MLX (PowerBeef02), revision 62f2646e5549, with mlx-audio 0.6.13 | about 2.5 GB | 9108 |
| `rembg-cutout` | rembg 2.0.98 with the IS-Net model isnet-general-use | about 0.8 GB | 9107 |
| `whisper-timing` | whisper.cpp 1.9.6 (commit 79b11911d9d3; on Windows build b5907) with the base model, revision 5359861c739e | about 0.3 GB | 9102 |

**Each model's README**, in its folder in the app, has the rest: what it is for, its checksums, what to install first, Windows, whether it has been tried, and what to do when something goes wrong.

**A model you added before 2026-12-30** keeps running the old program in its own folder until you press **Edit its settings… → Autofill → Save** on its card. The old program files there are then not used.

#### Settings of each model

Each card's **Settings** tab has the model's own settings. The default of each is how the model worked before it had the setting, and a setting the model doesn't know, or none, is the default, so a model never fails to start because of one. The program reads each as `PS_SET_<KEY>`. Memory figures in the help are estimates unless the model's README says they were measured; for the seven models added on 2026-12-31 nothing was measured on the owner's Mac yet.

| Folder | Settings |
|---|---|
| `anything-v3` | **Largest side of a picture**: 512 (least memory), 640, 768 (default) |
| `apple-vision-cutout` | none |
| `birefnet-lite-cutout` | **Memory**: Automatic (default), Low memory (slower), Faster |
| `clip-match-score` | **Memory**: Automatic (default), Low memory (slower), Faster; **Video frames looked at**: 3 (quicker), 5 (default), 9 (closer look, slower) |
| `dnsmos-voice-score` | **Memory**: Automatic (default), Low memory (slower), Faster |
| `dreamshaper-v8` | **Largest side of a picture**: 512 (least memory), 640, 768 (default) |
| `embeddinggemma-300m` | **Memory**: Automatic (default), Low memory (slower), Faster; **Texts at a time**: 1 (least memory), 8, All of a request (default) |
| `goonj-voice` | **Memory**: Automatic (default), Low memory (slower); **Processor use**: 1 core, 2 cores, 4 cores (default) |
| `hyperframes-render` | **Memory**: Automatic (default), Low memory (slower), Faster (more memory) |
| `indic-mio-voice` | **Memory**: Automatic (default), Low memory (slower) |
| `kokoro-voice` | **Memory**: Automatic (default), Low memory (slower) |
| `indextts-voice` | **Memory**: Low memory (slower, default), Faster |
| `multilingual-e5-small` | **Memory**: Automatic (default), Low memory (slower); **Texts at a time**: 1 (least memory), 8, All of a request (default) |
| `qwen3-tts-small-copy` | **Memory**: Automatic (default), Low memory (slower), Faster |
| `qwen3-tts-small-voices` | **Memory**: Automatic (default), Low memory (slower), Faster |
| `qwen3-tts-voice` | **Memory**: Automatic (default), Low memory (slower), Faster |
| `rembg-cutout` | **Memory**: Automatic (default), Low memory (slower) |
| `whisper-timing` | **Model**: Base (default), Small (better Hindi, slower) |

**Memory, in short:** *Automatic* keeps the model loaded until the card's **Idle minutes** pass, as before; the seven new models let go of it after 10 minutes with nothing to do, even while their program keeps running. *Low memory* loads the model for each request and lets it go after it, so each request is slower but almost nothing stays in memory between them; the ONNX models also keep no spare memory and use one thread. *Faster* keeps the model loaded until the card's own idle time. The card's **Idle minutes** frees memory too: the whole program stops after that long unused.

#### Models added on 2026-12-31

None of these has been tried on the owner's Mac yet; each README says what is still to check.

- **Qwen3-TTS small, ready voices** (`qwen3-tts-small-voices`, 0.6B CustomVoice, Apple silicon): nine ready voices (Ryan and Aiden first), English only; for acted lines use Qwen3-TTS voice design.
- **Qwen3-TTS small, voice of a sample** (`qwen3-tts-small-copy`, 0.6B Base, Apple silicon): speaks in the voice of a sample you give it, English only.
- **IndexTTS** (`indextts-voice`, 2.5, Apple silicon): speaks in the voice of a sample, with the **emotion of another recording**, so a character stays one person while the feeling changes. English only, about 20 to 30 seconds a line on an 8 GB M1, 1 to 2 minutes for the first one or when other apps fill the memory. Each line's **Emotion recording** is an actor from CREMA-D or any sound in the Library; left empty, Qwen3-TTS voice design acts the line first. Read its licence (bilibili Model Use License) before you earn with it, and credit it.
- **BiRefNet lite** (`birefnet-lite-cutout`): background removal with fine edges such as hair, on any computer.
- **CLIP match score** (`clip-match-score`, needs ffmpeg): how well a picture or video matches an English description (0 to 1), not how good it looks; for a video it looks at a few frames, so it can't judge movement.
- **DNSMOS voice score** (`dnsmos-voice-score`, Microsoft, CC BY 4.0, needs ffmpeg): how clean a voice recording sounds (1 to 5), with the speech and background parts.
- **EmbeddingGemma 300M** (`embeddinggemma-300m`, Gemma terms of use): an embedder for Semantic search; switching embedders rebuilds the semantic index.
- **DreamShaper 8** (`dreamshaper-v8`, Mac only, draw-things-cli): painted and semi-real pictures; Anything V3 stays the choice for anime. Don't run it beside a voice model or a render.

#### Voices that act

- **Qwen3-TTS voice design** (`PowerBeef02/Qwen3-TTS-12Hz-1.7B-VoiceDesign-4bit`, Apache 2.0, through mlx-audio): Apple silicon only, English only (Devanagari is refused with a pointer to goonj). You describe the voice in words, and each line can carry a direction such as "a frightened whisper". An Indian accent asked for in words is not proven. About 2 GB of model and 1 GB of packages; about 2 GB of free memory while it speaks in low memory (1.5 to 1.7 GB measured on an 8 GB M1), about 3 GB when it keeps everything loaded (an estimate). Its program runs from the app, so its folder holds only the download and its packages and is never changed.
- **Indic-Mio** (`SPRINGLab/Indic-Mio`, Apache 2.0, with MioCodec and WavLM Base+, MIT): Hindi and 23 more Indian languages plus English, in the voice of a **sample** you give it, from Catalog → Audio → Voice samples or the Library (your own voice, or one used with permission; up to 30 seconds and 10 MB are sent). Emotions become the model's own tags (happy, sad, angry, fear, surprise; in English also whisper and confused); emotions it has no honest tag for get the studio's effect. PyTorch on the Mac's GPU, falling back to the CPU. About 2.1 GB of models and 1.5 GB of packages; needs about 4 GB of free memory.

- **Memory** (its card → **Settings**): **Automatic** loads everything when at least 4 GB is free, else works in low memory; **Low memory** loads the part that talks and the part that makes the sound one after the other, so each line starts later; **Faster** keeps both. **Overview** says what it needs and what is free now.
- **What it is told:** the voice card's description, then how the line is said: the line's **How to say it**, else the scene's, else its dialogue delivery's **description** as it applies to that scene, else the delivery's name in plain words. For such a line the studio adds none of the delivery's own speed, pitch, volume or echo; its pause stays.

#### goonj with expressive voices

**With Pixel Studios' expressive voices (new projects use them):** goonj works with every voice feature of the studio, because they're all done by the studio itself, not the model: it speaks a scene **line by line** (one `/speak` per line), sends each line's **speed** from its emotion (goonj's host already accepts `speed`), and then adds the emotion's **pitch, volume and reverb** with ffmpeg, the **pauses** (each emotion's pause after, a line's own, and `[pause 0.6]` markers), and **joins** the lines into one voice, timed by whisper as before. New projects are already **Expressive**; pick **Voice model → goonj** in a project's Voice & style (or an older project's **Voice made → Expressive**) to use it (see **Scene voices, plain or expressive**).

#### If a step goes wrong

The window (or the terminal) shows the last lines, and says what is missing. The usual ones:

| What you see | What to do |
|---|---|
| *This has to be installed first* | Install what it names, then set it up again. |
| *…couldn't be downloaded* | Check the internet, then set it up again: it goes on from where it stopped. |
| *…isn't the version this app was tested with* | The file on the site has changed. It was deleted; tell whoever looks after the app. |
| *Not enough room* | Free some space: it needs its own size and 1 GB to spare. |
| *Port … is in use* | Give the card another port: Settings → Edit its settings. |

### Adding your own model

Make a folder in `user-data/models/`, put the model in it, and write a host that answers its role's address. The hosts in `user-additional-features/locally hosted models/user-accessible-models/` are short, complete examples to copy: Python with only the standard library (`whisper-timing/serve.py`), Python with the model's packages (`kokoro-voice/serve.py`), and Node (`hyperframes-render/serve.js`).

Or ask an AI agent. Paste this into Claude Code, with your folder and role:

> Read user-additional-features/agent autopilot/agents/main.md in the Pixel Studios folder, then user-additional-features/agent autopilot/agents/local-models.md. Make a Pixel Studios host for the model in `user-data/models/<folder>/` with the role `<voice | timing | render>`: write `serve.py` (or `serve.js`) and `pixel-host.json` in that folder only, install its packages inside the folder, and test the address yourself. Don't add it to Connections; I'll do that.

Then add it in Connections and press **Test**.

### Moving models to another Mac

(To a Windows PC: move the cards, but set each model up there again. A `.venv` and built programs only work on the kind of computer they were made on.)

Copy `user-data/models/` (and `user-data/connections/local-models/`, which holds Connections cards) into the other Mac's `user-data/`. Cards keep their folder as a name inside `user-data/models/`, so they find them wherever Pixel Studios is. Tested by copying all four to another folder and starting each with no shell PATH, an empty home folder and no internet: all four worked.

They work there as copied when the other Mac has:

| Needs | Why |
|---|---|
| **Apple Silicon** (M1 or newer) and **macOS 26** or newer | whisper-cli was built here for this Mac; HyperFrames' image package and the Python packages are Apple Silicon builds |
| **Python 3.11 from python.org** (`/Library/Frameworks/Python.framework/Versions/3.11`) | goonj's and Kokoro's `.venv` point to it. A different Python, or none: rebuild the venv inside the folder (below) |
| **Node 22+** and **ffmpeg** | HyperFrames; whisper uses ffmpeg too (Homebrew or nvm are found automatically) |
| **Google Chrome** in Applications | HyperFrames' renderer (its own downloaded Chrome hangs on this Mac) |
| **draw-things-cli** (`brew install draw-things-cli`) | Anything V3; its model files only work with Draw Things |

**Rebuilding what was made for this Mac:** in the model's folder delete `.venv` (`venv` for the search model), `build` (whisper) or `node_modules` (HyperFrames), then set the model up again. The downloads are kept.

**Note on goonj:** its phoneme tool (espeak-ng) can't read its data from a folder path longer than about 160 characters. When the folder is deeper than that, the host copies that data (19 MB) to the system's temporary folder once and uses it from there.

**When something goes wrong:**
- **"It stopped while starting"**: the card shows the last lines it printed (**⋮ → Its log** has more). Usually a missing package, or a path in `pixel-host.json`.
- **"Port … is in use by something else"**: another program has that port. Change `port` in `pixel-host.json` and on the card (**⋮ → Edit**).
- **"folder missing"**: the folder was moved or deleted. Edit the card's folder.
- **Too slow or out of memory**: on an 8 GB Mac, run one big model at a time (the studio tests one at a time), and prefer small or quantised models.
