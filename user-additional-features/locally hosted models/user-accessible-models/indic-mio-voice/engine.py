"""Indic-Mio (SPRINGLab, 0.6B) for the expressive voice host: what it is and how a request is read.
It speaks the 22 scheduled Indian languages and English, in the voice of a short voice sample (the codec copies it),
and acts a few emotions from a tag at the end of each sentence. Which studio emotion becomes which tag is in this
folder's pixel-host.json ("acting" → "tags"): an emotion with no honest tag isn't listed there, and the studio then
adds its own sound for it as before."""
import json, os, re
from pathlib import Path

NAME = "Indic-Mio voice (Indian languages and English)"
SHORT = "indic-mio"
MAX_TEXT = 600          # one line at a time
NEED_GB = 4.0           # about 2 GB of weights in memory, and room to work
MAX_NEW_TOKENS = 1024   # 25 sound codes a second: no sentence runs past about 40 s (the model card's own limit)
SENTENCE = re.compile(r"(?<=[.!?।॥])\s+")
# (2026-12-31) The card's Memory setting: "low" lets the model go after every line (serve.py reads LET_GO_EACH);
# anything else ("auto", the default) keeps it until --idle minutes pass, as before.
LET_GO_EACH = os.environ.get("PS_SET_MEMORY") == "low"

HOST = json.loads((Path(__file__).resolve().parent / "pixel-host.json").read_text(encoding="utf-8"))
LANGUAGES = HOST["languages"]
VOICES = HOST.get("voices") or ["sample"]
TAGS = HOST["acting"]["tags"]   # {"en": {emotion: tag}, "*": {emotion: tag}}


def tag_for(emotion, language):
    table = TAGS.get((language or "").lower()) or TAGS["*"]
    return table.get((emotion or "").lower().strip(), "")


def problem(body):
    if not body.get("voice_sample"):
        return ("This model speaks in the voice of a voice sample: give the voice card a sample from the Library "
                "(your own voice, or one used with permission).")
    return None


def sentences(body):
    """Each sentence of the line, with the emotion's tag at its end (the model reads tags there)."""
    tag = tag_for(body.get("emotion"), body.get("language"))
    parts = [s.strip() for s in SENTENCE.split(body["text"].strip()) if s.strip()]
    return [f"{s} {tag}" if tag else s for s in parts]


def load():
    import model
    return model.load()


def unload(m):
    import model
    model.unload(m)


def speak(m, body):
    import model
    return model.generate(m, sentences=sentences(body), sample_b64=body["voice_sample"], seed=int(body.get("seed") or 0),
                          max_new_tokens=MAX_NEW_TOKENS)
