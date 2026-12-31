package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.voices.api.VoiceSampleService;
import java.util.List;

/** Catalog → Audio → Voice samples: the routes. Asked outside the lock: cutting a recording takes a moment. */
public final class VoiceSampleRoutes {
    private VoiceSampleRoutes() {}

    private static VoiceSampleService service;

    /** app.Main calls this before anything runs. */
    public static void use(VoiceSampleService service) { VoiceSampleRoutes.service = service; }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("voice-samples")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
