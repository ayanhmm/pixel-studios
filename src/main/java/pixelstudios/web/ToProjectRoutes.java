package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.projects.api.ToProjectService;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** A video's card moved to its project: POST /reels/&lt;rid&gt;/to-project. */
public final class ToProjectRoutes {
    private static ToProjectService service;

    /** app.Main calls this before anything runs. */
    public static void use(ToProjectService service) {
        ToProjectRoutes.service = service;
    }

    public static Response route(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.size() != 1 || !sub.get(0).equals("to-project") || !q.method().equals("POST")) return null;
        return service.move(reel, q.body());
    }
}
