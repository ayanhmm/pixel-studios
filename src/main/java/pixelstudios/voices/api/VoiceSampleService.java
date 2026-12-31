package pixelstudios.voices.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Catalog → Audio → Voice samples: listing, saving (its recordings cut from Library sounds) and deleting. */
public interface VoiceSampleService {
    Response list();
    Response save(Map<String, Object> body);
    Response delete(String id);
}
