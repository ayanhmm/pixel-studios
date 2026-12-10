package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** What is kept about a picture. */
public interface ImageDetailsService {
    /** Its name and details, where the drawing is in it (fit), its tags and its Movements. */
    Resp edit(String id, Map<String, Object> body) throws IOException;
}
