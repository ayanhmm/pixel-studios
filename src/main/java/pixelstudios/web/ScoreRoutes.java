package pixelstudios.web;

import pixelstudios.ai.api.ScoreService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** Accuracy score: {@code POST /<images|audio|videos>/<id>/score {via, output?}} (via "user": the owner's own {score, note?});
 *  (2026-12-17) {@code POST .../score/<key> {invalid}} leaves one out, {@code DELETE .../score/<key>} removes it. Outside the lock. */
public final class ScoreRoutes {
    private static ScoreService service;

    /** app.Main calls this before anything runs. */
    public static void use(ScoreService service) {
        ScoreRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 3 || p.size() > 4 || !p.get(2).equals("score") || !List.of("images", "audio", "videos").contains(p.get(0))) return null;
        if (p.size() == 4 && q.method().equals("DELETE")) return service.change(p.get(0), p.get(1), p.get(3), java.util.Map.of(), true);
        if (!q.method().equals("POST")) return null;
        return p.size() == 3 ? service.score(p.get(0), p.get(1), q.body()) : service.change(p.get(0), p.get(1), p.get(3), q.body(), false);
    }
}
