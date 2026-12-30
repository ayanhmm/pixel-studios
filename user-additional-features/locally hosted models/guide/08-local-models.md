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
| **Embedder** | `POST /embed` | JSON `{"texts": ["…", …]}` (up to 32 at a time) | JSON `{"vectors": [[number, …], …]}`, one list of numbers a text, all the same length; texts that mean the same thing come out close. Semantic search uses it (Connections → AI agents → Semantic index); no embedder ships with the studio yet |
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
| `start` | The command that starts it, run inside its folder. `{port}` is replaced with its port, and `{folder}` with its folder (also in `$PS_FOLDER`), which works inside quotes too, as in `"{folder}/venv/bin/python" serve.py`. `{hosts}` is the app's own `user-accessible-models/` folder (`$PS_HOSTS`): a model whose program runs from there needs no copy of it in its folder (Qwen3-TTS). Leave it empty if you start it yourself. |
| `port` | Its port on `127.0.0.1` (1024–65535), fixed and yours to choose. If something else is using it, the card says so: change it here. |
| `health` | The address that says it's ready, usually `/health` |
| `idle_minutes` | Stop it after this long unused (0 = never) |
| `start_timeout` | How long to wait for it to be ready, in seconds (big models take a while to load) |
| `needs_gb` | Optional: the free memory it wants, in GB. The card's Overview shows it beside what is free now |
| `settings` | Optional: the model's own settings, a list of `{key, name, choices: [{value, name, needs_gb?}], default, help?}`. They are pick lists in the card's **Settings** tab; its program gets each as `PS_SET_<KEY>` when it starts. A change is taken up the next time it's used |
| `languages`, `voices` | What it offers, shown in Connections and in Try (voices) |

**Rules for a host:** listen only on `127.0.0.1`, on the port it's given; answer `/health` quickly once it's ready; stop cleanly when told to; keep its packages inside its own folder; do one job at a time if it's heavy.

### Adding one

1. Put the model and its host in a folder (see the step-by-step setups below).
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

### Setting up common models, step by step

These are the exact steps used to set up the six models on this Mac. The small host for each one (the file that loads the model and answers the studio) **comes with the app**, in `user-additional-features/locally hosted models/user-accessible-models/<name>/` (the locally hosted models add-on). The steps copy it into the model's own folder, install its packages there, download the model, check it by hand, and add it to Connections.

**Before you start (once):**

```bash
xcode-select --install
```

```bash
brew install ffmpeg cmake node
```

