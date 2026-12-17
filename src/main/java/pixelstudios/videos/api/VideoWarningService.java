package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.util.Map;

/** A video's warnings that need no drawing (2026-12-15). Called under Store.LOCK. */
public interface VideoWarningService {
    /** {warnings: [{scene, scene_id, kind, text, must_fix}], must_fix: n}; only: "video" for the whole video's ones alone, "" for all. */
    Response warnings(Map<String, Object> reel, String only);
}
