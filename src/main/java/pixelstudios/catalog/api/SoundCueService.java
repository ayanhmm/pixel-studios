package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** (2027-01-02) Catalog → Audio → Sound cues: listing, saving and deleting the words that suggest a sound effect. */
public interface SoundCueService {
    Response list();
    Response save(Map<String, Object> body);
    Response delete(String id);
}
