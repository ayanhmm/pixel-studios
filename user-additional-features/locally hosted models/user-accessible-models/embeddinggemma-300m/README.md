# EmbeddingGemma 300M: a multilingual embedder

An embedder for Semantic search, in English, Hindi and over 100 other languages. Google's Gemma licence applies: read its use rules before you use it.

## The exact version

**EmbeddingGemma 300M, 4-bit ONNX (onnx-community), revision 5090578d9565, with onnxruntime 1.32.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `model_q4.onnx` | `ad1dfee81a70f7944b9b9d1cc6e48075b832881cf33fab2f2b248be78f3f0043` |
| `model_q4.onnx_data` | `599962c3143b040de2dd05e5975be3e9091dd067cacc6a8f7186e3203bab9e02` |
| `tokenizer.json` | `4dda02faaf32bc91031dc8c88457ac272b00c1016cc679757d1c441b248b9c47` |

The licence is Google's Gemma terms of use, with Google's prohibited use policy. It is not an open-source licence: it allows use and sharing, with rules on what it may be used for.

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac, a Windows PC or Linux. It runs on the processor. |
| Install first | Python 3.12 |
| Room on the disk | about 0.5 GB |
| Memory while it works | about 0.6 GB (an estimate) |
| Licence | Gemma terms of use (with Google's prohibited use policy) |
| Fetched from | huggingface.co/onnx-community/embeddinggemma-300m-ONNX, pypi.org |

## Set it up

**In the studio:** Connections → AI agents → Semantic index → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" embeddinggemma-300m
```

On Windows write `python` for `python3`. Then Connections → AI agents → Semantic index → **＋ Create** → **Agents**, press **Add** under Your own model, type `embeddinggemma-300m`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/embeddinggemma-300m/`

`model/` (about 0.2 GB) and `.venv/` (its packages). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

The card's Settings → **Memory**: **Automatic** (the default) loads the model for the first request and lets it go after 10 minutes with nothing to do. **Low memory** lets it go after every request and runs it with one thread and no spare memory kept: the least memory, and each request starts slower. **Faster** keeps it loaded until the card's own **Idle minutes** stop the host. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

Settings → **Texts at a time** (1, 8 or all; all unless changed): fewer texts at a time keep the memory it needs while working lower, and take longer for a big Catalog. The vectors are the same.

## If something goes wrong

- **Search finds nothing after switching**: the semantic index is rebuilt for it; set the lowest and close-match scores again.
- **Port 9116 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its settings, and the setup's exact versions and checksums
- `serve.py`: the host: `/health` (answers without loading the model), `/embed`, Host and Origin checks, one request at a time, the model loaded on the first request and let go when idle or as the Memory setting says.
- `model.py`: the model's own calls (kept apart, so tests replace it with a stand-in).
- `requirements.txt`: its exact packages.
