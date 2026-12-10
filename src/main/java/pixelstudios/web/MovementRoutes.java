package pixelstudios.web;

import pixelstudios.catalog.api.MovementService;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import java.util.List;

/** The movements: the routes. */
public final class MovementRoutes {
    private MovementRoutes() {}

    /** app.Main fills this in before anything runs. */
    public static MovementService movements;

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("movements")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return movements.list();
        if (p.size() == 1 && q.method().equals("POST")) return movements.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return movements.delete(p.get(1));
        return null;
    }
}
