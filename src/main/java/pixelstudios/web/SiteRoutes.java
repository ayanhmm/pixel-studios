package pixelstudios.web;

import pixelstudios.connections.api.SiteService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.Map;

/** The owner's own sites. */
public final class SiteRoutes {
    private static SiteService service;

    /** app.Main calls this before anything runs. */
    public static void use(SiteService service) {
        SiteRoutes.service = service;
    }

    // ------------------------------------------------------------ the user's own sites (built-in ones are config files)

    public static Response sites(Request q) {
        Map<String, Object> body = q.body();
        if (q.is("POST", "sites")) return service.save(body);
        // ---- where a site puts its watermark: {areas: [{label, x, y, w, h}]} in % of the picture, or {reset: true}
        if (q.method().equals("POST") && q.parts().size() == 3 && q.parts().get(0).equals("sites") && q.parts().get(2).equals("watermarks"))
            return service.saveWatermarks(q.parts().get(1), body);
        if (q.method().equals("DELETE") && q.parts().size() == 2 && q.parts().get(0).equals("sites"))
            return service.remove(q.parts().get(1));
        return null;
    }
}
