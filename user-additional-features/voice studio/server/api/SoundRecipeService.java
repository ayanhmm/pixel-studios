package pixelstudios.addons.voicestudio.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Sound effects from recipes. A recipe that's wrong is an IllegalArgumentException saying what. */
public interface SoundRecipeService {
    /** {starters, sources, filters, limits}. */
    Resp starters();

    /** {recipe} → a preview. */
    Resp preview(Map<String, Object> body) throws IOException;

    /** {recipe, name, tags?} → {audio}, kept in Catalog → Audios. */
    Resp save(Map<String, Object> body) throws IOException;
}
