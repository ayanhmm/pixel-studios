package pixelstudios.web;

import pixelstudios.catalog.api.AspectService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** Catalog → Templates → Movable aspects: the routes. */
public final class AspectRoutes {
    private AspectRoutes() {}

    private static AspectService service;

    /** app.Main calls this before anything runs. */
    public static void use(AspectService service) {
        AspectRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("aspects")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
