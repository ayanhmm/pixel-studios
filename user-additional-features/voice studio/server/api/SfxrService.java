package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** Sounds written as sfxr text. Parameters that are wrong are an IllegalArgumentException saying what. */
public interface SfxrService {
    /** {presets, parameters}. */
    Response presets();

    /** {preset, seed?} → {params, seed}: a random sound of that kind. */
    Response make(Map<String, Object> body);

    /** {params} → a preview. */
    Response preview(Map<String, Object> body) throws IOException;

    /** {params, name, tags?} → {audio}, kept in Catalog → Audios. */
    Response save(Map<String, Object> body) throws IOException;
}
