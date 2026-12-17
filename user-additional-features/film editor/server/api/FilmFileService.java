package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** Files brought in, and stills. */
public interface FilmFileService {
    /** The file sent with the request, kept in its project's or video's folder. */
    Response upload(Request q) throws IOException;

    /** A still of one moment of a piece (for a freeze frame). */
    Response frame(Map<String, Object> body) throws IOException;
}
