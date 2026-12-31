package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.util.List;
import java.util.Map;

/** A video's script and its scenes, which say the same (2026-12-31). Called under Store.LOCK. */
public interface ScriptService {
    /** Why this script can't be taken (a scene would go without remove_scenes, or a field is refused), or null. body: script, remove_scenes?, scenes_win? */
    Response refused(Map<String, Object> reel, Map<String, Object> body);

    /** The script, and its scenes changed to what it says. Asked {@link #refused} first. */
    void write(Map<String, Object> reel, Map<String, Object> body);

    /** {script}: what saving it would do to the scenes: {changes, adds, removes: [{id, name}]}. Nothing is changed. */
    Response check(Map<String, Object> reel, Map<String, Object> body);

    /** {parts: [text], how: "add" | "use"}: each part a scene of its own, or the words of the scenes there, in order. */
    Response split(Map<String, Object> reel, List<Object> parts, String how);
}
