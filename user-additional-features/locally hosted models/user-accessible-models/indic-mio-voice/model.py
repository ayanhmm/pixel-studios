"""The model's own calls (PyTorch, on the Mac's GPU through MPS, else the CPU), kept apart so the host can be tested
without the model. Every weight file is safetensors; no pickled file is loaded and no code from a model repository runs."""
import base64, hashlib, io, os
from pathlib import Path

WEIGHTS = Path(os.environ.get("PS_FOLDER") or Path(__file__).resolve().parent) / "weights"   # this program runs from the app
SPEECH_OFFSET, SPEECH_CODES = 151669, 12800   # where the model's sound codes start among its tokens, and how many


def _wavlm_from_safetensors(torch):
    """MioCodec takes WavLM Base+ from torchaudio, which would download a pickled .pth. Give it the same network,
    converted from Microsoft's checkpoint in safetensors, instead."""
    import torchaudio.pipelines as pipelines
    from torchaudio.models.wav2vec2.utils import import_huggingface_model
    from transformers import WavLMModel
    import miocodec.module.ssl_extractor as ssl

    real = pipelines.WAVLM_BASE_PLUS

    class Bundle:
        _params = dict(real._params)
        sample_rate = real.sample_rate

        @staticmethod
        def get_model(*a, **k):
            hf = WavLMModel.from_pretrained(str(WEIGHTS / "wavlm-base-plus"), use_safetensors=True)
            return import_huggingface_model(hf).eval()

    ssl.MODEL_REGISTRY["wavlm_base_plus"] = Bundle


def load():
    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer
    if not (WEIGHTS / "indic-mio" / "model.safetensors").is_file():
        raise RuntimeError("The model isn't downloaded: set this model up first (its README).")
    _wavlm_from_safetensors(torch)
    from miocodec import MioCodecModel
    device = "mps" if torch.backends.mps.is_available() else "cpu"
    dtype = torch.bfloat16 if device == "mps" else torch.float32
    tok = AutoTokenizer.from_pretrained(str(WEIGHTS / "indic-mio"), trust_remote_code=False)
    lm = AutoModelForCausalLM.from_pretrained(str(WEIGHTS / "indic-mio"), dtype=dtype, use_safetensors=True, trust_remote_code=False)
    codec = MioCodecModel.from_pretrained(config_path=str(WEIGHTS / "miocodec" / "config.yaml"),
                                          weights_path=str(WEIGHTS / "miocodec" / "model.safetensors")).eval()
    try:
        lm, codec = lm.to(device), codec.to(device)
    except RuntimeError:   # something the GPU can't hold or run: the CPU instead
        device = "cpu"
        lm, codec = lm.float().to(device), codec.to(device)
    return {"torch": torch, "tok": tok, "lm": lm.eval(), "codec": codec, "device": device, "voices": {}}


def unload(m):
    if m["device"] == "mps":
        m["torch"].mps.empty_cache()


def _voice(m, sample_b64):
    """The codec's speaker embedding for a voice sample (kept, so each line of a voice reuses it)."""
    key = hashlib.sha256(sample_b64.encode()).hexdigest()
    if key not in m["voices"]:
        import numpy as np
        import soundfile as sf
        import torchaudio
        torch = m["torch"]
        try:
            wav, sr = sf.read(io.BytesIO(base64.b64decode(sample_b64, validate=True)), dtype="float32", always_2d=True)
        except Exception as e:   # noqa: BLE001
            raise ValueError(f"The voice sample couldn't be read as a WAV file: {e}")
        w = torch.from_numpy(np.ascontiguousarray(wav.mean(axis=1)))
        rate = m["codec"].config.sample_rate
        if sr != rate:
            w = torchaudio.functional.resample(w, sr, rate)
        if w.numel() < rate:
            raise ValueError("The voice sample is shorter than a second.")
        w = w / (w.abs().max() + 1e-8)
        m["voices"] = {key: m["codec"].encode(w.to(m["device"]), return_content=False).global_embedding}   # one voice kept
    return m["voices"][key]


def generate(m, sentences, sample_b64, seed, max_new_tokens):
    import numpy as np
    import soundfile as sf
    torch, tok, lm, codec = m["torch"], m["tok"], m["lm"], m["codec"]
    voice = _voice(m, sample_b64)
    torch.manual_seed(seed)   # the same seed with every line of a voice
    rate = codec.config.sample_rate
    audio = []
    for s in sentences:
        enc = tok.apply_chat_template([{"role": "user", "content": s}], add_generation_prompt=True, return_dict=True, return_tensors="pt")
        ids = enc["input_ids"].to(m["device"])
        with torch.inference_mode():
            out = lm.generate(ids, max_new_tokens=max_new_tokens, do_sample=True, temperature=0.9, top_p=0.9)
        new = out[0, ids.shape[1]:]
        codes = new[(new >= SPEECH_OFFSET) & (new < SPEECH_OFFSET + SPEECH_CODES)] - SPEECH_OFFSET
        if codes.numel() == 0:
            continue
        wav = codec.decode(global_embedding=voice, content_token_indices=codes)
        audio.append(wav.float().cpu().numpy().reshape(-1))
        audio.append(np.zeros(int(rate * 0.12), dtype=np.float32))   # a short breath between sentences
    if not audio:
        raise ValueError("The model made no sound for this line.")
    buf = io.BytesIO()
    sf.write(buf, np.concatenate(audio), rate, format="WAV")
    return buf.getvalue()
