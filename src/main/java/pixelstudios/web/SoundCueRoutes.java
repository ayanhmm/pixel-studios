package pixelstudios.web;

import pixelstudios.catalog.api.SoundCueService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** (2027-01-02) Catalog → Audio → Sound cues: GET sound-cues, POST sound-cues {id?, name, …}, DELETE sound-cues/<id>. */
public final class SoundCueRoutes {
    private SoundCueRoutes() {}

    private static SoundCueService service;

    /** app.Main calls this before anything runs. */
    public static void use(SoundCueService service) { SoundCueRoutes.service = service; }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("sound-cues")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return service.list();
        if (p.size() == 1 && q.method().equals("POST")) return service.save(q.body());
        if (p.size() == 2 && q.method().equals("DELETE")) return service.delete(p.get(1));
        return null;
    }
}
