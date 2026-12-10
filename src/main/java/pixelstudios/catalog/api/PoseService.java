package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** The poses. */
public interface PoseService {
    /** Yours first, then the built-in ones. */
    Resp list();

    /** A new pose, or a change to one of yours: {id?, from?, name, description?, tags?, type?, joints}. */
    Resp save(Map<String, Object> body);

    /** Into Recently deleted, unless something uses it. */
    Resp delete(String id);
}