- **Apple's command-line tools** (git and the C/C++ compiler), **ffmpeg**, **cmake** (to build whisper) and **Node 22 or newer** (for HyperFrames; `node -v` shows yours). Node from nvm works too.
- **Python 3.11** from [python.org](https://www.python.org/downloads/macos/) for the two voices (tested with 3.11; `python3.11 --version` shows yours).
- **Google Chrome** in Applications, for HyperFrames.
- **Disk space**: about 1.4 GB for goonj, 300 MB for Kokoro, 250 MB for whisper and 340 MB for HyperFrames, plus a little while installing. `df -h ~` shows what's free.

Every block below starts from the **Pixel Studios folder** in Terminal:

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios"
```

#### Voice: Kokoro-82M, ONNX (light, port 9101)

A small, fast voice (hexgrad, Apache 2.0). Best in English; it has four Hindi voices (`hf_alpha`, `hf_beta`, `hm_omega`, `hm_psi`). espeak-ng comes inside its packages.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/kokoro-voice/model && cp "user-additional-features/locally hosted models/user-accessible-models/kokoro-voice/"* user-data/models/kokoro-voice/ && cd user-data/models/kokoro-voice
```

2. Install its packages inside the folder (about 2 minutes):

```bash
python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

3. Download the model (about 90 MB) and its voices (about 27 MB):

```bash
curl -L -o model/kokoro-v1.0.int8.onnx https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/kokoro-v1.0.int8.onnx
```

```bash
curl -L -o model/voices-v1.0.bin https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/voices-v1.0.bin
```

4. Check it by hand: start it, wait until it's ready, say a line, play it, stop it:

```bash
.venv/bin/python serve.py --port 9101 & until curl -sf http://127.0.0.1:9101/health; do sleep 2; done; echo
curl -s -o test.wav -H 'Content-Type: application/json' -d '{"text": "नमस्ते दोस्तों", "language": "hi", "voice": "hf_alpha"}' http://127.0.0.1:9101/speak && afplay test.wav
kill $!; rm test.wav
```

5. Add it: **Connections → Audio → Locally hosted → ＋**, type `kokoro-voice` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add** and **Test**.

#### Voice: goonj-1-82M (Hindi, Indian English, Hinglish; port 9103)

Kokoro-82M fine-tuned for Hindi, Indian English and Hinglish, with 15 voices (BH-Builds, Apache 2.0). It runs PyTorch on the CPU, so it's bigger and slower to load (about 10 to 30 seconds) than Kokoro, but sounds more natural in Hindi. Its host reads Devanagari as Hindi, English letters as English, and romanised Hindi words from the model's own word list as Hindi.

**With Pixel Studios' expressive voices (new projects use them):** goonj works with every voice feature of the studio, because they're all done by the studio itself, not the model: it speaks a scene **line by line** (one `/speak` per line), sends each line's **speed** from its emotion (goonj's host already accepts `speed`), and then adds the emotion's **pitch, volume and reverb** with ffmpeg, the **pauses** (each emotion's pause after, a line's own, and `[pause 0.6]` markers), and **joins** the lines into one voice, timed by whisper as before. New projects are already **Expressive**; pick **Voice model → goonj** in a project's Voice & style (or an older project's **Voice made → Expressive**) to use it (see **Scene voices, plain or expressive**).

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/goonj-voice && cp "user-additional-features/locally hosted models/user-accessible-models/goonj-voice/"* user-data/models/goonj-voice/ && cd user-data/models/goonj-voice
```

2. Install its packages inside the folder (about 1.2 GB, 5 minutes; includes PyTorch and spaCy's small English model):

```bash
python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

3. Download the model, its settings, its word list and its voices (about 330 MB):

```bash
.venv/bin/python -c "from huggingface_hub import snapshot_download; snapshot_download('BH-Builds/goonj-1-82M', local_dir='model', allow_patterns=['kokoro_hindi_final.pth', 'config.json', 'hinglish_lexicon.py', 'voices/*'])"
```

4. Check it by hand:

```bash
.venv/bin/python serve.py --port 9103 & until curl -sf http://127.0.0.1:9103/health; do sleep 2; done; echo
curl -s -o test.wav -H 'Content-Type: application/json' -d '{"text": "नमस्ते दोस्तों, aaj hum ek nayi kahani sunenge.", "language": "hinglish", "voice": "hi_meera"}' http://127.0.0.1:9103/speak && afplay test.wav
kill $!; rm test.wav
```

5. Add it: **Connections → Audio → Locally hosted → ＋**, type `goonj-voice` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

The model's own `kokoro_generate.py` doesn't run as published (it imports a file that isn't in its repository), so the host does that part itself.

#### Voices that act: Qwen3-TTS (English, port 9108) and Indic-Mio (Indian languages, port 9109)

Two voice hosts that act a line themselves, so the studio adds no speed, pitch, volume or reverb of its own for the emotions they list (pauses, your own speeds and the voice card's effects still apply). Pick one in a voice card's **Model**; the card then shows **Voice description** (Qwen) or **Voice sample** (Indic-Mio), and scenes and lines get a **How to say it** box (directions, Qwen only). Neither puts a watermark on its sound.

- **Qwen3-TTS voice design** (`PowerBeef02/Qwen3-TTS-12Hz-1.7B-VoiceDesign-4bit`, Apache 2.0, through mlx-audio): Apple silicon only, English only (Devanagari is refused with a pointer to goonj). You describe the voice in words, and each line can carry a direction such as "a frightened whisper". An Indian accent asked for in words is not proven. About 2 GB of model and 1 GB of packages; about 2 GB of free memory while it speaks in low memory (1.5 to 1.7 GB measured on an 8 GB M1), about 3 GB when it keeps everything loaded (an estimate). Its program runs from the app, so its folder holds only the download and its packages and is never changed.
- **Indic-Mio** (`SPRINGLab/Indic-Mio`, Apache 2.0, with MioCodec and WavLM Base+, MIT): Hindi and 23 more Indian languages plus English, in the voice of a **sample** you give it from the Library (your own voice, or one used with permission; up to 30 seconds and 10 MB are sent). Emotions become the model's own tags (happy, sad, angry, fear, surprise; in English also whisper and confused); emotions it has no honest tag for get the studio's effect. PyTorch on the Mac's GPU, falling back to the CPU. About 2.1 GB of models and 1.5 GB of packages; needs about 4 GB of free memory.

**Qwen3-TTS** (2026-12-30: nothing of the app's is copied):

1. Make its folder and install its packages (Python 3.12), from the studio's folder: `mkdir -p user-data/models/qwen3-tts-voice && python3.12 -m venv user-data/models/qwen3-tts-voice/.venv && user-data/models/qwen3-tts-voice/.venv/bin/pip install -r "user-additional-features/locally hosted models/user-accessible-models/qwen3-tts-voice/requirements.txt"`
2. Download the model into it, pinned to one revision, safetensors only: `cd user-data/models/qwen3-tts-voice && .venv/bin/python "../../../user-additional-features/locally hosted models/user-accessible-models/qwen3-tts-voice/setup.py"`. After this it never goes online.
3. Add it: **Connections → Audio → Locally hosted → ＋**, type `qwen3-tts-voice` (or **📂 Choose…** the folder), **Autofill**, **Add**, **Test**.

- A folder set up before 2026-12-30 works as it is: **Autofill** uses the app's program, and the old copies in the folder are not used. An entry you already added keeps running its own copy until you press **Edit its settings… → Autofill → Save**.
- **Memory** (its card → **Settings**): **Automatic** loads everything when at least 4 GB is free, else works in low memory; **Low memory** loads the part that talks and the part that makes the sound one after the other, so each line starts later; **Faster** keeps both. **Overview** says what it needs and what is free now.
- **What it is told:** the voice card's description, then how the line is said: the line's **How to say it**, else the scene's, else its dialogue delivery's **description** as it applies to that scene, else the delivery's name in plain words. For such a line the studio adds none of the delivery's own speed, pitch, volume or echo; its pause stays.

**Indic-Mio:**

1. Copy its host: `mkdir -p user-data/models/indic-mio-voice && cp "user-additional-features/locally hosted models/user-accessible-models/indic-mio-voice/"* user-data/models/indic-mio-voice/ && cd user-data/models/indic-mio-voice`
2. Install its packages (Python 3.12): `python3.12 -m venv .venv && .venv/bin/pip install -r requirements.txt`
3. Download the model, pinned to one revision, safetensors only: `.venv/bin/python setup.py`. After this it never goes online.
4. Add it: **Connections → Audio → Locally hosted → ＋**, choose the folder, **Autofill**, **Add**, **Test** (Indic-Mio's test needs a voice card with a sample, so try it from a voice card instead).

To remove one: remove its card in Connections, then delete its folder in `user-data/models/` (that takes the model, the packages and nothing else). The Hugging Face download cache is not used: everything sits in the folder's `weights/`.

#### Word timing: whisper.cpp with the *base* model (port 9102)

Finds when each word is said, for captions and sound cues (ggml-org, MIT). It's built from source for your Mac, with Metal. Its host uses only Python's standard library and ffmpeg, so it needs no packages.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/whisper-timing/models && cp "user-additional-features/locally hosted models/user-accessible-models/whisper-timing/"* user-data/models/whisper-timing/ && cd user-data/models/whisper-timing
```

2. Get the source and build the `whisper-cli` program (about 3 minutes):

```bash
git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git src
```

```bash
cmake -S src -B build -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_CXX_FLAGS="-isystem $(xcrun --show-sdk-path)/usr/include/c++/v1"
```

```bash
cmake --build build -j 4 --config Release --target whisper-cli
```

The `-isystem` part is needed on Macs where the command-line tools don't find the C++ headers (the build stops with `'array' file not found`).

3. Download the *base* model (148 MB):

```bash
curl -L -o models/ggml-base.bin https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin
```

4. Check it by hand with the studio's own sample recording:

```bash
python3 serve.py --port 9102 & until curl -sf http://127.0.0.1:9102/health; do sleep 1; done; echo
curl -s --data-binary @"../../../user-additional-features/locally hosted models/samples/hello.wav" -H 'X-Language: en' http://127.0.0.1:9102/timings
kill $!
```

It answers with each word and when it starts and ends, in seconds.

5. Add it: **Connections → Captions → Locally hosted → ＋**, type `whisper-timing` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

**For Hindi:** the base model gets English right but writes Hindi in Urdu script (the timings are still right). The *small* model (466 MB) writes Devanagari. Download it next to the base one and point `MODEL` near the top of `serve.py` at it:

```bash
curl -L -o models/ggml-small.bin https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin
```

#### Renderer: HyperFrames (port 9104)

Turns a scene's HTML and CSS animation into an MP4 (HeyGen, Apache 2.0). It starts through `start.sh`, which finds Node 22+ and ffmpeg on your PATH, in Homebrew or in nvm, so it also starts when the studio was opened from Finder.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/hyperframes-render && cp "user-additional-features/locally hosted models/user-accessible-models/hyperframes-render/"* user-data/models/hyperframes-render/ && cd user-data/models/hyperframes-render && chmod +x start.sh
```

2. Install HyperFrames inside the folder (about 2 minutes):

```bash
npm install
```

3. Check its setup (it lists anything missing):

```bash
node_modules/.bin/hyperframes doctor
```

HyperFrames can also download its own headless Chrome (`HYPERFRAMES_CACHE_DIR="$PWD/cache" node_modules/.bin/hyperframes browser ensure`, about 150 MB). On this Mac that one never answered its pages, so the host uses Google Chrome when it's installed; set `HYPERFRAMES_BROWSER_PATH` to choose another browser.

4. Check it by hand: render a 2-second scene and play it:

```bash
./start.sh --port 9104 & until curl -sf http://127.0.0.1:9104/health; do sleep 1; done; echo
curl -s -o test.mp4 -H 'Content-Type: application/json' -d '{"html": "<div style=\"width:100%;height:100%;background:linear-gradient(#123,#456)\"></div>", "width": 540, "height": 960, "fps": 30, "duration": 2}' http://127.0.0.1:9104/render && open test.mp4
kill $!
```

A scene that plays a video (a background video from its BG tab) sends it as a file: the request also has `"files": {"bg-0.mp4": "/path/on/this/Mac.mp4"}`, and the host copies each one next to the scene before rendering, so `<video src="bg-0.mp4">` finds it (a video can't be put inside the HTML as a picture can). A host copied before 2026-11-29 doesn't know `files`: copy `serve.js` again (step 1) and restart it.

5. Add it: **Connections → Video based → Renderers → Locally hosted → ＋**, type `hyperframes-render` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

#### Background remover: Apple Vision (built into macOS; port 9105)

Apple's **Vision** framework (the same AI as **Copy Subject** and **Remove Background** in Photos and Preview) cuts the subject out of a picture. It's part of macOS 14 and later, so there's **no model to download**: it runs on the M1's Neural Engine, uses about 40–70 MB of memory and takes about 0.4 s a picture (the first one after a restart about 5 s, while macOS loads it). The host is a small Swift program (`cutout.swift`, built into `bin/cutout`) and a tiny server (`serve.py`, built-in Python only).

1. Copy the host into place:

```bash
mkdir -p user-data/models/apple-vision-cutout && cp "user-additional-features/locally hosted models/user-accessible-models/apple-vision-cutout/"* user-data/models/apple-vision-cutout/ && cd user-data/models/apple-vision-cutout
```

2. Build the program (needs the Command Line Tools, from **Before you start**):

```bash
./build.sh
```

3. Check it by hand: cut out the sample apple and look at the result:

```bash
python3 serve.py --port 9105 & until curl -sf http://127.0.0.1:9105/health; do sleep 1; done; echo
curl -s -o cutout.png --data-binary @"../../../user-additional-features/locally hosted models/samples/cutout-sample.jpg" http://127.0.0.1:9105/cutout && open cutout.png
kill $!
```

4. Add it: **Connections → Background removal → Locally hosted → ＋**, type `apple-vision-cutout` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

Works best on one clear subject (a person, an animal, an object, food). A picture with no clear subject gets *no subject found*. If it cuts too much or too little, try a website from Background removal, or the `rembg-cutout` host that comes with the app (see **On Windows**; it runs on a Mac too).

#### Image maker: Anything V3 with draw-things-cli (port 9106)

**Anything V3** is an anime-style Stable Diffusion 1.5 model. Here it runs with **draw-things-cli**, the command-line version of the Draw Things app (GPL-3.0, from Homebrew), which is built for Apple chips: about 30 s for 512×512 and 45 s for 512×640 on an 8 GB M1, one picture at a time. The model files are in Draw Things' own format (SQLite files named `.ckpt`), so **only Draw Things can read them** (the CLI or the app), not ComfyUI or diffusers. The host is one file, `serve.py` (built-in Python only), which calls the CLI. It comes with the app, in `user-additional-features/locally hosted models/user-accessible-models/anything-v3/`.

What the host does on every picture:
- Runs `draw-things-cli generate` with `--local --offline --no-download-missing`, so it never uses Draw Things' cloud or a remote server and never downloads. `--models-dir` is its own folder, so it doesn't need the Draw Things app.
- Uses the settings that worked for this model in Dream of Power: DPM++ 2M Karras (sampler `0`), seed mode Scale Alike (`2`), clip skip `2`, 20 steps, CFG 7.
- Rounds the size to multiples of 64, with the longest side at most 768 (fits in 8 GB). A 16:9 640×360 comes back as 640×384.
- Adds `masterpiece, best quality` to the front of the prompt and plain quality words to the negative prompt (the CLI can't load embeddings such as EasyNegative).
- **Always keeps pictures clean**: this model drifts toward revealing outfits, so `(sfw:1.2), fully clothed` goes into every prompt and `nsfw, nude, cleavage, … suggestive` into every negative prompt, even when a request brings its own.
- Finds the CLI at `DRAW_THINGS_CLI`, then `/opt/homebrew/bin`, then `/usr/local/bin`, then PATH.

It answers the **Image maker** role: `POST /generate {"prompt", "width", "height"}` gives back `image/png`, with headers `X-Seed` and `X-Size`. It also takes `negative`, `seed`, `steps` (4–40) and `cfg` (1–15). `GET /health` says `"cli": false` when draw-things-cli is missing.

1. Install draw-things-cli (about 160 MB):

```bash
brew install draw-things-cli
```

2. Copy the host into place:

```bash
mkdir -p user-data/models/anything-v3 && cp "user-additional-features/locally hosted models/user-accessible-models/anything-v3/"* user-data/models/anything-v3/ && cd user-data/models/anything-v3
```

3. Download the model and what it needs (about 3.5 GB, the only step that goes online). Skip this if you copied the `.ckpt` files too:

```bash
draw-things-cli models ensure --models-dir "$PWD" --model anything_v3_f16.ckpt
```

This brings `anything_v3_f16.ckpt` with its text encoder (`anything_v3_clip_vit_l14_f16.ckpt`) and VAE (`anything_v3_vae_f16.ckpt`). The two IP-Adapter files in this Mac's folder (`ip_adapter_plus_sd_v1.x_open_clip_h14_f16.ckpt`, `open_clip_vit_h14_vision_model_f16.ckpt`, about 1.4 GB) are for drawing from a reference picture; the host doesn't use them.

4. Check it by hand: draw one picture and look at it:

```bash
python3 serve.py --port 9106 & until curl -sf http://127.0.0.1:9106/health; do sleep 1; done; echo
curl -s -o test.png -X POST http://127.0.0.1:9106/generate -H 'Content-Type: application/json' -d '{"prompt":"a cheerful cartoon banana character waving, simple background","width":512,"height":512,"seed":42}' && open test.png
kill $!
```

5. Add it: **Connections → Image based → Generation → Locally hosted → ＋**, type `anything-v3` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

Prompts work best as short comma-separated tags (`1girl, smiling, school uniform, simple background`); `simple background` gives a plain background, and `(tag:1.2)` makes a tag stronger. It draws anime-style pictures, not photos: use it for characters and illustrations, and photos from Commons or Openverse for real places.

#### On Windows

The studio starts and stops models on Windows the same way; only the setting up differs (2026-12-24). Two models are Apple's and have a stand-in there:

| On a Mac | On Windows |
|---|---|
| Kokoro, goonj, whisper.cpp, HyperFrames | the same models |
| Apple Vision background remover | **rembg** (`rembg-cutout`), below. It works on a Mac too |
| Anything V3 with draw-things-cli | Anything V3 with **stable-diffusion.cpp**, with a different model file |

**Before you start (once)**, in PowerShell:

```powershell
winget install Python.Python.3.12
```

```powershell
winget install OpenJS.NodeJS.LTS
```

Then open a new PowerShell window **in the Pixel Studios folder** (Shift+right-click in the folder → **Open PowerShell window here**). For every model, first copy its host; this is Kokoro's, change the name (twice) for another:

```powershell
$m = "user-data/models/kokoro-voice"; New-Item -ItemType Directory -Force $m | Out-Null; Copy-Item "user-additional-features/locally hosted models/user-accessible-models/kokoro-voice/*" $m; Set-Location $m
```

**The voices and the background remover** (`kokoro-voice`, `goonj-voice`, `rembg-cutout`): install the packages inside the folder. goonj needs Python 3.11 (`winget install Python.Python.3.11`, then `py -3.11` in place of `py -3.12`):

```powershell
py -3.12 -m venv .venv; .venv\Scripts\python.exe -m pip install -r requirements.txt
```

- **Kokoro**: then `New-Item -ItemType Directory model`, and download its two files into `model` as in step 3 of its own part above, writing `curl.exe` for `curl`.
- **goonj**: then its step 3, writing `.venv\Scripts\python.exe` for `.venv/bin/python`.
- **rembg**: nothing more. It downloads its own model (about 180 MB, into `model`) the first time it starts.

**whisper.cpp** (`whisper-timing`): from [whisper.cpp's releases](https://github.com/ggml-org/whisper.cpp/releases) take `whisper-bin-x64.zip` (the newest release that has it), and unpack it so that `whisper-cli.exe` is in `bin\` or `bin\Release\` inside the model's folder. Then make a `models` folder and download the *base* model into it (step 3 of its own part, with `curl.exe`).

**HyperFrames** (`hyperframes-render`): `npm install` in its folder. It draws with Google Chrome, or Microsoft Edge.

**Anything V3** (`anything-v3`):

1. From [stable-diffusion.cpp's releases](https://github.com/leejet/stable-diffusion.cpp/releases) take the zip ending `bin-win-cpu-x64.zip` (any PC) or `bin-win-vulkan-x64.zip` (faster, with a graphics card), and unpack it into `bin\`, so there is a `bin\sd-cli.exe`.
2. Put the model beside `serve.py`: a file whose name starts with `anything` and ends `.safetensors` or `.ckpt`, for example `anything-v3-fp16-pruned.safetensors`. Its page on Hugging Face asks you to accept its licence first. **The Mac's `anything_v3_f16.ckpt` doesn't work here**: only Draw Things can read it.

The same prompt and seed give a different picture than on a Mac, because another program draws it. On the processor alone a picture can take several minutes.

Then add each one as on a Mac: **Connections → its role → Locally hosted → ＋**, choose the folder, **Autofill**, **Add**, **Test**. Autofill takes the Windows start command (`start_windows` in `pixel-host.json`) by itself.

#### If a step goes wrong

| What you see | What to do |
|---|---|
| `python3.11: command not found` | Install Python 3.11 from python.org (or use another 3.10–3.12 you have, the same way). |
| `pip` fails on `torch` | Your Python is too new for PyTorch. Use Python 3.11. |
| `'array' file not found` while building whisper | Use the `cmake -S src …` line above exactly, with the `-isystem` part. |
| The `until curl …` line never ends | The host stopped: run its start line without `&` to see what it printed. |
| `Address already in use` | Something else has that port: change `port` in its `pixel-host.json` (and on the card). |
| `./build.sh`: `xcrun: error` or `swiftc` not found | Install the Command Line Tools: `xcode-select --install`. |
| Apple Vision says *no subject found* | The picture has no clear subject (a landscape, a texture): use it as a place, or a website remover. |
| HyperFrames hangs on render | Install Google Chrome, or set `HYPERFRAMES_BROWSER_PATH` to a Chrome-based browser. |

### Adding your own model

Make a folder in `user-data/models/`, put the model in it, and write a host that answers its role's address. The hosts in `user-additional-features/locally hosted models/user-accessible-models/` are short, complete examples to copy: Python with only the standard library (`whisper-timing/serve.py`), Python with the model's packages (`kokoro-voice/serve.py`), and Node (`hyperframes-render/serve.js`).

Or ask an AI agent. Paste this into Claude Code, with your folder and role:

> Read user-additional-features/agent autopilot/agents/main.md in the Pixel Studios folder, then user-additional-features/agent autopilot/agents/local-models.md. Make a Pixel Studios host for the model in `user-data/models/<folder>/` with the role `<voice | timing | render>`: write `serve.py` (or `serve.js`) and `pixel-host.json` in that folder only, install its packages inside the folder, and test the address yourself. Don't add it to Connections; I'll do that.

Then add it in Connections and press **Test**.

### Moving models to another Mac

(To a Windows PC: move the cards, but set each model up there as in **On Windows** above. A `.venv` and built programs only work on the kind of computer they were made on.)

Copy `user-data/models/` (and `user-data/connections/local-models/`, which holds Connections cards) into the other Mac's `user-data/`. Cards keep their folder as a name inside `user-data/models/`, so they find them wherever Pixel Studios is. Tested by copying all four to another folder and starting each with no shell PATH, an empty home folder and no internet: all four worked.

They work there as copied when the other Mac has:

| Needs | Why |
|---|---|
| **Apple Silicon** (M1 or newer) and **macOS 26** or newer | whisper-cli was built here for this Mac; HyperFrames' image package and the Python packages are Apple Silicon builds |
| **Python 3.11 from python.org** (`/Library/Frameworks/Python.framework/Versions/3.11`) | goonj's and Kokoro's `.venv` point to it. A different Python, or none: rebuild the venv inside the folder (below) |
| **Node 22+** and **ffmpeg** | HyperFrames; whisper uses ffmpeg too (Homebrew or nvm are found automatically) |
| **Google Chrome** in Applications | HyperFrames' renderer (its own downloaded Chrome hangs on this Mac) |
| **draw-things-cli** (`brew install draw-things-cli`) | Anything V3; its model files only work with Draw Things |

**Rebuilding a Python model's packages** (if the other Mac has a different Python), inside its folder:

```bash
rm -rf .venv && python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

Each Python model folder has a `requirements.txt` with the exact versions used here. For whisper on an older macOS or an Intel Mac, rebuild `build/` with the cmake lines above; for HyperFrames on another kind of Mac, run `npm install` again in its folder.

**Note on goonj:** its phoneme tool (espeak-ng) can't read its data from a folder path longer than about 160 characters. When the folder is deeper than that, the host copies that data (19 MB) to the system's temporary folder once and uses it from there.

**When something goes wrong:**
- **"It stopped while starting"**: the card shows the last lines it printed (**⋮ → Its log** has more). Usually a missing package, or a path in `pixel-host.json`.
- **"Port … is in use by something else"**: another program has that port. Change `port` in `pixel-host.json` and on the card (**⋮ → Edit**).
- **"folder missing"**: the folder was moved or deleted. Edit the card's folder.
- **Too slow or out of memory**: on an 8 GB Mac, run one big model at a time (the studio tests one at a time), and prefer small or quantised models.
