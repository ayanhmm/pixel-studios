# multilingual-e5-small: search by meaning

Reads short texts for Semantic search, so “the sea” finds “ocean waves”. Hindi, English and about 100 other languages.

## The exact version

**multilingual-e5-small, 8-bit ONNX (Xenova), revision 761b726dd34f, with onnxruntime 1.32.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `model_quantized.onnx` | `f80102d3f2a1229f387d3c81909990d8945513e347b0eab049f7de3c6f98c193` |
| `config.json` | `cb99455288675345e1a4f411438d5d0adbba5fbd3a67ea4fb03c015433b996c1` |
| `tokenizer.json` | `0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39` |
| `tokenizer_config.json` | `a1d6bc8734a6f635dc158508bef000f8e2e5a759c7d92f984b2c86e5ff53425b` |

Tried on an 8 GB M1 on 2026-12-30: it gives the same numbers as the program that was in its own folder. Not tried on Windows.

## What it needs

| | |
|---|---|
| Runs on | A Mac or a Windows PC. It runs on the processor. |
| Install first | Python 3.11 |
| Room on the disk | about 0.4 GB |
| Memory while it works | about 0.4 GB (measured) |
| Licence | MIT |
| Fetched from | huggingface.co/Xenova/multilingual-e5-small, pypi.org |

## Set it up

**In the studio:** Connections → AI agents → Semantic index → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" multilingual-e5-small
```

On Windows write `python` for `python3`. Then Connections → AI agents → Semantic index → **＋ Create** → **Agents**, press **Add** under Your own model, type `multilingual-e5-small`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/multilingual-e5-small/`

`models/` (129 MB) and `venv/` (its packages, 190 MB). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

- **Memory**: *Automatic*, the default, keeps the model loaded until the card's Idle minutes pass, as before. *Low memory* lets it go after every request, with onnxruntime keeping no spare memory and using one thread, so building the semantic index takes longer. Not measured on the owner's Mac yet.
- **Texts at a time**: *All of a request*, the default, as before; 8 or 1 needs less memory at once and is slower. The vectors are the same.

## If something goes wrong

- **Search gives odd results**: set the lowest score near 0.80 and the close-match score near 0.86 in Connections → AI agents → Semantic index.
- **Its folder has `venv`, not `.venv`**: that is right for this one.
- **Port 9110 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program
- `requirements.txt`: its exact packages
