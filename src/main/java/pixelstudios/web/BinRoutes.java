package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.bin.api.BinService;
import pixelstudios.util.U;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import java.util.List;

/** Recently deleted: the routes. */
public final class BinRoutes {
    private BinRoutes() {}

    private static BinService service;

    /** app.Main calls this before anything runs. */
    public static void use(BinService service) {
        BinRoutes.service = service;
    }

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("bin")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() != 2 || !q.method().equals("POST") || !List.of("restore", "delete").contains(p.get(1))) return null;
        List<Object> ids = U.list(q.body().get(Keys.IDS));
        return p.get(1).equals("restore") ? service.restore(ids) : service.delete(ids);
    }
}
