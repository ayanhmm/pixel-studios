# Anything V3: anime-style pictures

Anime-style characters and backgrounds from short English tags, made on this computer. Not for photos, for words in the picture, or for several people touching.

## The exact version

**Anything V3 as Draw Things packs it (anything_v3_f16.ckpt), with draw-things-cli 26.1023.0; on Windows stable-diffusion.cpp master-1352-400a530**

This is the version the program here was written for.

| File | SHA-256 |
|---|---|
| `sd-master-400a530-bin-win-cpu-x64.zip (Windows)` | `3e33a8c40f7527dcf2a9e0942f44df200529badc1ba7e747c3bc023dcd7e4be0` |
| `anything_v3_f16.ckpt` | `f4354727512d6b6a2d5e4cf783fdc8475e7981c50b9f387bc93317c22299e505` |
| `anything_v3_clip_vit_l14_f16.ckpt` | `5f1311561bdac6d43e4b3bacbee8c257bf788e6c86b3c69c68247a9abab1050d` |
| `anything_v3_vae_f16.ckpt` | `3b7d16260a7d211416739285f97d53354b332cfceadb2b7191817f4e1cfb5d57` |

Tried on an 8 GB M1 on 2026-12-30: 512 × 512 in 44 s.

## What it needs

| | |
|---|---|
| Runs on | A Mac with Apple silicon, or a Windows PC with a different model file (below). |
| Install first | On a Mac draw-things-cli (`brew install draw-things-cli`, about 160 MB) |
| Room on the disk | about 2.2 GB |
| Memory while it works | about 2.3 GB (measured) |
| Licence | CreativeML OpenRAIL-M (the model), GPL-3.0 (draw-things-cli), MIT (stable-diffusion.cpp) |
| Fetched from | Draw Things' own model downloads |

## Set it up

**In the studio:** Connections → Image based → Generation → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" anything-v3
```

On Windows write `python` for `python3`. Then Connections → Image based → Generation → **＋ Create** → **Agents**, press **Add** under Your own model, type `anything-v3`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

**On Windows** the setup fetches stable-diffusion.cpp, and you put the model file into the folder yourself, because its page asks you to accept a licence: a file whose name starts with `anything` and ends in `.safetensors` or `.ckpt`, such as `anything-v3-fp16-pruned.safetensors`. No exact file has been tried there. The Mac's files don't work on Windows.

## What goes in `user-data/models/anything-v3/`

The three `.ckpt` files on a Mac (2.1 GB); `bin/` and the model file on Windows. Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

**Largest side of a picture** (the card's Settings tab): 768 pixels, the default, as before; 640 or 512 is quicker and needs less memory, with less detail. The shape you ask for stays the same. Not measured on the owner's Mac yet.

## If something goes wrong

- **Another draw-things-cli**: `brew` installs its newest one, which may differ from the version here. `ls /opt/homebrew/Cellar/draw-things-cli` shows yours.
- **Out of memory**: don't run it beside a voice model or a render on an 8 GB Mac.
- **Only Draw Things can read the Mac's `.ckpt` files**, not ComfyUI or diffusers.
- Every picture is asked for fully clothed and safe for everyone, whatever the request says. That is on purpose.
- **Port 9106 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program (Python's standard library only)
