package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Sounds written as sfxr text. Parameters that are wrong are an IllegalArgumentException saying what. */
public interface SfxrService {
    /** {presets, parameters}. */
    Resp presets();

    /** {preset, seed?} → {params, seed}: a random sound of that kind. */
    Resp make(Map<String, Object> body);

    /** {params} → a preview. */
    Resp preview(Map<String, Object> body) throws IOException;

    /** {params, name, tags?} → {audio}, kept in Catalog → Audios. */
    Resp save(Map<String, Object> body) throws IOException;
}
