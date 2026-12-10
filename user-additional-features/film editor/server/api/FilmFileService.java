package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Files brought in, and stills. */
public interface FilmFileService {
    /** The file sent with the request, kept in its project's or video's folder. */
    Resp upload(Req q) throws IOException;

    /** A still of one moment of a piece (for a freeze frame). */
    Resp frame(Map<String, Object> body) throws IOException;
}
