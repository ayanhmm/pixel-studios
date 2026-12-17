package pixelstudios.web;

import pixelstudios.ai.api.GenerateService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** A card's file got from a prompt: {@code POST /<reels|projects>/<id>/<images|videos>/<card>/generate}. Outside the lock. */
public final class GenerateRoutes {
    private static GenerateService service;

    /** app.Main calls this before anything runs. */
    public static void use(GenerateService service) {
        GenerateRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() != 5 || !List.of("reels", "projects").contains(p.get(0)) || !List.of("images", "videos").contains(p.get(2)) || !p.get(4).equals("generate") || !q.method().equals("POST")) return null;
        return service.generate(p.get(0).equals("reels"), p.get(1), p.get(2).equals("videos"), p.get(3));
    }
}
