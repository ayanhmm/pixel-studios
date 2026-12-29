# indic-mio-voice

A voice model run on this computer (a Mac's GPU through MPS, else the CPU): the studio starts `serve.py` and talks to it
over localhost (`pixel-host.json` describes it, including the emotions it acts and the tag for each, and that it needs
a voice sample). How to set it up, its sizes and how to remove it: the add-on's `guide/08-local-models.md`.

- `serve.py`: the host (the same file in every expressive voice host): `/health`, `/speak`, Host and Origin checks, one
  line at a time, the model loaded on the first line and let go when idle, a clear message when memory is short.
- `engine.py`: what this model is (name, limits) and how a request becomes sentences with emotion tags; it reads the
  tags from `pixel-host.json`.
- `model.py`: the model's own calls: Indic-Mio with transformers, MioCodec for the sound and the voice sample, and WavLM
  Base+ loaded from safetensors in place of torchaudio's pickled download (kept apart, so tests replace it).
- `setup.py`: downloads the three models once, each from one exact revision, and only their safetensors and settings.
- `requirements.txt`: the exact packages, checked for Python 3.12 on an Apple silicon Mac.

Nothing here is committed but code: the downloaded `weights/`, `.venv/` and any voice sample stay out of the repository.
