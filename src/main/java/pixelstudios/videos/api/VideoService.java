package pixelstudios.videos.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** Making, changing and removing videos (reels). */
public interface VideoService {
    /** The saved video with this id, or null. */
    Map<String, Object> find(String id);

    /** A new video in a project, from what New video sent. */
    Response create(Map<String, Object> body) throws IOException;

    /** The video's own settings, as far as they're sent. */
    Response update(Map<String, Object> reel, Map<String, Object> body) throws IOException;

    /** The video and its files, into Recently deleted. */
    Response delete(Map<String, Object> reel) throws IOException;
}
