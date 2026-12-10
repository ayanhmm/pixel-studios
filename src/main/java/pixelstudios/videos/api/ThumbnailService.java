package pixelstudios.videos.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** A video's thumbnail. Called under Store.LOCK. */
public interface ThumbnailService {
    /** The video has no thumbnail of its own any more. */
    Resp remove(Map<String, Object> reel) throws IOException;

    /** An uploaded picture becomes it. */
    Resp upload(Map<String, Object> reel, Path upload, String filename) throws IOException;

    /** The thumbnail, kept in Catalog → Images for later. */
    Resp keep(Map<String, Object> reel) throws IOException;

    /** {image}, {project: true} or {frame: seconds}. */
    Resp choose(Map<String, Object> reel, Map<String, Object> body) throws IOException;
}
