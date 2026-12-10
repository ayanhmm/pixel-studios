package pixelstudios.videos.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** One scene of a video: what it shows, changing it, copying and removing it. Called under Store.LOCK. */
public interface SceneService {
    /** The video's scene with this id, or null. */
    Map<String, Object> find(Map<String, Object> reel, String id);

    /** What to make for it, exactly. */
    Resp templateSpec(Map<String, Object> reel, Map<String, Object> clip);

    /** Its fields, as far as they're sent. */
    Resp edit(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body);

    /** The scene, into Recently deleted. */
    Resp delete(Map<String, Object> reel, Map<String, Object> clip);

    /** A copy of it, right after it. */
    Resp duplicate(Map<String, Object> reel, Map<String, Object> clip);
}
