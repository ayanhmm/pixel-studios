# user-accessible-models

The small programs that run a model on this Mac and answer the studio over localhost, one folder each. They belong to the **locally hosted models** add-on (until 2026-12-13 they were in `src/main/python/model-hosts/`). The studio doesn't run them from here: you copy one into `user-data/models/<name>/` (see the add-on's guide, `guide/08-local-models.md`), and its `pixel-host.json` says how it is started. A saved start command that still names the old place is pointed here when the model starts.

- `anything-v3/`: pictures (draw-things-cli on a Mac, stable-diffusion.cpp on Windows)
- `apple-vision-cutout/`: background removal (Apple's Vision)
- `goonj-voice/`, `kokoro-voice/`: voices
- `qwen3-tts-voice/`, `indic-mio-voice/`: voices that act (directions and a voice description; emotion tags and a voice sample)
- `hyperframes-render/`: video renderer (Node)
- `rembg-cutout/`: background removal on Windows, a Mac or Linux (rembg)
- `whisper-timing/`: word timings

The small files the studio sends a model when you press Test are in the add-on's `samples/`.
