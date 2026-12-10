package pixelstudios.videos;

import pixelstudios.util.U;
import pixelstudios.util.Json;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.Accounts;
import pixelstudios.scenes.Scenes;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import pixelstudios.connections.Posts;
import java.util.Map;
import java.util.List;

/** Duplicating a scene, and marking where a clip came from. */
public final class ClipCopies {
    private ClipCopies() {}

    /** Marked by hand: {posted: true, url?} (it was posted another way) or {posted: false} (it isn't up). Needs no add-on;
     *  uploading, scheduling and the rest of publishing are the publishing add-on's routes. */
    public static Resp mark(Req q, Map<String, Object> reel, String platform, String account) {
        Map<String, Object> body = q.body();
        if (Accounts.get(platform, account) == null) return Resp.err(404, "No such " + Accounts.name(platform) + " account.");
        if (!(body.get("posted") instanceof Boolean on)) return Resp.err(400, "posted is true or false");
        String url = U.str(body, "url").strip();
        if (!url.isEmpty() && !url.matches("https?://\\S{3,500}")) return Resp.err(400, "url is the post's address (https://…)");
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        Posts.keepSettings(rec, platform);
        if (on) {
            rec.put("status", "posted"); rec.put("posted_at", U.stamp()); rec.put("manual", true);
            if (!url.isEmpty()) rec.put("permalink", url);
        }
        StoreSaves.savePublish(reel, platform, account);
        return Resp.ok(Model.reelOut(reel));
    }
    /** What a scene's copy leaves out: its own video and what came with it (made, downloaded, cropped, trimmed), its made
     *  voice (a copy makes its own), and what the studio works out again (SFX times, camera notes). Every other field is
     *  copied, so a field added later is copied too: its template's own settings, cast (each one's place and size),
     *  layers, morphs, variants, SFX, elements, background, voice pick, words, watermark choice. */
    static final List<String> NOT_COPIED = List.of("id", "status", "original", "error", "source_name", "source_site", "rendered", "rendering",
            "duration", "width", "height", "edit", "crop", "voice", "voice_remake", "voice_missing", "sfx_times", "voice_times", "camera_note", "waiting_since", "_v", "_at");
    public static Map<String, Object> duplicate(Map<String, Object> clip) {
        @SuppressWarnings("unchecked") Map<String, Object> copy = (Map<String, Object>) Json.parse(Json.write(clip));
        NOT_COPIED.forEach(copy::remove);
        Map<String, Object> out = Scenes.newClip(U.str(copy, "prompt"));
        copy.forEach((k, v) -> { if (!out.containsKey(k) || k.equals("prompt")) out.put(k, v); });
        String n = U.str(clip, "name");
        out.put("name", n.isBlank() ? "" : U.head(n + " (copy)", Scenes.MAX_NAME));
        return out;
    }
    public static void markManual(Map<String, Object> clip, String name) {
        clip.put("source_name", name);
        clip.put("source_site", "");
        clip.put("source_url", "");
        clip.put("source_page", "");
        clip.put("source_manual", true);
    }
}
