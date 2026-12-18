package pixelstudios.videos.service;

import pixelstudios.http.Response;
import pixelstudios.util.Util;
import pixelstudios.videos.VideoWarnings;
import pixelstudios.videos.api.VideoWarningService;
import java.util.List;
import java.util.Map;

/** A video's warnings that need no drawing: scenes left out, missing pictures, voices, files, no cover. */
public final class VideoWarningServiceImpl implements VideoWarningService {
    @Override public Response warnings(Map<String, Object> reel, String only) {
        // only=video: the whole video's; only=video,pictures (2026-12-18, the clips editor's ⚠): those and its pictures' own
        // (a rigged character with no eyes…), which the page doesn't work out itself; anything else: all of them
        List<Map<String, Object>> list = switch (only) {
            case "video" -> VideoWarnings.video(reel);
            case "video,pictures" -> VideoWarnings.of(reel).stream()
                    .filter(w -> Util.str(w, "scene_id").isEmpty() || VideoWarnings.PICTURE.equals(Util.str(w, "kind"))).toList();
            default -> VideoWarnings.of(reel);
        };
        long must = list.stream().filter(w -> Util.truthy(w, "must_fix")).count();
        return Response.ok(Util.obj("warnings", list, "must_fix", must));
    }
}
