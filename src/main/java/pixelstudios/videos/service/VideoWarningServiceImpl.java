package pixelstudios.videos.service;

import pixelstudios.http.Resp;
import pixelstudios.util.U;
import pixelstudios.videos.VideoWarnings;
import pixelstudios.videos.api.VideoWarningService;
import java.util.List;
import java.util.Map;

/** A video's warnings that need no drawing: scenes left out, missing pictures, voices, files, no cover. */
public final class VideoWarningServiceImpl implements VideoWarningService {
    @Override public Resp warnings(Map<String, Object> reel, String only) {
        List<Map<String, Object>> list = only.equals("video") ? VideoWarnings.video(reel) : VideoWarnings.of(reel);
        long must = list.stream().filter(w -> U.truthy(w, "must_fix")).count();
        return Resp.ok(U.obj("warnings", list, "must_fix", must));
    }
}
