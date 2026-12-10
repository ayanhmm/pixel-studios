package pixelstudios.videos.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Making, changing and removing videos (reels). */
public interface VideoService {
    /** The saved video with this id, or null. */
    Map<String, Object> find(String id);

    /** A new video in a project, from what New video sent. */
    Resp create(Map<String, Object> body) throws IOException;

    /** The video's own settings, as far as they're sent. */
    Resp update(Map<String, Object> reel, Map<String, Object> body) throws IOException;

    /** The video and its files, into Recently deleted. */
    Resp delete(Map<String, Object> reel) throws IOException;
}
