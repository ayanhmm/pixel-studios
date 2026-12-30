"""Qwen3-TTS 12Hz 1.7B VoiceDesign (4-bit, MLX) for the expressive voice host: what it is and how a request is read.
The voice comes from a description in words ("a warm older woman, slow and kind"); the way a line is said comes from a
direction ("say it in a frightened whisper"). Both go to the model as one instruction. English only here."""
import os
import re

NAME = "Qwen3-TTS voice design (English)"
SHORT = "qwen3-tts"
LANGUAGES = ["en"]
MAX_TEXT = 600          # one line at a time: a long line takes the model well over a minute on a Mac
# Measured on an 8 GB M1 (2026-12-29): the whole program takes 1.7 GB at the most while it speaks in low memory; keeping both parts takes more.
NEED_GB = 3.0 if os.environ.get("PS_SET_MEMORY") == "fast" else 1.9
MAX_TOKENS = 12 * 90    # the model makes 12 sound codes a second: no line runs past about 90 s
DEVANAGARI = re.compile(r"[\u0900-\u097f]")

# Ready voices: a name the voice card can pick, and the description sent for it when the card gives none.
# (2026-12-30) Each says age, pitch, texture, accent, pace, closeness to the microphone and who it resembles: descriptions
# written this way were judged clearly better by ear than short ones (narrator, young man, older woman, child, villain; the
# other three are written the same way and not heard yet). The child's is kept simple on purpose.
VOICES = {
    "warm_narrator": "A man in his forties with a warm, low, slightly husky voice and a natural Indian English accent. He speaks close to the microphone, unhurried, with clear consonants and small pauses, like an experienced storyteller by a fire at night.",
    "young_woman": "A woman in her early twenties with a clear, bright, medium-high voice and a natural Indian English accent. Light and quick, close to the microphone, with a smile in it, like a friend telling you good news, not a presenter.",
    "young_man": "A man of twenty-five with a clear, medium-low, slightly rough voice and an Indian English accent. Raw and natural, like a film actor in a close-up, not a presenter.",
    "older_woman": "A frail woman in her late seventies with a thin, dry, breathy voice that trembles, and an Indian English accent. Air is louder than tone; each phrase is short, with audible breaths between.",
    "older_man": "A man in his late seventies with a low, dry, gravelly voice and an Indian English accent. Slow and unhurried, a little breath before each phrase, close to the microphone, like a grandfather remembering aloud.",
    "child": "A seven year old girl with a small, high, bright voice, a little breathless, with an Indian English accent.",
    "deep_villain": "A man in his fifties with a very deep, smooth, resonant bass voice, precise and aristocratic. Every word is placed with care, close to the microphone, with a faint gravelly edge at the ends of phrases.",
    "calm_teacher": "A woman in her late thirties with a soft, even, medium-low voice and an Indian English accent. Steady and patient, with crisp consonants and a short rest after each idea, like a good teacher beside your desk.",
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
