# rembg: cuts the subject out of a picture, on Windows too

What Windows uses in place of Apple Vision. On a Mac, Apple Vision is lighter and faster.

## The exact version

**rembg 2.0.98 with the IS-Net model isnet-general-use**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

**Not tried on this Mac.** rembg 2.0.98 was the newest on 2026-12-30 and is pinned here so everyone gets the same one; GitHub's Windows check sets it up and cuts out a picture whenever these files change. The packages rembg brings along are not pinned.

## What it needs

| | |
|---|---|
| Runs on | A Mac, a Windows PC or Linux. It runs on the processor. |
| Install first | Python 3.12 |
| Room on the disk | about 0.8 GB (an estimate) |
| Memory while it works | not measured |
| Licence | MIT (rembg), Apache 2.0 (the model) |
| Fetched from | pypi.org, github.com/danielgatis/rembg (the model, about 180 MB, the first time it starts) |

## Set it up

**In the studio:** Connections → Background removal → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" rembg-cutout
```

On Windows write `python` for `python3`. Then Connections → Background removal → **＋ Create** → **Agents**, press **Add** under Your own model, type `rembg-cutout`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/rembg-cutout/`

`.venv/` (its packages) and `model/` (about 180 MB, fetched by rembg the first time it starts). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

**Memory** (the card's Settings tab): *Automatic*, the default, loads the model once when the program starts, as before. *Low memory* loads it for each picture and lets it go after, with onnxruntime keeping no spare memory and using one thread, so each picture takes a few seconds longer. Not measured on the owner's Mac yet.

## If something goes wrong

- **The first start takes minutes**: it is downloading its model. Later starts don't go online.
- **Port 9107 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, and the setup's exact versions
- `serve.py`: the program
- `requirements.txt`: its packages
