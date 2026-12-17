package pixelstudios.web;

import pixelstudios.catalog.api.VideoCardService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** A project's and a video's video cards: the routes. */
public final class CardRoutes {
    private CardRoutes() {}

    private static VideoCardService service;

    /** app.Main calls this before anything runs. */
    public static void use(VideoCardService service) {
        CardRoutes.service = service;
    }

    /** /reels/<rid>/videos… and /projects/<pid>/videos… (cards). Under the lock. */
    public static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 3 || p.size() > 4 || !p.get(2).equals("videos") || !List.of("reels", "projects").contains(p.get(0))) return null;
        if (p.size() == 4 && !q.method().equals("DELETE")) return null;
        boolean reel = p.get(0).equals("reels");
        if (p.size() == 4) return service.delete(reel, p.get(1), p.get(3));
        if (!q.method().equals("POST")) return service.unanswered(reel, p.get(1));
        return service.save(reel, p.get(1), q.body());
    }
}
