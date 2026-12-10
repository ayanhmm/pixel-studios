package pixelstudios.videos.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** A video's captioned version. Called under Store.LOCK. */
public interface CaptionService {
    /** The captioned version is removed. */
    Resp remove(Map<String, Object> reel);

    /** An uploaded video becomes the captioned version. */
    Resp upload(Map<String, Object> reel, Path upload, String filename) throws IOException;

    /** {use}: whether it is posted; or {site}: the video waits for it from that site. */
    Resp set(Map<String, Object> reel, Map<String, Object> body);
}
