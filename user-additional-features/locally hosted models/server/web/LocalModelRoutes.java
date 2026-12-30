package pixelstudios.addons.localmodels.web;

import pixelstudios.addons.localmodels.api.LocalModelService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import java.util.List;

/** Locally hosted tools and models, under {@code /local-models}. The studio asks add-on routes outside its lock, so the
 *  ones that read or change the entries take it here. */
public final class LocalModelRoutes {
    private final LocalModelService service;

    public LocalModelRoutes(LocalModelService service) { this.service = service; }

    /** POST /local-models {id?, name, role, type, folder?, port, start?, health?, page_path?, idle_minutes?,
     *  start_timeout?, languages?, voices?, note?, settings?}; DELETE /local-models/&lt;id&gt;; POST /local-models/read-folder {folder};
     *  GET /local-models/&lt;id&gt;/log (under the lock). GET /local-models/&lt;id&gt;/memory, POST /local-models/pick-folder {folder?} and
     *  POST /local-models/&lt;id&gt;/start | stop | check | test {text?, language?, voice?} (outside it: they wait).
     *  GET /local-models/setup, POST /local-models/setup {name, agreed} and POST /local-models/setup/stop: setting up one that comes with the app (2026-12-30). */
    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("local-models")) return null;
        if (q.is("POST", "local-models", "pick-folder")) return service.pickFolder(q.body());   // the folder window: waits while it's open
        if (q.is("GET", "local-models", "setup")) return service.setups();
        if (q.is("POST", "local-models", "setup")) return service.setUp(q.body());
        if (q.is("POST", "local-models", "setup", "stop")) return service.stopSetup();
        if (p.size() == 3 && p.get(2).equals("memory") && q.method().equals("GET")) return service.memory(p.get(1));
        synchronized (Store.LOCK) {
            if (q.is("POST", "local-models", "read-folder")) return service.readFolder(q.body());
            if (p.size() == 3 && p.get(2).equals("log") && q.method().equals("GET")) return service.log(p.get(1));   // the last lines its host printed
            if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
            if (p.size() == 2 && q.method().equals("DELETE")) return service.remove(p.get(1));
        }
        if (p.size() == 3 && q.method().equals("POST")) return service.action(p.get(1), p.get(2), q.body());   // start, stop, check, test
        return null;
    }
}
