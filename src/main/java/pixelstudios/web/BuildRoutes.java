package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.BuildQueueService;
import java.util.List;

/** The build queue. Runs outside Store.LOCK. */
public final class BuildRoutes {
    private static BuildQueueService service;

    /** app.Main calls this before anything runs. */
    public static void use(BuildQueueService service) {
        BuildRoutes.service = service;
    }

    /** GET /builds → {jobs}; DELETE /builds/&lt;id&gt; cancels one (waiting: taken out of line; building: stopped, the old video kept). */
    public static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("builds")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 3 && p.get(1).equals("failed") && q.method().equals("DELETE")) return service.forgetFailure(p.get(2));   // forget a failure
        if (p.size() == 2 && q.method().equals("DELETE")) return service.cancel(p.get(1));
        return null;
    }
}
