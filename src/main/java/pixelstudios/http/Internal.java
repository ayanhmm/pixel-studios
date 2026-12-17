package pixelstudios.http;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** A route called from inside the studio by code already holding Store.LOCK (the Idea Board making a video, an
 *  import), so it's checked and saved as the page's own request is. */
public final class Internal {
    private Internal() {}

    public interface Routes {
        Response answer(Request q) throws IOException;
    }

    /** The studio's routes; set when it starts. */
    private static Routes studio;

    public static void use(Routes routes) { studio = routes; }

    public static Response call(String method, Map<String, Object> body, String... parts) throws IOException {
        return studio.answer(new Request(method, List.of(parts), body, new byte[0], null, ""));
    }
}
