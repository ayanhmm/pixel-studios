"""The model's own calls (MLX on Apple silicon), kept apart so the host can be tested without the model.

Qwen3-TTS 12Hz 0.6B Base, 8-bit: speaks in the voice of a short recorded sample. Copied from qwen3-tts-voice/model.py; only
the call that makes the codes differs (generate with ref_audio). The studio sends the sample with no transcript, so the
library reads the voice with the speaker encoder inside the main weights (ref_text=None): the speech tokenizer's encoder is
never needed and never loaded. The sample is written to a temporary file for the call and deleted after. The model's own
folder (PS_FOLDER) holds only the download and its packages, and nothing there is changed. The card's Memory setting
(PS_SET_MEMORY) works as in the original: "low" lets the talking model go before the decoder is loaded, "fast" keeps both,
"auto" is fast when there is plenty free as it loads."""
import gc
import io
import json
import os
import tempfile
from pathlib import Path

WEIGHTS = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent) / "weights"
PLENTY_GB = 4.0            # "auto" keeps both parts loaded from here up
SPARE = 64 * 1024 * 1024   # freed memory MLX may keep for the next step, instead of all of it


class _Codes:
    """Stands where the library expects its speech tokenizer: keeps the codes, so the sound is made after the model is let go."""
    codes = None

    def decode(self, codes):
        import mlx.core as mx
        mx.eval(codes)
        self.codes = codes
        return mx.zeros((1, 1)), mx.array([0])


def _talker():
    """The talking model alone, through the library's own loader: it is shown a folder of links without speech_tokenizer/."""
    from mlx_audio.tts.utils import load_model
    with tempfile.TemporaryDirectory(prefix="qwen3-tts-") as d:
        for f in WEIGHTS.iterdir():
            if f.is_file() and f.name != "config.json":
                (Path(d) / f.name).symlink_to(f)
        said = json.loads((WEIGHTS / "config.json").read_text())   # it names its one 8-bit layer without "talker.", so the library took it for 4 bits and refused the weights
        for q in (said.get("quantization"), said.get("quantization_config")):
            for k in [k for k in q or {} if k.startswith("model.")]:
                q["talker." + k] = q[k]
        (Path(d) / "config.json").write_text(json.dumps(said))
        tts = load_model(Path(d))
    tts.load_speech_tokenizer(_Codes())
    return tts


def low_memory():
    pick = os.environ.get("PS_SET_MEMORY", "auto")
    return pick == "low" or pick != "fast" and float(os.environ.get("PS_FREE_GB") or 0) < PLENTY_GB


def _decoder():
    """The half of the speech tokenizer that makes sound, read piece by piece at 16 bits."""
    import mlx.core as mx
    from mlx_audio.tts.models.qwen3_tts.config import Qwen3TTSTokenizerConfig, Qwen3TTSTokenizerDecoderConfig, filter_dict_for_dataclass
    from mlx_audio.tts.models.qwen3_tts.speech_tokenizer import Qwen3TTSSpeechTokenizer
    at = WEIGHTS / "speech_tokenizer"
    said = json.loads((at / "config.json").read_text())
    config = Qwen3TTSTokenizerConfig(encoder_config=None, decoder_config=Qwen3TTSTokenizerDecoderConfig(
        **filter_dict_for_dataclass(Qwen3TTSTokenizerDecoderConfig, said["decoder_config"])))
    for k, v in said.items():
        if k not in ("decoder_config", "encoder_config") and hasattr(config, k):
            setattr(config, k, v)
    config.encoder_config = None
    tok = Qwen3TTSSpeechTokenizer(config)
    part = {k: v for k, v in mx.load(str(at / "model.safetensors")).items() if k.startswith("decoder.")}   # read only when used
    part = Qwen3TTSSpeechTokenizer.sanitize(part)
    for k in list(part):
        v = part[k]
        if v.dtype == mx.float32:
            v = v.astype(mx.float16)
        mx.eval(v)
        part[k] = v
    tok.load_weights(list(part.items()), strict=False)
    del part
    mx.eval(tok.parameters())
    tok.eval()
    mx.clear_cache()
    return tok


def load():
    import mlx.core as mx
    if not (WEIGHTS / "model.safetensors").is_file():
        raise RuntimeError("The model isn't downloaded: run setup.py first (the add-on's guide, or this folder's README).")
    mx.set_cache_limit(SPARE)
    low = low_memory()
    print("[qwen3-tts] " + ("low memory: one part at a time" if low else "fast: both parts stay loaded"), flush=True)
    return {"mx": mx, "low": low, "tts": _talker(), "decoder": None if low else _decoder()}


def unload(m):
    m["tts"] = m["decoder"] = None
    gc.collect()
    m["mx"].clear_cache()


def codes(m, text, sample, seed, max_tokens):
    """The line as sound codes (12.5 a second), in the voice of the sample (WAV bytes)."""
    if m["tts"] is None:   # let go after the line before
        m["tts"] = _talker()
    m["mx"].random.seed(seed)
    keep = m["tts"].speech_tokenizer
    keep.codes = None
    fd, path = tempfile.mkstemp(prefix="ps-sample-", suffix=".wav")
    try:
        with os.fdopen(fd, "wb") as f:
            f.write(sample)
        for _ in m["tts"].generate(text=text, ref_audio=path, ref_text=None, lang_code="english", max_tokens=max_tokens):
            pass
    finally:
        os.unlink(path)
    out, keep.codes = keep.codes, None
    if out is None:
        raise ValueError("Nothing to say.")
    return out


def sound(tok, made, piece=12):
    """The codes as sound, about a second at a time, each step going on from the last. Measured: the same sound as all at once,
    in 1.2 GB instead of 3.1; the library's own chunks lose what came before them and drift from it."""
    import mlx.core as mx
    import numpy as np
    d, line, out = tok.decoder, mx.transpose(made, (0, 2, 1)), []
    d.reset_streaming_state()
    try:
        for at in range(0, line.shape[-1], piece):
            wav = d.streaming_step(line[..., at:at + piece]).squeeze(1)[0]
            mx.eval(wav)
            out.append(np.array(wav, dtype=np.float32))
    finally:
        d.reset_streaming_state()
    return np.concatenate(out)


def generate(m, text, sample, seed, max_tokens):
    import soundfile as sf
    made = codes(m, text, sample, seed, max_tokens)
    if m["low"]:
        m["tts"] = None
        gc.collect()
        m["mx"].clear_cache()
    tok = m["decoder"] or _decoder()
    audio, rate = sound(tok, made), tok.output_sample_rate
    del tok
    gc.collect()
    m["mx"].clear_cache()
    buf = io.BytesIO()
    sf.write(buf, audio, rate, format="WAV")
    return buf.getvalue()
