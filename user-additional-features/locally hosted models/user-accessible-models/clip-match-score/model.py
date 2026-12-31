"""The model's own calls (onnxruntime, numpy, Pillow, tokenizers, ffmpeg), kept apart so the host can be tested without the model.
Nothing in the model's own folder (PS_FOLDER) is changed."""
import gc
import os
import subprocess
import tempfile
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
WEIGHTS = HERE / "model" / "model_quantized.onnx"
TOKENIZER = HERE / "model" / "tokenizer.json"
FILES = [WEIGHTS, TOKENIZER]
SIDE = 224
MAX_TOKENS = 77
MEAN = (0.48145466, 0.4578275, 0.40821073)
STD = (0.26862954, 0.26130258, 0.27577711)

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
    from tokenizers import Tokenizer
    tok = Tokenizer.from_file(str(TOKENIZER))
    tok.enable_truncation(max_length=MAX_TOKENS)   # the end token is kept: it is added after the cut
    sess = _session(WEIGHTS, low)
    return {"tok": tok, "sess": sess, "inputs": {i.name for i in sess.get_inputs()}, "outputs": [o.name for o in sess.get_outputs()]}


def picture(path):
    from PIL import Image, ImageOps
    try:
        return ImageOps.exif_transpose(Image.open(path)).convert("RGB")
    except Exception as e:   # noqa: BLE001
        raise ValueError(f"Can't read the picture: {e}") from None


def _pixels(img):
    """Shortest side to 224 (bicubic), the centre 224 x 224, scaled and normalised, channels first."""
    import numpy as np
    from PIL import Image
    w, h = img.size
    k = SIDE / min(w, h)
    img = img.resize((max(SIDE, round(w * k)), max(SIDE, round(h * k))), Image.BICUBIC)
    left, top = (img.width - SIDE) // 2, (img.height - SIDE) // 2
    x = np.asarray(img.crop((left, top, left + SIDE, top + SIDE)), dtype=np.float32) / 255.0
    x = (x - np.array(MEAN, dtype=np.float32)) / np.array(STD, dtype=np.float32)
    return x.transpose(2, 0, 1)


def vectors(m, pictures, text):
    """(text vector, [picture vectors]) from one run of the model."""
    import numpy as np
    enc = m["tok"].encode(text)
    feeds = {"input_ids": np.array([enc.ids], dtype=np.int64), "pixel_values": np.stack([_pixels(p) for p in pictures])}
    if "attention_mask" in m["inputs"]:
        feeds["attention_mask"] = np.array([enc.attention_mask], dtype=np.int64)
    out = dict(zip(m["outputs"], m["sess"].run(None, feeds)))
    return [float(v) for v in out["text_embeds"][0]], [[float(v) for v in row] for row in out["image_embeds"]]


def seconds(path):
    """A video's length, from ffprobe (it comes with ffmpeg)."""
    try:
        out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                             capture_output=True, text=True, timeout=60).stdout.strip()
        return float(out)
    except (OSError, ValueError, subprocess.SubprocessError):
        raise ValueError("Can't read the video: ffmpeg is needed (and its ffprobe).") from None


def frames(path, times):
    """One picture of the video at each time, with ffmpeg."""
    out = []
    with tempfile.TemporaryDirectory(prefix="ps-clip-") as d:
        for i, t in enumerate(times):
            f = os.path.join(d, f"{i}.png")
            subprocess.run(["ffmpeg", "-v", "error", "-ss", str(t), "-i", path, "-frames:v", "1", "-y", f],
                           capture_output=True, timeout=120)
            if os.path.isfile(f):
                out.append(picture(f))
    return out
