"""Qwen3-TTS 12Hz 0.6B Base (8-bit, MLX) for the expressive voice host: what it is and how a request is read.
It speaks in the voice of a short voice sample the studio sends (a WAV file in base64, with no transcript). English only here."""
import base64
import binascii
import os
import re

NAME = "Qwen3-TTS small, voice of a sample (English)"
SHORT = "qwen3-tts-copy"
LANGUAGES = ["en"]
MAX_TEXT = 600          # one line at a time
# Estimates, not measured on the owner's Mac yet: about 1 GB of weights, and room for the decoder and the sample.
NEED_GB = 2.0 if os.environ.get("PS_SET_MEMORY") == "fast" else 1.3
MAX_TOKENS = 12 * 90    # the model makes 12 sound codes a second: no line runs past about 90 s
DEVANAGARI = re.compile(r"[\u0900-\u097f]")
VOICES = ["sample"]


def problem(body):
    """Why this model can't speak the request, or None."""
    if not body.get("voice_sample"):
        return ("This model speaks in the voice of a voice sample: give the voice card a sample from the Library "
                "(your own voice, or one used with permission).")
    if DEVANAGARI.search(body["text"]):
        return ("This model speaks English only. For Hindi in Devanagari, choose the goonj voice "
                "(Hindi, Indian English, Hinglish) for this voice.")
    return None


def sample(body):
    try:
        return base64.b64decode(body["voice_sample"], validate=True)
    except (binascii.Error, ValueError):
        raise ValueError("voice_sample is not a WAV file in base64.") from None


def load():
    import model
    return model.load()


def unload(m):
    import model
    model.unload(m)


def speak(m, body):
    import model
    return model.generate(m, text=body["text"].strip(), sample=sample(body), seed=int(body.get("seed") or 0), max_tokens=MAX_TOKENS)
