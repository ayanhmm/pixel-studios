package pixelstudios.web;

import pixelstudios.videos.api.VideoService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Videos and their clips. */
public final class ReelRoutes {
    private static VideoService service;

    /** app.Main calls this before anything runs. */
    public static void use(VideoService service) {
        ReelRoutes.service = service;
    }


    // ------------------------------------------------------------ videos (reels) and their clips

    public static Response reels(Request q) throws IOException {
        Map<String, Object> body = q.body();
        List<String> parts = q.parts();
        if (q.is("POST", "reels")) return service.create(body);
        if (parts.size() < 2 || !parts.get(0).equals("reels")) return null;
        Map<String, Object> reel = service.find(parts.get(1));
        if (reel == null) return Response.err(404, "Reel not found");
        List<String> sub = parts.subList(2, parts.size());
        Response thumb = ThumbnailRoutes.route(q, reel, sub);
        if (thumb == null) thumb = WarningRoutes.route(q, reel, sub);   // the video's warnings that need no drawing
        if (thumb == null) thumb = CaptionRoutes.route(q, reel, sub);
        if (thumb == null) thumb = StoryRoutes.reel(q, reel, sub);
        if (thumb == null) thumb = ToProjectRoutes.route(q, reel, sub);   // (2026-12-08) a video's card moved to its project
        if (thumb == null) thumb = ImportRoutes.reel(q, reel, sub);   // the whole video as one JSON document (⤓ Import, ⤒ Export)
        if (thumb != null) return thumb;
        if (sub.isEmpty() && q.method().equals("POST")) return service.update(reel, body);
        if (sub.isEmpty() && q.method().equals("DELETE")) return service.delete(reel);
        return ClipRoutes.route(q, reel, sub);
    }
}
