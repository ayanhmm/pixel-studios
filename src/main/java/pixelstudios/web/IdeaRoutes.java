package pixelstudios.web;

import pixelstudios.ai.api.IdeaService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Who;
import java.io.IOException;
import java.util.List;

/** The Idea Board, under {@code /ideas}. Under the lock. */
public final class IdeaRoutes {
    private static IdeaService service;

    /** app.Main calls this before anything runs. */
    public static void use(IdeaService service) {
        IdeaRoutes.service = service;
    }

    static Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("ideas")) return null;
        Who who = Who.OWNER;   // (2027-01-02) who is asking: always the owner until there is a sign-in
        if (q.is("POST", "ideas")) return service.create(who, q.body());
        if (p.size() < 2) return null;
        String id = p.get(1);
        Response missing = service.missing(who, id);
        if (missing != null) return missing;
        List<String> sub = p.subList(2, p.size());
        String m = q.method();
        if (sub.isEmpty() && m.equals("POST")) return service.edit(who, id, q.body());
        if (sub.isEmpty() && m.equals("DELETE")) return service.delete(who, id);
        if (sub.equals(List.of("images")) && m.equals("POST")) return service.addPicture(who, id, q.upload(), q.filename());
        if (sub.size() == 2 && sub.get(0).equals("images")) {
            String picture = sub.get(1);
            missing = service.missingPicture(who, id, picture);
            if (missing != null) return missing;
            if (m.equals("POST")) return service.changePicture(who, id, picture, q.body());
            if (m.equals("DELETE")) return service.removePicture(who, id, picture);
            return null;
        }
        if (sub.equals(List.of("to-video")) && m.equals("POST")) return service.toVideo(who, id, q.body());   // a script-only video in a project, from this idea
        return null;
    }
}
