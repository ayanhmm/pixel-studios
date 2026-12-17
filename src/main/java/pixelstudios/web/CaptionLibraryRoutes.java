package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.CaptionLibraryService;
import java.io.IOException;
import java.util.List;

/** The caption and hashtag library: POST /library, DELETE /library/&lt;id&gt;. */
public final class CaptionLibraryRoutes {
    private static CaptionLibraryService service;

    /** app.Main calls this before anything runs. */
    public static void use(CaptionLibraryService service) {
        CaptionLibraryRoutes.service = service;
    }

    public static Response route(Request q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("library")) return null;
        if (q.is("POST", "library")) return service.save(q.body());
        if (q.method().equals("DELETE") && parts.size() == 2) return service.remove(parts.get(1));
        return null;
    }
}
