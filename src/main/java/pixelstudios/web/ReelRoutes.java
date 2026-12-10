package pixelstudios.web;

import pixelstudios.videos.Captions;
import pixelstudios.videos.Clips;
import pixelstudios.videos.Extras;
import pixelstudios.videos.api.VideoService;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Story;
import pixelstudios.imports.Import;
import pixelstudios.projects.ToProject;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Videos and their clips. */
public final class ReelRoutes {
    /** Set by app.Main. */
    public static VideoService service;


    // ------------------------------------------------------------ videos (reels) and their clips

    public static Resp reels(Req q) throws IOException {
        Map<String, Object> body = q.body();
        List<String> parts = q.parts();
        if (q.is("POST", "reels")) return service.create(body);
        if (parts.size() < 2 || !parts.get(0).equals("reels")) return null;
        Map<String, Object> reel = service.find(parts.get(1));
        if (reel == null) return Resp.err(404, "Reel not found");
        List<String> sub = parts.subList(2, parts.size());
        Resp thumb = Extras.thumbRoute(q, reel, sub);
        if (thumb == null) thumb = Captions.captionRoute(q, reel, sub);
        if (thumb == null) thumb = Story.route(q, reel, sub);
        if (thumb == null) thumb = ToProject.route(q, reel, sub);   // (2026-12-08) a video's card moved to its project
        if (thumb == null) thumb = Import.route(q, reel, sub);   // the whole video as one JSON document (⤓ Import, ⤒ Export)
        if (thumb != null) return thumb;
        if (sub.isEmpty() && q.method().equals("POST")) return service.update(reel, body);
        if (sub.isEmpty() && q.method().equals("DELETE")) return service.delete(reel);
        return Clips.route(q, reel, sub);
    }
}
