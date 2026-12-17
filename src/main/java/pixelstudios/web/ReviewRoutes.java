package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.ai.api.ReviewService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** A video's reviews, under {@code /reels/<id>/reviews} (the list of them is in {@code ai.Reviews}). Under the lock. */
public final class ReviewRoutes {
    private static ReviewService service;

    /** app.Main calls this before anything runs. */
    public static void use(ReviewService service) {
        ReviewRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 3 || !p.get(0).equals("reels") || !p.get(2).equals("reviews")) return null;
        String reel = p.get(1), m = q.method();
        Response missing = service.missingVideo(reel);
        if (missing != null) return missing;
        if (p.size() == 3 && m.equals("GET")) return service.list(reel, "1".equals(q.query().get(Keys.OPEN)) || "true".equals(q.query().get(Keys.OPEN)));
        if (p.size() == 3 && m.equals("POST")) return service.add(reel, q.body());
        if (p.size() < 4) return noRoute();
        String review = p.get(3);
        missing = service.missingReview(reel, review);
        if (missing != null) return missing;
        if (p.size() == 4 && m.equals("DELETE")) return service.remove(reel, review);
        if (p.size() == 4 && m.equals("POST")) return service.change(reel, review, q.body());
        if (p.size() == 5 && p.get(4).equals("comments") && m.equals("POST")) return service.addComment(reel, review, q.body());
        if (p.size() == 6 && p.get(4).equals("comments")) {
            String comment = p.get(5);
            missing = service.missingComment(reel, review, comment);
            if (missing != null) return missing;
            if (m.equals("DELETE")) return service.removeComment(reel, review, comment);
            if (m.equals("POST")) return service.changeComment(reel, review, comment, q.body());
        }
        return noRoute();
    }

    private static Response noRoute() { return Response.err(404, "No such review route."); }
}
