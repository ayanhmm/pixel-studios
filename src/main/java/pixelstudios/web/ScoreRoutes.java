package pixelstudios.web;

import pixelstudios.ai.api.ScoreService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import java.util.List;

/** Accuracy score: {@code POST /<images|audio|videos>/<id>/score {via, output?}}. Outside the lock. */
public final class ScoreRoutes {
    /** Set by app.Main. */
    public static ScoreService service;

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(2).equals("score") || !q.method().equals("POST") || !List.of("images", "audio", "videos").contains(p.get(0))) return null;
        return service.score(p.get(0), p.get(1), q.body());
    }
}
