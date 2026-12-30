# qwen3-tts-voice

A voice model run on this Mac (Apple silicon only): the studio starts `serve.py` and talks to it over localhost
(`pixel-host.json` describes it, including what it can act: written directions, a voice description and a fixed seed).
How to set it up, its sizes and how to remove it: the add-on's `guide/08-local-models.md`.

- `serve.py`: the host (the same file in every expressive voice host): `/health`, `/speak`, Host and Origin checks, one
  line at a time, the model loaded on the first line and let go when idle, a clear message when memory is short.
- `engine.py`: what this model is (name, limits, ready voices) and how a request becomes the model's instruction; it
  refuses Devanagari text and names goonj.
- `model.py`: the model's own calls through mlx-audio (kept apart, so tests replace it with a stand-in).
- `setup.py`: downloads the model once, from one exact revision, and only its safetensors and settings.
- `requirements.txt`: the exact packages, checked for Python 3.12 on an Apple silicon Mac.

Nothing here is committed but code: the downloaded `weights/` and `.venv/` stay in the copy under `user-data/models/`.
