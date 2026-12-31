"""The model's own calls (onnxruntime, numpy, ffmpeg), kept apart so the host can be tested without the model.
Nothing in the model's own folder (PS_FOLDER) is changed."""
import gc
import os
import subprocess
from pathlib import Path

HERE = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent)   # the model's own folder: this program runs from the app
WEIGHTS = HERE / "model" / "sig_bak_ovr.onnx"
FILES = [WEIGHTS]
RATE = 16000
LONGEST = 120   # seconds read at the most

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
    return {"sess": _session(WEIGHTS, low)}


def sound(path, at_least):
    """The file as one channel at 16 kHz (float32), the first 2 minutes at most, repeated until it is at least one window long."""
    import numpy as np
    try:
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-t", str(LONGEST), "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"],
                             capture_output=True, timeout=300).stdout
    except (OSError, subprocess.SubprocessError):
        raise ValueError("Can't read the sound: ffmpeg is needed.") from None
    audio = np.frombuffer(raw, dtype=np.float32)
    if audio.size == 0:
        raise ValueError("No sound could be read from the file.")
    while audio.size < at_least:
        audio = np.append(audio, audio)
    return audio


def raw_scores(m, window):
    """The model's raw (speech, background, overall) for one 9.01 s window."""
    import numpy as np
    out = m["sess"].run(None, {"input_1": np.asarray(window, dtype=np.float32)[None, :]})[0][0]
    return float(out[0]), float(out[1]), float(out[2])
