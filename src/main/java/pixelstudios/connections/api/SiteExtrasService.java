package pixelstudios.connections.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** What is kept beside any site: its limit, how much of it was used, its usage notes, its icon, and an open API's last Test. */
public interface SiteExtrasService {
    /** Asks an open API its Test address and keeps what came back. Runs outside the lock, which it takes only to
     *  read the site and to save the result. */
    Response test(String sid);

    /** {count, per}, or {reset: true}. */
    Response saveLimit(String sid, Map<String, Object> body);

    /** {add: 1 | -1}, or {set: n}. */
    Response saveUsage(String sid, Map<String, Object> body);

    /** {usage_notes: text}, or {usage_notes: null} for the built-in ones back. */
    Response saveUsageNotes(String sid, Map<String, Object> body);

    /** The owner's own icon: a raw picture, with the name it came with. */
    Response saveIcon(String sid, Path upload, String filename) throws IOException;

    /** Back to its logo. */
    Response removeIcon(String sid) throws IOException;

    /** For a method that does nothing to these: 404 when there's no such site, else null. */
    Response unanswered(String sid);
}
