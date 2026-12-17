package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** A video's thumbnail. Called under Store.LOCK. */
public interface ThumbnailService {
    /** The video has no thumbnail of its own any more. */
    Response remove(Map<String, Object> reel) throws IOException;

    /** An uploaded picture becomes it. */
    Response upload(Map<String, Object> reel, Path upload, String filename) throws IOException;

    /** The thumbnail, kept in Catalog → Images for later. */
    Response keep(Map<String, Object> reel) throws IOException;

    /** {image}, {project: true} or {frame: seconds}. */
    Response choose(Map<String, Object> reel, Map<String, Object> body) throws IOException;
}
