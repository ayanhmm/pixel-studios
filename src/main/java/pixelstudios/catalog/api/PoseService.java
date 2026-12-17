package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The poses. */
public interface PoseService {
    /** Yours first, then the built-in ones. */
    Response list();

    /** A new pose, or a change to one of yours: {id?, from?, name, description?, tags?, type?, joints}. */
    Response save(Map<String, Object> body);

    /** Into Recently deleted, unless something uses it. */
    Response delete(String id);
}
