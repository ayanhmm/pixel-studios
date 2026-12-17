package pixelstudios.web;

import pixelstudios.catalog.api.StoryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** A story's characters, places and things: a video's own, and a project's common ones. */
public final class StoryRoutes {
    private static StoryService service;

    /** app.Main calls this before anything runs. */
    public static void use(StoryService service) {
        StoryRoutes.service = service;
    }

    /** reels/&lt;rid&gt;/story…: POST story {id?, kind, name, notes}; DELETE story/&lt;sid&gt;; POST story/&lt;sid&gt;/image (raw);
     *  POST story/&lt;sid&gt;/await {site}; POST story/&lt;sid&gt;/cancel. */
    public static Response reel(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        return route(q, reel, null, sub);
    }

    /** projects/&lt;pid&gt;/story…: the same, for the project's common characters, places and things. */
    public static Response project(Request q) throws IOException {
        List<String> parts = q.parts();
        if (parts.size() < 3 || !parts.get(0).equals("projects") || !List.of("images", "story").contains(parts.get(2))) return null;   // story: the older name
        Map<String, Object> p = service.findProject(parts.get(1));
        if (p == null) return Response.err(404, "No such project.");
        return route(q, null, p, parts.subList(2, parts.size()));
    }

    private static Response route(Request q, Map<String, Object> reel, Map<String, Object> project, List<String> sub) throws IOException {
        if (sub.isEmpty() || !List.of("images", "story").contains(sub.get(0))) return null;   // story: the older name
        Map<String, Object> body = q.body();
        if (sub.size() == 1 && q.method().equals("POST")) return service.save(reel, project, body);
        if (sub.size() < 2) return null;
        Map<String, Object> card = service.find(reel, project, sub.get(1));
        if (card == null) return Response.err(404, "No such character or place.");
        String action = sub.size() > 2 ? sub.get(2) : "";
        if (action.isEmpty() && q.method().equals("DELETE")) return service.delete(reel, project, card);
        if (action.equals("image") && q.method().equals("POST"))
            return service.setPicture(reel, project, card, q.query(), body, q.upload(), q.filename());
        if (action.equals("await") && q.method().equals("POST")) return service.awaitPicture(reel, project, card, body);
        if (action.equals("cancel") && q.method().equals("POST")) return service.cancelAwait(reel, project, card);
        return null;
    }
}
