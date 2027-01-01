# BiRefNet lite: cut-outs with fine edges

Cuts the subject out of a picture, keeping fine edges such as hair. Runs on any computer, on the processor.

## The exact version

**BiRefNet lite, 16-bit ONNX (onnx-community), revision de15b22ba131, with onnxruntime 1.32.0**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

| File | SHA-256 |
|---|---|
| `model_fp16.onnx` | `d39b897ceb16ae654c1731f3dba0cf9b368d9cae74b5a57459b455cc8bfec402` |

Not tried on the owner's Mac yet. The memory figures below are estimates, not measured.

## What it needs

| | |
|---|---|
| Runs on | A Mac, a Windows PC or Linux. It runs on the processor. |
| Install first | Python 3.12 |
| Room on the disk | about 0.5 GB |
| Memory while it works | about 1 GB (an estimate) |
| Licence | MIT |
| Fetched from | huggingface.co/onnx-community/BiRefNet_lite-ONNX, pypi.org |

## Set it up

**In the studio:** Connections → Background removal → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. Then press **Test** on its card.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" birefnet-lite-cutout
```

On Windows write `python` for `python3`. Then Connections → Background removal → **＋ Create** → **Agents**, press **Add** under Your own model, type `birefnet-lite-cutout`, **Autofill**, **Add**, **Test**.

Both run the same program, `setup.py` one folder up. Run again, it leaves alone what is there and right, and goes on with a download that broke off.

## What goes in `user-data/models/birefnet-lite-cutout/`

`model/` (about 0.1 GB) and `.venv/` (its packages). Nothing of the app's own is copied there, and the program that runs the model stays here.

To remove the model: take its card out of Connections, then delete that folder.

## Use less memory

The card's Settings → **Memory**: **Automatic** (the default) loads the model for the first request and lets it go after 10 minutes with nothing to do. **Low memory** lets it go after every request and runs it with one thread and no spare memory kept: the least memory, and each request starts slower. **Faster** keeps it loaded until the card's own **Idle minutes** stop the host. The card's Idle minutes also free the memory, by stopping the host. Not measured on the owner's Mac yet.

## If something goes wrong

- **“No subject found”**: the picture has no clear subject, or it is very small in a big picture; crop first.
- **Port 9113 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## In this folder

- `pixel-host.json`: its name, port and start command, its settings, and the setup's exact versions and checksums
- `serve.py`: the host: `/health` (answers without loading the model), `/cutout` (the same as the other cut-out hosts), Host and Origin checks, one request at a time, the model loaded on the first request and let go when idle or as the Memory setting says.
- `model.py`: the model's own calls (kept apart, so tests replace it with a stand-in).
- `requirements.txt`: its exact packages.
