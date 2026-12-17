package pixelstudios.web;

import pixelstudios.catalog.api.PoseService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** Catalog → Templates → Poses: the routes. */
public final class PoseRoutes {
    private PoseRoutes() {}

    private static PoseService service;

    /** app.Main calls this before anything runs. */
    public static void use(PoseService service) {
        PoseRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("poses")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
