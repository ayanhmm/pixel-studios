"""IndexTTS 2.5 (8-bit, MLX) for the expressive voice host: what it is and how a request is read.
It speaks in the voice of one recording (the voice card's voice sample) with the feeling of another (the line's emotion
recording): both are WAV files in base64, sent by the studio. English only here."""
import base64
import binascii
import os
import re

NAME = "IndexTTS, a voice with a borrowed emotion (English)"
SHORT = "indextts"
LANGUAGES = ["en"]
MAX_TEXT = 600          # one line at a time
KEEP = os.environ.get("PS_SET_MEMORY") == "fast"   # the speaking model stays loaded between lines
NEED_GB = 4.2 if KEEP else 2.2   # measured on an 8 GB M1: 3 to 3.4 GB at its highest, part of it in compressed memory
PART = 90               # letters said at once: about 7 seconds, so the memory it needs stays the same for a long line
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


def recording(body, field):
    try:
        return base64.b64decode(body[field], validate=True)
    except (binascii.Error, ValueError):
        raise ValueError(f"{field} is not a WAV file in base64.") from None


def parts(text):
    """A long line in parts of at most PART letters: at sentence ends, then at commas, then between words."""
    def split(t, at):
        out = []
        for piece in re.split(at, t):
            if out and len(out[-1]) + 1 + len(piece) <= PART:
                out[-1] += " " + piece
            else:
                out.append(piece)
        return out
    done = [re.sub(r"\s+", " ", text).strip()]
    for at in (r"(?<=[.!?])\s+", r"(?<=[,;:])\s+", r"\s+"):
        done = [q for p in done for q in (split(p, at) if len(p) > PART else [p])]
    return [p for p in done if re.search(r"\w", p)] or [text.strip()]


def load():
    import model
    return model.load()


def unload(m):
    import model
    model.unload(m)


def speak(m, body):
    import model
    k = body.get("intensity")
    return model.generate(m, parts(body["text"]), recording(body, "voice_sample"), recording(body, "emotion_sample") if body.get("emotion_sample") else None,
                          strength=1.0 if k is None else max(0.0, min(1.0, float(k))), seed=int(body.get("seed") or 0), keep=KEEP)
