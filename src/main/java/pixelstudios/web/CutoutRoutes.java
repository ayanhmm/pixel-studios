package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.ai.api.CutoutService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;

/** Remove background: {@code POST /images/<id>/cutout[/upload|/cancel|/clean|/brushed]}; {@code {via, clean?}} cleans it up
 *  after removal (2026-12-29). Outside the lock. */
public final class CutoutRoutes {
    private static CutoutService service;

    /** app.Main calls this before anything runs. */
    public static void use(CutoutService service) {
        CutoutRoutes.service = service;
    }

    static Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || p.size() > 4 || !p.get(0).equals("images") || !p.get(2).equals("cutout") || !q.method().equals("POST")) return null;
        String id = p.get(1), action = p.size() == 4 ? p.get(3) : "";
        return switch (action) {
            case "cancel" -> service.cancel(id);
            case "upload" -> service.upload(id, q.upload(), q.filename(), q.query().get(Keys.VIA));
            case "clean" -> service.clean(id, q.body());   // (2026-12-29) look at, save or undo a cut-out's clean-up
            case "brushed" -> service.brushed(id, q.upload(), q.query().getOrDefault(Keys.VARIANT, ""), q.query().getOrDefault(pixelstudios.ai.api.AiKeys.STRENGTH, ""));   // ... finished by hand
            case "" -> q.body().get(Keys.CLEAN) == null ? service.remove(id, Util.str(q.body(), Keys.VIA)) : service.remove(id, Util.str(q.body(), Keys.VIA), q.body().get(Keys.CLEAN));
            default -> service.refusal(id);   // a missing picture is said so; anything else isn't a route here
        };
    }
}
