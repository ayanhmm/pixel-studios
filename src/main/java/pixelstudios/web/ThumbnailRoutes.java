package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.ThumbnailService;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** A video's thumbnail. */
public final class ThumbnailRoutes {
    private static ThumbnailService service;

    /** app.Main calls this before anything runs. */
    public static void use(ThumbnailService service) {
        ThumbnailRoutes.service = service;
    }

    /** /reels/&lt;id&gt;/thumbnail: POST {frame: seconds} or {project: true}; POST …/thumbnail/upload (raw picture); DELETE. Under the lock. */
    public static Response route(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("thumbnail")) return null;
        Map<String, Object> body = q.body();
        if (q.method().equals("DELETE") && sub.size() == 1) return service.remove(reel);
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) return service.upload(reel, q.upload(), q.filename());
        if (sub.size() == 2 && sub.get(1).equals("keep")) return service.keep(reel);   // keep the thumbnail in Catalog → Images for later
        if (sub.size() != 1) return null;
        return service.choose(reel, body);
    }
}
