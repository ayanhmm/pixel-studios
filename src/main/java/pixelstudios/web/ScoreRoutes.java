package pixelstudios.web;

import pixelstudios.ai.api.ScoreService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** Accuracy score: {@code POST /<images|audio|videos>/<id>/score {via, output?}}. Outside the lock. */
public final class ScoreRoutes {
    private static ScoreService service;

    /** app.Main calls this before anything runs. */
    public static void use(ScoreService service) {
        ScoreRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(2).equals("score") || !q.method().equals("POST") || !List.of("images", "audio", "videos").contains(p.get(0))) return null;
        return service.score(p.get(0), p.get(1), q.body());
    }
}
