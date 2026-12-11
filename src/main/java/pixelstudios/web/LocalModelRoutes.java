package pixelstudios.web;

import pixelstudios.ai.api.LocalModelService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.util.List;

/** Locally hosted tools and models, under {@code /local-models}. */
public final class LocalModelRoutes {
    private static LocalModelService service;

    /** app.Main calls this before anything runs. */
    public static void use(LocalModelService service) {
        LocalModelRoutes.service = service;
    }

    /** Under the lock: POST /local-models {id?, name, role, type, folder?, port, start?, health?, page_path?, idle_minutes?,
     *  start_timeout?, languages?, voices?, note?}; DELETE /local-models/&lt;id&gt;; POST /local-models/read-folder {folder};
     *  GET /local-models/&lt;id&gt;/log. */
    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("local-models")) return null;
        if (q.is("POST", "local-models", "read-folder")) return service.readFolder(q.body());
        if (p.size() == 3 && p.get(2).equals("log") && q.method().equals("GET")) return service.log(p.get(1));   // the last lines its host printed
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.remove(p.get(1));
        return null;
    }

    /** Outside the lock: POST /local-models/pick-folder {folder?}. */
    static Resp pickFolder(Req q) {
        List<String> p = q.parts();
        if (p.size() == 2 && p.get(0).equals("local-models") && p.get(1).equals("pick-folder") && q.method().equals("POST")) return service.pickFolder(q.body());
        return null;
    }

    /** Outside the lock: POST /local-models/&lt;id&gt;/start | stop | check | test {text?, language?, voice?}. */
    static Resp action(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(0).equals("local-models") || !q.method().equals("POST")) return null;
        return service.action(p.get(1), p.get(2), q.body());
    }
}
