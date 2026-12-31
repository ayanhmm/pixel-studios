# Test data

`golden_f2.json`: what the `golden_f2` import group must still give. `stand_in_host.py`: a stand-in model host the
studio starts (it starts its hosts with Python). `fake_embedder.py`: a stand-in embedder (no real
model): `POST /embed {texts}` answers 64 numbers a text, words that mean the same thing (sea, ocean, waves…) sharing one,
so they come out close; a text with `FAIL` in it gets a 500. The semantic search and Auto-pilot tests use it.

`recording_voice_host.py`: a stand-in voice host that writes down each `/speak` request in `requests.jsonl` in its folder
(the acting voices tests read it). `stand_in_voice_model.py`: takes the place of an expressive voice host's `model.py`,
so its real `serve.py` and `engine.py` are tested with no model: it writes each call in `calls.jsonl`.

`stand_in_onnx_model.py`: takes the place of the `model.py` of the onnxruntime hosts (BiRefNet lite, CLIP, DNSMOS,
EmbeddingGemma), so their real `serve.py` is tested with no model: it writes each call in `calls.jsonl` and answers fixed
numbers. `stand_in_draw_things.py`: a stand-in `draw-things-cli` for the DreamShaper host: it writes its arguments in
`cli.jsonl` and makes a small picture.

`stand_in_python_libs.py`: writes stand-ins for the libraries the older local model hosts import (onnxruntime, tokenizers,
kokoro-onnx, rembg, torch, kokoro, misaki, phonemizer and a few more) into a host's test folder, so their real `serve.py`
starts with no model and shows, in `calls.jsonl`, what it asks of each library with and without a setting.
