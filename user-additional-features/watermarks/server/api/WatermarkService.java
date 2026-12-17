package pixelstudios.addons.watermarks.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Making, changing and deleting the owner's watermarks. mark is a saved watermark. All under the lock. */
public interface WatermarkService {
    /** Adds a watermark, or changes the one body names: {id?, name, kind, text?, color?, font?, style?, folder?, place?, places?}. */
    Response save(Map<String, Object> body);

    /** A picture uploaded for it (upload is null when none was sent). */
    Response setPicture(Map<String, Object> mark, Path upload, String filename) throws IOException;

    /** Made on an image site: it waits for the next picture from it. */
    Response await(Map<String, Object> mark, Map<String, Object> body);

    /** Stops waiting. */
    Response cancel(Map<String, Object> mark);

    /** Into Recently deleted. */
    Response delete(Map<String, Object> mark);

    /** A picture picked up from downloads for a watermark that was waiting for one. With see_through, white becomes
     *  see-through (most image sites can't make a transparent background). */
    void attachPicture(Map<String, Object> mark, Path src) throws IOException;
}
