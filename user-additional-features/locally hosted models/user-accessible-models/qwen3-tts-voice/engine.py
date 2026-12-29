"""Qwen3-TTS 12Hz 1.7B VoiceDesign (4-bit, MLX) for the expressive voice host: what it is and how a request is read.
The voice comes from a description in words ("a warm older woman, slow and kind"); the way a line is said comes from a
direction ("say it in a frightened whisper"). Both go to the model as one instruction. English only here."""
import re

NAME = "Qwen3-TTS voice design (English)"
SHORT = "qwen3-tts"
LANGUAGES = ["en"]
MAX_TEXT = 600          # one line at a time: a long line takes the model well over a minute on a Mac
NEED_GB = 3.0           # about 2 GB of weights, and room to work
MAX_TOKENS = 12 * 90    # the model makes 12 sound codes a second: no line runs past about 90 s
DEVANAGARI = re.compile(r"[\u0900-\u097f]")

# Ready voices: a name the voice card can pick, and the description sent for it when the card gives none.
# (2026-12-29) Written from the model card's examples; none has been judged by ear yet.
VOICES = {
    "warm_narrator": "A warm, clear adult voice with a gentle Indian English accent, steady and friendly, telling a story.",
    "young_woman": "A young woman in her twenties with a bright, light voice and a soft Indian English accent.",
    "young_man": "A young man in his twenties with a clear, easy voice and a soft Indian English accent.",
    "older_woman": "An old woman in her seventies, slow and kind, with a thin, slightly shaky voice and an Indian English accent.",
    "older_man": "An old man in his seventies with a low, rough, unhurried voice and an Indian English accent.",
    "child": "A child of about eight with a high, eager voice, speaking quickly and simply.",
    "deep_villain": "A deep, cold male voice, slow and quiet, with a hint of menace.",
    "calm_teacher": "A calm, patient woman's voice, mid-low and even, explaining clearly.",
}
DEFAULT_VOICE = "warm_narrator"


def problem(body):
    """Why this model can't speak the request, or None."""
    if DEVANAGARI.search(body["text"]):
        return ("This model speaks English only. For Hindi in Devanagari, choose the goonj voice "
                "(Hindi, Indian English, Hinglish) for this voice.")
    voice = body.get("voice")
    if voice not in (None, "") and voice not in VOICES and not body.get("voice_description"):
        return f"Unknown voice {voice}. Voices: {', '.join(VOICES)}, or give the voice card a description."
    return None


def instruction(body):
    """The words the model is given about the voice and the delivery: the card's description (or the ready voice's), then
    the direction. An emotion the studio sends without a direction becomes one here, so it isn't lost."""
    desc = (body.get("voice_description") or "").strip() or VOICES.get(body.get("voice") or "", VOICES[DEFAULT_VOICE])
    how = (body.get("direction") or "").strip()
    if not how and body.get("emotion"):
        how = f"Say it in a {body['emotion']} way."
    return desc if not how else f"{desc.rstrip('.')}. {how}"


def load():
    import model
    return model.load()


def unload(m):
    import model
    model.unload(m)


def speak(m, body):
    import model
    return model.generate(m, text=body["text"].strip(), instruct=instruction(body), seed=int(body.get("seed") or 0), max_tokens=MAX_TOKENS)
