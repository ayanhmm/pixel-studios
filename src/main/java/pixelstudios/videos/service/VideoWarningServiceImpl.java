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
        List<Map<String, Object>> list = only.equals("video") ? VideoWarnings.video(reel) : VideoWarnings.of(reel);
        long must = list.stream().filter(w -> Util.truthy(w, "must_fix")).count();
        return Response.ok(Util.obj("warnings", list, "must_fix", must));
    }
}
