# Clipping tools for Pixel Studios: research

*Researched 2026-11-26. Star counts, last-push dates and licences come from the GitHub API on that date. Free-plan limits come from each vendor's own pricing page unless marked otherwise. Anything I could not confirm is labelled **unverified**.*

**The question:** how to add an "Opus Clip"-style clipping feature to Pixel Studios (Java 21 + plain JS, ffmpeg, 8 GB M1). The feature finds the best moments of a long video, cuts them, reframes 16:9 to 9:16, and adds captions. Constraints: free, trusted, no paid APIs, no browser robots, no private APIs or cookies.

---

## 1. Open-source repos

### 1a. Complete "Opus Clip alternative" apps

| Repo | Stars / last push | Licence / lang | What it does | What it needs | Fit for 8 GB M1 + Java |
|---|---|---|---|---|---|
| [mutonby/openshorts](https://github.com/mutonby/openshorts) | 9,930 / 2026-11-26 | MIT / Python | Long video → 9:16 shorts. LLM picks the moments, reframes with MediaPipe + YOLOv8 (TRACK / blurred GENERAL / SPLIT / SCREENCAST layouts), faster-whisper word captions burned in as ASS | Docker. README lists 8 GB+ RAM and CPU-only by default. Gemini key needed for AI features, but `LLM_BASE_URL` can point at Ollama/llama.cpp. Its own note: 7–8B models return valid JSON, 3B models do not. Layout picking still needs Gemini. Extras (fal.ai, ElevenLabs, Upload-Post) are optional | **Poor.** Docker Desktop plus a 7–8B local LLM won't fit next to Pixel Studios in 8 GB. No macOS notes. Good code to **read and borrow ideas from** |
| [Anil-matcha/AI-Youtube-Shorts-Generator](https://github.com/Anil-matcha/AI-Youtube-Shorts-Generator) (was SamurAIGPT) | 6,580 / 2026-11-24 | MIT / Python | CLI: LLM scores transcript moments 0–100, OpenCV face tracking with smoothing, ffmpeg cuts | Default mode needs a paid **MuAPI** key. "Local" mode still needs an OpenAI or Gemini key. No local-LLM option | **No.** It requires a paid or hosted LLM, and the default path promotes a paid API |
| [ColinGPT9/clips-studio](https://github.com/ColinGPT9/clips-studio) ("Clips Kitty") | 705 / 2026-11-26 | AGPL-3.0 / Python | Most thorough scoring: transcript + loudness + scene cuts + motion + reactions, YOLOv8-pose, TalkNet active speaker | **Windows only** ("no Mac build exists"). Minimum 16 GB RAM, recommends an RTX GPU. Uses Ollama locally | **No** (Windows, 16 GB) |
| [GrepCut/OpenClipper](https://github.com/GrepCut/OpenClipper) | 71 / 2026-11-24 | MIT / TypeScript (Tauri) | Desktop app. Reframing is based on Google AutoFlip (YuNet/YOLOX + ByteTrack + camera-path planning). 20 caption styles | Windows-first (DirectML). No Mac support mentioned | **No** (Windows). Its reframe design is worth copying |
| [osbytes/reelsaw](https://github.com/osbytes/reelsaw) | 28 / 2026-11-26 | AGPL-3.0 / TypeScript | YuNet faces sampled at **4 fps**, layout chosen per segment (crop / split / stack / blur-fit), LR-ASD for the active speaker, libass karaoke captions | Docker. Supports macOS. Runs fully local with Ollama + faster-whisper. Picks `gemma3:4b` below 12 GB RAM and says small models "pick weaker moments" | **Marginal.** Small, young project, Docker overhead. Its design (YuNet at 4 fps + libass) is the best match for a Java port |
| [fralapo/clippyme](https://github.com/fralapo/clippyme) | 75 / 2026-10-14 | MIT / Python | Web UI. Active-speaker crop, camera still within each shot | Docker. Ranking needs Gemini, without it clips are split by topic but not ranked. Local Whisper fallback | **No** (Gemini for ranking) |
| [ClipsAI/clipsai](https://github.com/ClipsAI/clipsai) | 668 / **2024-01-17** | MIT / Python | Library: transcript-based clip finding and speaker-following resize | WhisperX + **pyannote (Hugging Face token)** | **No.** Unmaintained for nearly 3 years, heavy dependencies |
| [harry0703/MoneyPrinterTurbo](https://github.com/harry0703/MoneyPrinterTurbo), [RayVentura/ShortGPT](https://github.com/RayVentura/ShortGPT) | 145.8k / 2026-11 ; 8.2k / 2025-02 | MIT / Python | Make shorts *from a topic* with stock footage + TTS. **Not clipping** | LLM keys | Not relevant |

> **Security warning.** GitHub search for "auto clip" turns up near-identical repos all created on 2026-11-24, for example `kerstin24/clip-cutter-ai`, `rangel17425/video-autocut-ai` and `ahmet589/ai-video-autocut`. Each has about 60 stars, almost no code, and a README that pushes a **password-protected Windows .zip "setup.exe"**. This is a well-known malware-lure pattern. Do not download them.

### 1b. Building-block repos (the useful ones)

| Repo | Stars / last push | Licence | Role | Mac / Java fit |
|---|---|---|---|---|
| [ggml-org/whisper.cpp](https://github.com/ggml-org/whisper.cpp) | 55.5k / 2026-11-26 (release v1.9.6, 2026-11-23) | MIT | Speech-to-text with word timestamps | **Excellent.** Runs fully on the GPU via Metal on Apple Silicon. Homebrew formula `whisper.cpp` (1.9.6) provides `whisper-cli`, which outputs `-osrt -ovtt -oj -ojf` |
| [Breakthrough/PySceneDetect](https://github.com/Breakthrough/PySceneDetect) | 5.7k / 2026-11-25 (v0.7.3, 2026-11-08) | BSD-3 | Shot-cut detection → CSV | **Good.** CLI `scenedetect -i v.mp4 detect-adaptive list-scenes`. Needs Python + OpenCV, light on RAM |
| [WyattBlue/auto-editor](https://github.com/WyattBlue/auto-editor) | 6.2k / 2026-11-25 | Unlicense | Cuts silence or low motion. Exports clip sequences or Premiere/Resolve/FCP timelines | **Good.** Homebrew bottle `auto-editor` 31.10.0, written in Nim (no Python) |
| [google-ai-edge/mediapipe](https://github.com/google-ai-edge/mediapipe) | 37.9k / 2026-11-26 | Apache-2.0 | Face / pose detection (BlazeFace) | Python wheel `mediapipe 1.2.3` ships `macosx_11_0_arm64`. **AutoFlip** (Google's auto-reframe) is a *legacy solution, "Support ended"* |
| [opencv/opencv](https://github.com/opencv/opencv) + [YuNet model](https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet) | 91.7k / 2026-11-26 | Apache-2.0 / MIT model | `FaceDetectorYN`, a tiny ONNX face detector | **Best for Java.** Can run inside the JVM via [openpnp/opencv](https://github.com/openpnp/opencv) (4.9.0-0, bundles macOS arm64 natives) or [bytedeco/javacv](https://github.com/bytedeco/javacv). No Python at all |
| [SYSTRAN/faster-whisper](https://github.com/SYSTRAN/faster-whisper) | 27.0k / 2026-11-25 | MIT | Fast Whisper (CTranslate2) | Runs only on the CPU on Mac (no Metal). whisper.cpp is the better choice here |
| [m-bain/whisperX](https://github.com/m-bain/whisperX) | 25.7k / 2026-11-21 | BSD-2 | Word alignment + diarization | Diarization needs a pyannote/HF token and more RAM. Skip |
| [m1guelpf/auto-subtitle](https://github.com/m1guelpf/auto-subtitle) | 2.3k / **2024-07-12** | MIT | Whisper → burned subtitles | Stale and uses PyTorch Whisper. Trivial to replicate with whisper.cpp + ffmpeg |
| [linto-ai/whisper-timestamped](https://github.com/linto-ai/whisper-timestamped) | 2.9k / 2026-09-28 | **AGPL-3.0** | Word timestamps | Not needed: whisper.cpp already gives word timestamps |
| [jianfch/stable-ts](https://github.com/jianfch/stable-ts) | 2.3k / **archived** | MIT | Timestamp stabilising | Archived. Skip |
| [ultralytics/ultralytics](https://github.com/ultralytics/ultralytics) (YOLO) | 63.8k | **AGPL-3.0** | Person/object tracking | Works, but AGPL and a PyTorch install. YuNet/MediaPipe are enough for faces |

Homebrew also has `whisperkit-cli` 1.1.1 (Apple's Core ML Whisper) and `openai-whisper`. **Unverified:** I did not benchmark WhisperKit against whisper.cpp.

---

## 2. Free websites and services

| Service | Free plan (from its pricing page) | Official API | Automation / content terms |
|---|---|---|---|
| [OpusClip](https://www.opus.pro/pricing) | Free tier exists. Watermarked, up to 1080p, clips expire after **3 days**. The page doesn't state the credit count. Third-party guides say **60 credits ≈ 60 min of source per month** (**unverified** on opus.pro). Paid: $15 / $29 | Only on **Pro ($29)** and Business | [ToS](https://www.opus.pro/terms-of-service) bans scraping "through use of manual or automated means" and reverse engineering. Licence over uploads is "perpetual, sublicensable, irrevocable, and worldwide" (to operate the service; public submissions also usable for marketing) |
| [Vizard](https://vizard.ai/pricing) | **60 credits/month**, watermark, **720p** export, 10-min export length, uploads ≤60 min / 1 GB, 3-day storage | "Clipping API" appears to be on paid plans only (the table uses images, so **partly unverified**) | Not reviewed |
| [Klap](https://klap.app/pricing) | Trial on **one video**. "Downloading and posting clips needs a paid plan" | Paid self-serve API ($0.44 per input, $0.32 per short, $0.48 per export) | Not reviewed |
| [Submagic](https://www.submagic.co/pricing) | "Try for free", no limits stated. **Magic Clips (long → short) is paid-only** | Paid (Business; small allowance on lower tiers) | Not reviewed |
| [Kapwing](https://www.kapwing.com/pricing) | **720p**, watermark, 4 min per export, 30 export-minutes/month, 10 AI credits (≈10 min of subtitles) | No public API listed (MCP connector only) | Not reviewed |
| [CapCut](https://capcut.com/desktop/long-video-to-shorts) (desktop) | Marketing pages say "long video to shorts" is free. CapCut's own [help page (Apr 2026)](https://www.capcut.com/help/why-do-i-have-to-pay-for-auto-reframe) says **Auto Reframe now requires Pro**. Watermark rules conflict between sources (**unverified**) | No public API | ToS grants ByteDance an "irrevocable … perpetual, worldwide" licence over user content. This caused a [June 2025 controversy](https://www.techradar.com/pro/popular-video-editing-app-capcut-wants-to-use-any-content-you-produce-for-free-forever-heres-what-you-should-know); CapCut says the clause [was not new](https://capcut.com/resource/about-capcut-terms-of-service) |

**What this means:** every free plan is a **manual trial**. Each one has a watermark, 720p output, 3-day expiry or paid-only download. Every official API is paid. Wiring any of them into Pixel Studios would break the user's rules (paid API, or browser robots against the ToS). The most they can be is an optional "open this site yourself" link.

---

## 3. Building blocks callable from Java (ProcessBuilder), no paid APIs

The installed ffmpeg is **7.1.1** and includes `scdet`, `silencedetect`, `ebur128`, `cropdetect`, `freezedetect`, `blurdetect`, `select`, `sendcmd`, `zoompan`, `crop` (supports commands), `subtitles` and `ass` (libass present).

| Job | Tool / command | Notes |
|---|---|---|
| Shot cuts | `ffmpeg -i in.mp4 -vf "scdet=threshold=10" -f null -` (parse `lavfi.scd.time`), or `select='gt(scene,0.3)',metadata=print` | Zero install. PySceneDetect `detect-adaptive` is more robust and gives a clean CSV |
| Silence / dead air | `-af silencedetect=noise=-35dB:d=0.6` | Parse `silence_start` / `silence_end` from stderr. Or `auto-editor --edit audio:-19dB` |
| Loudness peaks (excitement) | `-af ebur128=metadata=1` or `astats` | Per-second loudness curve. A cheap highlight signal |
| Letterbox / black bars | `cropdetect` | Needed before reframing AI clips that are pillarboxed |
| Frozen / blurry frames | `freezedetect`, `blurdetect` | Useful for **AI-generated clips**, which often have dead or smeared stretches |
| Transcript + word times | `whisper-cli -m ggml-base.en.bin -f in.wav -ojf -osrt -ml 1 -sow --vad -vm silero.bin` | Input must be 16 kHz mono WAV: `ffmpeg -i in.mp4 -ar 16000 -ac 1 -c:a pcm_s16le in.wav` |
| Captions burned | Java writes an `.ass` file (style, `\k` karaoke tags per word) → `ffmpeg -vf "ass=clip.ass"` | Full control over Reels-style captions with no extra dependency |
| Reframe | `crop=w=ih*9/16:h=ih:x='<expr of t>':y=0,scale=1080:1920`, or `sendcmd` with a per-time x file | Java computes x(t) from face detections (below) |
| ffmpeg-native Whisper | `whisper` audio filter (`model=…:destination=out.srt:format=srt`) | Needs ffmpeg built with `--enable-whisper` (FFmpeg 8+). **Your 7.1.1 does not have it.** Whether Homebrew's ffmpeg enables it is **unverified**. Calling `whisper-cli` directly is simpler |

**whisper.cpp model memory** (from its README):

| Model | Disk | RAM |
|---|---|---|
| tiny | 75 MiB | ~273 MB |
| base | 142 MiB | ~388 MB |
| small | 466 MiB | ~852 MB |
| medium | 1.5 GiB | ~2.1 GB |
| large | 2.9 GiB | ~3.9 GB |

`large-v3-turbo` and quantized models (`q5_0`, etc.) also exist, but the README gives no RAM figure for them. **Recommendation for 8 GB: `small` or `base.en`, optionally quantized.** Optional Silero VAD (`--vad`) skips non-speech, which matters for music-only AI clips.

**Auto-reframe recipe (all local, light):**
1. Split the source into shots (scdet or PySceneDetect).
2. Sample frames at 2–4 fps (`ffmpeg -vf fps=4 -f image2pipe`), or decode with JavaCV.
3. Detect faces with **OpenCV `FaceDetectorYN` + YuNet** inside Java (openpnp/opencv jar). MediaPipe in Python is the alternative. Each detector is a small model of a few MB.
4. Within each shot, either hold one static crop (median face centre, as clippyme does), or smooth x(t) with a dead-zone and an exponential moving average so the frame doesn't jitter.
5. If there is no face, fall back to motion centroid, saliency or centre crop. If the subject is too wide, fall back to "fit over blurred background" (`split[a][b];[a]scale…,boxblur…[bg];[bg][b]overlay`).
6. Render once with ffmpeg crop + scale + ass.

This is the same layout logic used by openshorts, reelsaw and OpenClipper, written without Python or Docker.

**Highlight scoring without an LLM:** a weighted score per candidate window (15–60 s) built from:
- loudness rise (ebur128)
- speech density and keywords (whisper words per second, "!", questions, names)
- shot-cut rate and motion
- penalties for silence, freeze or blur
- snapping to sentence boundaries from whisper segments and to shot cuts

**Optional local LLM:** a 3–4B model in Ollama or llama.cpp could re-rank the top 10 windows. On 8 GB alongside Pixel Studios this is tight, and openshorts and reelsaw both say small models give weaker or invalid picks. Keep it optional and off by default.

---

## 4. Recommendation for Pixel Studios

### Ranked options

| Rank | Approach | Trust | Results | Ease | Honest limits |
|---|---|---|---|---|---|
| **1** | **Build a local "Clip" pipeline in Java** around ffmpeg + whisper.cpp + OpenCV-Java/YuNet, with heuristic highlight scoring and the user picking from a ranked list | Highest. Everything is MIT/BSD/Apache, offline, nothing uploaded | Cutting, captions and reframing: **as good as the paid sites**. Choosing "viral" moments automatically: **weaker** than Opus (no big LLM). The user's eye makes up for it | Medium: about 4 modules, each a ProcessBuilder call or a small Java class | Face-following is for people. For AI clips with animals, cars or landscapes, use a motion or centre crop or blurred-background fit |
| 2 | Same as 1, plus an **optional** local small LLM (Ollama, 3–4B) to re-rank candidates | High (local) | Small gain on talky videos | Easy to add later | RAM pressure on 8 GB, unreliable JSON from small models. Off by default |
| 3 | Add **PySceneDetect / auto-editor** as optional external tools | High (popular, active, permissive) | Better shot boundaries and silence trimming | Easy (`pip` / `brew`), CLI → CSV | Adds a Python or Nim dependency. ffmpeg `scdet` / `silencedetect` cover 80% of it with zero install |
| 4 | Run **openshorts** or **reelsaw** as an external Docker service | Medium (young or busy projects, many moving parts) | Best automatic results of the open tools | Hard on this machine | Docker Desktop + 7B LLM won't fit in 8 GB alongside the app. Use them as **reference code**, not dependencies |
| 5 | **Free websites** (OpusClip, Vizard, Kapwing, CapCut) used **manually** by the user | Medium. Broad content licences (CapCut, OpusClip) | Best "find the viral moment" picking | Zero code | Watermark, 720p or 3-day expiry, minute caps. APIs are paid. Automation is forbidden or against the user's rules. At most an "open in browser" link |

### Suggested build order (each step useful alone)
1. **Captions:** whisper.cpp (`small`/`base`) → word JSON → ASS karaoke styles → `ffmpeg ass=`. This also improves the existing Reels output.
2. **Cut list:** scdet + silencedetect + ebur128 → candidate windows → simple score → a UI list with a preview of each window. The user ticks which to keep.
3. **Reframe:** YuNet face track per shot → static or smoothed crop, with blur-fit fallback → 1080×1920.
4. **Polish:** filler and silence trim (auto-editor-style), hook title overlay, batch export.
5. *(Optional)* Ollama re-rank toggle.

### Important caveat for this project
Pixel Studios' sources are **AI-generated clips**, which often have **no speech**. Transcript-based highlight finding (what Opus and most repos rely on) won't help with those. Visual signals (motion, shot cuts, freeze/blur rejection) and the user's own pick matter more. Captions there are titles or narration, not transcripts.

### Not verified
- OpusClip's exact free credit count (third-party sources say 60/month).
- Vizard API tier (shown as images on the pricing page).
- CapCut's free watermark rules.
- RAM use of whisper.cpp `large-v3-turbo` and quantized models.
- Whether Homebrew ffmpeg ships with `--enable-whisper`.
- No tool was installed or benchmarked on this Mac. All speed and RAM figures are from project docs.
