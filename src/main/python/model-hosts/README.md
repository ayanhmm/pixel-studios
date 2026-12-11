# src/main/python/model-hosts

The small programs that run a model on this Mac and answer the studio over localhost, one folder each. The studio doesn't run them from here: you copy one into `user-data/models/<name>/` (see **Local models** in the app's README), and its `pixel-host.json` says how it is started.

- `anything-v3/`: pictures (draw-things-cli)
- `apple-vision-cutout/`: background removal (Apple's Vision)
- `goonj-voice/`, `kokoro-voice/`: voices
- `hyperframes-render/`: video renderer (Node)
- `whisper-timing/`: word timings
- `samples/`: not a host: the small files the studio sends a model when you press Test
