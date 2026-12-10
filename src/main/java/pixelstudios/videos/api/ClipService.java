package pixelstudios.videos.api;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** What is done with a video's list of clips, and with the video as made of them. Called under Store.LOCK. */
public interface ClipService {
    /** A new scene at the end. */
    Resp add(Map<String, Object> reel, Map<String, Object> body);

    /** {clips: {clip id: [{audio, at: s into the scene, volume?}]}, voices?, camera_notes?}: when each scene's SFX play. */
    Resp sfxTimes(Map<String, Object> reel, Map<String, Object> body);

    /** {clip_ids}: the scenes in a new order. */
    Resp order(Map<String, Object> reel, Map<String, Object> body);

    /** Puts the video in the build queue. */
    Resp build(Map<String, Object> reel, Map<String, Object> body);

    /** {what?}: the video's file or folder, shown in Finder. */
    Resp reveal(Map<String, Object> reel, Map<String, Object> body) throws IOException;

    /** Marked by hand as posted, or as not up. */
    Resp markPublished(Req q, Map<String, Object> reel, String platform, String account);
}
