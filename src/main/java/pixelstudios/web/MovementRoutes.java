package pixelstudios.web;

import pixelstudios.catalog.api.MovementService;
import pixelstudios.http.Response;
import pixelstudios.http.Request;
import java.util.List;

/** The movements: the routes. */
public final class MovementRoutes {
    private MovementRoutes() {}

    private static MovementService movements;

    /** app.Main calls this before anything runs. */
    public static void use(MovementService movements) {
        MovementRoutes.movements = movements;
    }

    public static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("movements")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return movements.list();
        if (p.size() == 1 && q.method().equals("POST")) return movements.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return movements.delete(p.get(1));
        return null;
    }
}
