package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** A scene's own video file: waiting for it, taking it in, reading it again. Called under Store.LOCK. */
public interface ClipVideoService {
    /** The scene waits for its video to be downloaded. */
    Response awaitVideo(Map<String, Object> reel, Map<String, Object> clip);

    /** It stops waiting. */
    Response cancelAwait(Map<String, Object> reel, Map<String, Object> clip);

    /** Its video is read again. */
    Response reprocess(Map<String, Object> reel, Map<String, Object> clip);

    /** An uploaded video becomes the scene's. */
    Response upload(Map<String, Object> reel, Map<String, Object> clip, Path upload, String filename) throws IOException;

    /** {path, move?}: a video file on this Mac becomes the scene's. */
    Response importFile(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) throws IOException;
}
