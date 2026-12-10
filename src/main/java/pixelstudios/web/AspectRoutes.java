package pixelstudios.web;

import pixelstudios.catalog.api.AspectService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.util.List;

/** Catalog → Templates → Movable aspects: the routes. */
public final class AspectRoutes {
    private AspectRoutes() {}

    /** Set by app.Main. */
    public static AspectService service;

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("aspects")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
