package pixelstudios.videos.api;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** What is done with a video's list of clips, and with the video as made of them. Called under Store.LOCK. */
public interface ClipService {
    /** A new scene at the end. */
    Response add(Map<String, Object> reel, Map<String, Object> body);

    /** {clips: {clip id: [{audio, at: s into the scene, volume?}]}, voices?, camera_notes?}: when each scene's SFX play. */
    Response sfxTimes(Map<String, Object> reel, Map<String, Object> body);
    Response trimEnds(Map<String, Object> reel, Map<String, Object> body);
    Response sceneLengths(Map<String, Object> reel, Map<String, Object> body);

    /** {clip_ids}: the scenes in a new order. */
    Response order(Map<String, Object> reel, Map<String, Object> body);

    /** The script written from the scenes as they are now. */
    Response scriptFromScenes(Map<String, Object> reel);

    /** Puts the video in the build queue. */
    Response build(Map<String, Object> reel, Map<String, Object> body);

    /** {what?}: the video's file or folder, shown in Finder. */
    Response reveal(Map<String, Object> reel, Map<String, Object> body) throws IOException;

    /** Marked by hand as posted, or as not up. */
    Response markPublished(Request q, Map<String, Object> reel, String platform, String account);
}
