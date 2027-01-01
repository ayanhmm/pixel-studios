package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

/** Groq (2027-01-01): Whisper word timing through its OpenAI-like API (console.groq.com/docs/speech-to-text), Bearer token. */
final class GroqAsk {
    private GroqAsk() {}

    static final long LARGEST = 25L * 1024 * 1024;

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.TIMING) return Answer.no(400, q.name() + " can't do that.");
        if (q.data().length > LARGEST) return Answer.no(400, "Groq takes a sound of at most 25 MB on its free tier: this one is bigger.");
        return OpenAiLike.ask(Util.obj(Keys.NAME, q.company(), Keys.ADDRESS, q.address(), Keys.MODEL, q.model()), q.key(), q.role(), q.data(), q.headers(), q.timeout());
    }

}
