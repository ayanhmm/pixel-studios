package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.nio.file.Path;
import java.util.Map;

/** Catalog → Videos. */
public interface CatalogVideoService {
    /** A raw file, with the name it came with; query: ?name=&tags=&quality=&start=&length=. Runs outside the lock
     *  (converting takes a while), which it takes only to keep the video. */
    Response upload(Path upload, String filename, Map<String, String> query);

    /** Rename, tags. */
    Response edit(String id, Map<String, Object> body);

    /** Into Recently deleted; refused while something uses it, unless forced. */
    Response delete(String id, boolean force);

    /** For a method that does nothing to a video: 404 when there's no such one, else null. */
    Response unanswered(String id);
}
