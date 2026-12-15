# Test data

`golden_f2.json`: what the `golden_f2` import group must still give. `stand_in_host.py`: a stand-in model host the
studio starts (it starts its hosts with Python). `fake_embedder.py`: a stand-in embedder (no real
model): `POST /embed {texts}` answers 64 numbers a text, words that mean the same thing (sea, ocean, waves…) sharing one,
so they come out close; a text with `FAIL` in it gets a 500. The semantic search and Auto-pilot tests use it.
