"""The model's own calls (onnxruntime, numpy, Pillow), kept apart so the host can be tested without the model.
Nothing in the model's own folder (PS_FOLDER) is changed."""
import gc
import io
import os
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
WEIGHTS = HERE / "model" / "model_fp16.onnx"
FILES = [WEIGHTS]
SIDE = 1024
MEAN = (0.485, 0.456, 0.406)
STD = (0.229, 0.224, 0.225)
SEEN = 24   # a pixel at least this solid (of 255) counts as the subject

def _session(path, low):
    """An onnxruntime session on the processor. Low memory: no memory arena, no memory pattern, one thread."""
    import onnxruntime as ort
    opts = ort.SessionOptions()
    if low:
        opts.enable_cpu_mem_arena = False
        opts.enable_mem_pattern = False
        opts.intra_op_num_threads = 1
    else:
        opts.intra_op_num_threads = 2    # keep the computer usable while it works
    return ort.InferenceSession(str(path), opts, providers=["CPUExecutionProvider"])


def missing():
    """The downloaded files that are not there (checked without loading anything)."""
    return [str(f.relative_to(HERE)) for f in FILES if not f.is_file()]


def unload(m):
    m.clear()
    gc.collect()


def load(low=False):
    sess = _session(WEIGHTS, low)
    first = sess.get_inputs()[0]
    return {"sess": sess, "input": first.name, "half": "float16" in (first.type or "")}


def cutout(m, data, crop):
    import numpy as np
    from PIL import Image, ImageOps
    try:
        picture = ImageOps.exif_transpose(Image.open(io.BytesIO(data))).convert("RGB")
    except Exception as e:   # noqa: BLE001
        raise ValueError(f"Can't read the picture: {e}") from None
    x = np.asarray(picture.resize((SIDE, SIDE), Image.BILINEAR), dtype=np.float32) / 255.0
    x = (x - np.array(MEAN, dtype=np.float32)) / np.array(STD, dtype=np.float32)
    x = x.transpose(2, 0, 1)[None].astype(np.float16 if m["half"] else np.float32)
    mask = np.squeeze(np.asarray(m["sess"].run(None, {m["input"]: x})[-1], dtype=np.float32))   # the last output is the finest mask
    if mask.ndim != 2:
        mask = mask.reshape(mask.shape[-2:])
    if mask.min() < 0 or mask.max() > 1:   # raw values: made 0 to 1
        mask = 1.0 / (1.0 + np.exp(-mask))
    alpha = Image.fromarray((np.clip(mask, 0, 1) * 255).astype(np.uint8)).resize(picture.size, Image.BILINEAR)
    cut = picture.convert("RGBA")
    cut.putalpha(alpha)
    box = alpha.point(lambda a: 255 if a >= SEEN else 0).getbbox()
    if box is None:
        raise LookupError("No subject found in the picture.")
    if crop:
        cut = cut.crop(box)
    out = io.BytesIO()
    cut.save(out, "PNG")
    return out.getvalue(), {"subjects": 1, "width": cut.width, "height": cut.height}
