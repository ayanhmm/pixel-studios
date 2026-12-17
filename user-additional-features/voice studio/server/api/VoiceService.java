package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Takes, previews and saved voices. A plan or setting that's wrong is an IllegalArgumentException saying what. */
public interface VoiceService {
    /** A take or a file (null: nothing was sent), made 48 kHz mono WAV → {id, url, duration}. */
    Response addPiece(Path upload) throws IOException, InterruptedException;

    /** A preview of the plan → {url, duration, keys (the keys autotune found)}. */
    Response preview(Map<String, Object> plan) throws IOException, InterruptedException;

    /** The plan rendered and kept: in Catalog → Audios as a voiceover, and as a scene's voice when one is named. */
    Response save(Map<String, Object> body) throws IOException, InterruptedException;

    /** A made voice with a voice card's effects on it (cleaned, pitched, tuned…), as the studio would: a new WAV. */
    Path applyEffects(Path wav, Map<String, Object> fx) throws IOException, InterruptedException;

    /** Run at start: old working files cleared, and earlier recordings told where they came from. */
    void tidy();
}
