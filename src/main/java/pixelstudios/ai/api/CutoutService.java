package pixelstudios.ai.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;

/** Remove background, for one picture in Catalog → Images. Called outside the lock (a local model takes a moment). */
public interface CutoutService {
    /** Why this picture can't have its background removed (it isn't there, or is itself a cut-out), or null. */
    Response refusal(String id);

    /** Stops waiting for a site's result. */
    Response cancel(String id);

    /** The owner adds the result by hand. upload: the file sent, or null; via: the connection it came from, or null for the one waited for. */
    Response upload(String id, Path upload, String filename, String via) throws IOException;

    /** Has the connection via remove it: at once with a model on this Mac, else the studio waits for the site's download. */
    Response remove(String id, String via) throws IOException;
}
