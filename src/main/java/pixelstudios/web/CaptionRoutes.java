package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.CaptionService;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** A video's captioned version. */
public final class CaptionRoutes {
    private static CaptionService service;

    /** app.Main calls this before anything runs. */
    public static void use(CaptionService service) {
        CaptionRoutes.service = service;
    }

    /** /reels/&lt;id&gt;/captions: POST {site} (waiting for it from that site) or {use}; POST …/captions/upload; DELETE. Under the lock. */
    public static Response route(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("captions")) return null;
        Map<String, Object> body = q.body();
        if (q.method().equals("DELETE") && sub.size() == 1) return service.remove(reel);
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) return service.upload(reel, q.upload(), q.filename());
        if (sub.size() != 1) return null;
        return service.set(reel, body);
    }
}
