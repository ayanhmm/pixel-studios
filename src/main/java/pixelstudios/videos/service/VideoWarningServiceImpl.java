package pixelstudios.videos.service;

import pixelstudios.catalog.Alerts;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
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
                    .filter(w -> Util.str(w, "scene_id").isEmpty() || List.of("picture-warning", "movement-cant-play", "dialogue-delivery", "dragging-scene").contains(Util.str(w, "alert"))).toList();
            default -> VideoWarnings.of(reel);
        };
        // (2026-12-29) the owner's say: a kind turned off in a scene is listed apart, and never holds a build; the owner's own come with the rest
        Alerts.Split s = Alerts.split(reel, list, w -> Util.str(w, "scene_id") + "|" + Util.str(w, "kind"));
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        for (Map<String, Object> w : s.on()) if (Util.truthy(w, "own")) {
            int i = 0;
            while (i < clips.size() && !Util.str(clips.get(i), Keys.ID).equals(Util.str(w, "scene_id"))) i++;
            if (i == clips.size()) w.put("scene_id", "");
            w.put("scene", i == clips.size() ? VideoWarnings.WHOLE : Util.truthy(clips.get(i), Keys.NAME) ? Util.str(clips.get(i), Keys.NAME) : "Clip " + (i + 1));
            w.put("must_fix", false);
        }
        list = s.on();
        long must = list.stream().filter(w -> Util.truthy(w, "must_fix")).count();
        return Response.ok(Util.obj("warnings", list, "off", s.off(), "must_fix", must));
    }
}
