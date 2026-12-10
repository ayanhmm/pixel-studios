package pixelstudios.projects.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Moving a video's card to its project. Called under Store.LOCK. */
public interface ToProjectService {
    /** {kind: images|videos|elements, id (images, videos) | index (elements), clash?: "use"|"both"}. */
    Resp move(Map<String, Object> reel, Map<String, Object> body) throws IOException;
}
