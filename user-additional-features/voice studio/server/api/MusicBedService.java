package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Music beds. A setting or a tune that's wrong is an IllegalArgumentException saying what. */
public interface MusicBedService {
    /** {moods, keys, instruments, limits}. */
    Resp moods();

    /** A tune's ABC text read: what is in it. */
    Resp readTune(Map<String, Object> body);

    /** {settings} → a preview. */
    Resp preview(Map<String, Object> body) throws IOException;

    /** {settings, name, tags?} → {audio}, kept in Catalog → Audios. */
    Resp save(Map<String, Object> body) throws IOException;
}
