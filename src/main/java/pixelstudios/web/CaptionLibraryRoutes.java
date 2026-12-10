package pixelstudios.web;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.videos.api.CaptionLibraryService;
import java.io.IOException;
import java.util.List;

/** The caption and hashtag library: POST /library, DELETE /library/&lt;id&gt;. */
public final class CaptionLibraryRoutes {
    /** Set by app.Main. */
    public static CaptionLibraryService service;

    public static Resp route(Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("library")) return null;
        if (q.is("POST", "library")) return service.save(q.body());
        if (q.method().equals("DELETE") && parts.size() == 2) return service.remove(parts.get(1));
        return null;
    }
}
