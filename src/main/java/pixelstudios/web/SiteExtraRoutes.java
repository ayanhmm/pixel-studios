package pixelstudios.web;

import pixelstudios.connections.api.SiteExtrasService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/** A site's limit, usage, usage notes and icon, and an open API's Test. */
public final class SiteExtraRoutes {
    private SiteExtraRoutes() {}

    private static SiteExtrasService service;

    /** app.Main calls this before anything runs. */
    public static void use(SiteExtrasService service) {
        SiteExtraRoutes.service = service;
    }

    /** POST /sites/&lt;id&gt;/test. Called outside the studio's lock (a slow answer must not hold it up). */
    static Response test(Request q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(0).equals("sites") || !p.get(2).equals("test") || !q.method().equals("POST")) return null;
        return service.test(p.get(1));
    }

    /** POST /sites/&lt;id&gt;/limit {count, per} | {reset: true}; POST /sites/&lt;id&gt;/usage {add: 1 | -1};
     *  POST /sites/&lt;id&gt;/notes {usage_notes: text or null};
     *  POST /sites/&lt;id&gt;/icon (raw picture, header X-Filename); DELETE /sites/&lt;id&gt;/icon (back to its logo). */
    static Response route(Request q) throws IOException {
        List<String> parts = q.parts();
        if (parts.size() != 3 || !parts.get(0).equals("sites")) return null;
        String id = parts.get(1), what = parts.get(2);
        if (!List.of("limit", "usage", "notes", "icon").contains(what)) return null;
        if (what.equals("limit") && q.method().equals("POST")) return service.saveLimit(id, q.body());
        if (what.equals("usage") && q.method().equals("POST")) return service.saveUsage(id, q.body());
        if (what.equals("notes") && q.method().equals("POST")) return service.saveUsageNotes(id, q.body());
        if (what.equals("icon") && q.method().equals("POST")) return service.saveIcon(id, q.upload(), q.filename());
        if (what.equals("icon") && q.method().equals("DELETE")) return service.removeIcon(id);
        return service.unanswered(id);
    }
}
