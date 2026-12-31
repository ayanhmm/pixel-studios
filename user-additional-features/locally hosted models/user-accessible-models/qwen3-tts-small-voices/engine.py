"""Qwen3-TTS 12Hz 0.6B CustomVoice (8-bit, MLX) for the expressive voice host: what it is and how a request is read.
It speaks in one of nine ready speakers. The 0.6B model ignores descriptions and directions, so none are sent. English only here."""
import os
import re

NAME = "Qwen3-TTS small, ready voices (English)"
SHORT = "qwen3-tts-small"
LANGUAGES = ["en"]
MAX_TEXT = 600          # one line at a time
# Estimates, not measured on the owner's Mac yet: about 1 GB of weights, and room for the decoder.
NEED_GB = 2.0 if os.environ.get("PS_SET_MEMORY") == "fast" else 1.3
MAX_TOKENS = 12 * 90    # the model makes 12 sound codes a second: no line runs past about 90 s
DEVANAGARI = re.compile(r"[\u0900-\u097f]")

# The model's own speakers, in the order the voice card lists them (ryan and aiden first: they were made for English).
VOICES = ["ryan", "aiden", "vivian", "serena", "uncle_fu", "dylan", "eric", "ono_anna", "sohee"]
DEFAULT_VOICE = "ryan"


def problem(body):
    """Why this model can't speak the request, or None."""
    if DEVANAGARI.search(body["text"]):
        return ("This model speaks English only. For Hindi in Devanagari, choose the goonj voice "
                "(Hindi, Indian English, Hinglish) for this voice.")
    voice = body.get("voice")
    if voice not in (None, "") and voice not in VOICES:
        return f"Unknown voice {voice}. Voices: {', '.join(VOICES)}."
    return None


def load():
    import model
    return model.load()


def unload(m):
    import model
    model.unload(m)


def speak(m, body):
    import model
    return model.generate(m, text=body["text"].strip(), speaker=body.get("voice") or DEFAULT_VOICE,
                          seed=int(body.get("seed") or 0), max_tokens=MAX_TOKENS)
