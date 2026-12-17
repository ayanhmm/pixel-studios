package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.util.Map;

/** One scene of a video: what it shows, changing it, copying and removing it. Called under Store.LOCK. */
public interface SceneService {
    /** The video's scene with this id, or null. */
    Map<String, Object> find(Map<String, Object> reel, String id);

    /** What to make for it, exactly. */
    Response templateSpec(Map<String, Object> reel, Map<String, Object> clip);

    /** Its fields, as far as they're sent. */
    Response edit(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body);

    /** The scene, into Recently deleted. */
    Response delete(Map<String, Object> reel, Map<String, Object> clip);

    /** A copy of it, right after it. */
    Response duplicate(Map<String, Object> reel, Map<String, Object> clip);
}
