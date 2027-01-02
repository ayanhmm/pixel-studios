package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.videos.api.ClipService;
import pixelstudios.videos.api.ClipVideoService;
import pixelstudios.videos.api.SceneService;
import pixelstudios.videos.api.ScriptService;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Routes under /api/reels/&lt;id&gt;/…: clips, order, build, reveal. Runs under Store.LOCK. */
public final class ClipRoutes {
    private static ClipService service;
    private static SceneService scenes;
    private static ClipVideoService videos;
    private static ScriptService script;

    /** app.Main calls this before anything runs. */
    public static void use(ClipService service, SceneService scenes, ClipVideoService videos, ScriptService script) {
        ClipRoutes.script = script;
        ClipRoutes.service = service;
        ClipRoutes.scenes = scenes;
        ClipRoutes.videos = videos;
    }

    public static Response route(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        Map<String, Object> body = q.body();
        String m = q.method();
        if (sub.equals(List.of("clips")) && m.equals("POST")) return service.add(reel, body);
        // ---- {clips: {clip id: [{audio, at: s into the scene, volume?}]}}: when each scene's SFX play
        if (sub.equals(List.of("sfx-times")) && m.equals("POST")) return service.sfxTimes(reel, body);
        // ---- (2027-01-02) {scenes: [ids]}: those that drag end sooner (the Dragging scene alert's Trim); {scenes: [{id, length, auto}]}: their lengths back (its undo)
        if (sub.equals(List.of("trim-ends")) && m.equals("POST")) return service.trimEnds(reel, body);
        if (sub.equals(List.of("scene-lengths")) && m.equals("POST")) return service.sceneLengths(reel, body);
        if (sub.equals(List.of("order")) && m.equals("POST")) return service.order(reel, body);
        if (sub.equals(List.of("script-from-scenes")) && m.equals("POST")) return service.scriptFromScenes(reel);
        // ---- (2026-12-31) {script}: what saving it would do to the scenes; {parts, how}: pieces of a script as scenes
        if (sub.equals(List.of("script-check")) && m.equals("POST")) return script.check(reel, body);
        if (sub.equals(List.of("script-split")) && m.equals("POST")) return script.split(reel, pixelstudios.util.Util.list(body.get("parts")), pixelstudios.util.Util.str(body, "how"));
        if (sub.equals(List.of("build")) && m.equals("POST")) return service.build(reel, body);   // put in the build queue (Builds); ?wait=1 waits for it (Api)
        if (sub.equals(List.of("reveal")) && m.equals("POST")) return service.reveal(reel, body);
        // ---- /reels/<id>/publish/<platform>/<account>/mark
        if (sub.size() == 4 && sub.get(0).equals("publish") && Store.PLATFORMS.contains(sub.get(1)) && sub.get(3).equals("mark") && q.method().equals("POST"))
            return service.markPublished(q, reel, sub.get(1), sub.get(2));
        if (sub.size() >= 2 && sub.get(0).equals("clips")) return clip(q, reel, sub);
        return null;
    }

    // ------------------------------------------------------------ /reels/<id>/clips/<cid>[/action]
    private static Response clip(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        Map<String, Object> body = q.body();
        String m = q.method();
        Map<String, Object> clip = scenes.find(reel, sub.get(1));
        if (clip == null) return Response.err(404, "Clip not found");
        String action = sub.size() > 2 ? sub.get(2) : "";
        if (action.equals("template-spec") && m.equals("GET")) return scenes.templateSpec(reel, clip);   // what to make, exactly
        switch (action) {
            case "" -> {
                if (m.equals("POST")) return scenes.edit(reel, clip, body);
                if (m.equals("DELETE")) return scenes.delete(reel, clip);
            }
            case "duplicate" -> { return m.equals("POST") ? scenes.duplicate(reel, clip) : null; }
            case "await" -> { return videos.awaitVideo(reel, clip); }
            case "cancel" -> { return videos.cancelAwait(reel, clip); }
            case "reprocess" -> { return videos.reprocess(reel, clip); }
            case "upload" -> { return videos.upload(reel, clip, q.upload(), q.filename()); }
            case "import" -> { return videos.importFile(reel, clip, body); }
            default -> { }
        }
        return null;
    }
}
