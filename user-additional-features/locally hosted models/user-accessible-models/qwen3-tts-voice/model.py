"""The model's own calls (MLX on Apple silicon), kept apart so the host can be tested without the model."""
import io
from pathlib import Path

WEIGHTS = Path(__file__).resolve().parent / "weights"


def load():
    import mlx.core as mx
    from mlx_audio.tts.utils import load_model
    if not (WEIGHTS / "model.safetensors").is_file():
        raise RuntimeError("The model isn't downloaded: run .venv/bin/python setup.py in this folder first.")
    return {"mx": mx, "tts": load_model(WEIGHTS)}


def unload(m):
    m["mx"].clear_cache()


def generate(m, text, instruct, seed, max_tokens):
    import numpy as np
    import soundfile as sf
    m["mx"].random.seed(seed)   # the same seed with every line of a voice: the same voice each time
    parts, rate = [], 24000
    for r in m["tts"].generate_voice_design(text=text, instruct=instruct, language="english", max_tokens=max_tokens):
        parts.append(np.array(r.audio, dtype=np.float32))
        rate = r.sample_rate
    if not parts:
        raise ValueError("Nothing to say.")
    buf = io.BytesIO()
    sf.write(buf, np.concatenate(parts), rate, format="WAV")
    return buf.getvalue()
