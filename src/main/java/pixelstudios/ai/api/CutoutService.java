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

    /** (2026-12-29) The same, then cleaned up when clean is given ({@code true} or {strength}) and it is done at once;
     *  without it exactly as {@link #remove(String, String)}. */
    Response remove(String id, String via, Object clean) throws IOException;

    /** A cut-out variant's clean-up: {variant, strength?, preview: true, max?} shows it without saving (a PNG data
     *  address, max on its longest side; 0 for the whole); {variant, strength?} saves it into the same variant;
     *  {variant, undo: true} goes back to the uncleaned version. */
    Response clean(String id, java.util.Map<String, Object> body) throws IOException;

    /** (2026-12-29) A clean-up finished by hand (Erase and Bring back): upload is the PNG the page drew, the same shape as
     *  the cut-out; kept into the same variant like a saved clean-up, marked edited. strength: the one it started from. */
    Response brushed(String id, Path upload, String variant, String strength) throws IOException;
}
