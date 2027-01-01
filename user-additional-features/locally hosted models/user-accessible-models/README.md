# user-accessible-models

The small programs that run a model on this Mac and answer the studio over localhost, one folder each. They belong to the **locally hosted models** add-on (until 2026-12-13 they were in `src/main/python/model-hosts/`). All of them are run from here (since 2026-12-30: `{hosts}` in the start command in its `pixel-host.json`), so a model's folder in `user-data/models/<name>/` holds only the download and its packages. Each folder's README says how to set the model up and which exact version it works with. A saved start command that still names the old place is pointed here when the model starts.

- `setup.py`: sets one up, from the exact versions in its `pixel-host.json` (`setup`); the studio's Set up button runs it too. A new model needs a `setup` part and a README that names the same version (the `model_setup` tests compare them)
- `anything-v3/`: pictures (draw-things-cli on a Mac, stable-diffusion.cpp on Windows)
- `dreamshaper-v8/`: painted and semi-real pictures (draw-things-cli, Mac only)
- `apple-vision-cutout/`: background removal (Apple's Vision)
- `birefnet-lite-cutout/`: background removal with fine edges (onnxruntime, any computer)
- `clip-match-score/`, `dnsmos-voice-score/`: scorers (how well a picture or video matches a description; how clean a voice recording sounds)
- `goonj-voice/`, `kokoro-voice/`: voices
- `qwen3-tts-voice/`, `indic-mio-voice/`: voices that act (directions and a voice description; emotion tags and a voice sample)
- `qwen3-tts-small-voices/`, `qwen3-tts-small-copy/`: smaller Qwen3-TTS voices (nine ready voices; the voice of a sample), English only
- `indextts-voice/`: the voice of a sample with the emotion of another recording, English only
- `hyperframes-render/`: video renderer (Node)
- `multilingual-e5-small/`, `embeddinggemma-300m/`: search by meaning (embedders)
- `rembg-cutout/`: background removal on Windows, a Mac or Linux (rembg)
- `whisper-timing/`: word timings

Most models have **settings** (2026-12-31), such as Memory: the card's Settings tab shows them, and the program reads each as `PS_SET_<KEY>`. With none set, every model works as it did before; the guide's "Settings of each model" lists them all.

The small files the studio sends a model when you press Test are in the add-on's `samples/`.
