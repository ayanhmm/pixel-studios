package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.VideoWarningService;
import java.util.List;
import java.util.Map;

/** A video's warnings (2026-12-15). */
public final class WarningRoutes {
    private static VideoWarningService service;

    /** app.Main calls this before anything runs. */
    public static void use(VideoWarningService service) {
        WarningRoutes.service = service;
    }

    /** GET /reels/&lt;id&gt;/warnings[?only=video or ?only=video,pictures]. Under the lock. */
    public static Response route(Request q, Map<String, Object> reel, List<String> sub) {
        if (!q.method().equals("GET") || sub.size() != 1 || !sub.get(0).equals("warnings")) return null;
        return service.warnings(reel, q.query().getOrDefault("only", ""));
    }
}
