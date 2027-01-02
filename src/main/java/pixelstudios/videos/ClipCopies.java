package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.Accounts;
import pixelstudios.scenes.Scenes;
import pixelstudios.http.Response;
import pixelstudios.http.Request;
import pixelstudios.connections.Posts;
import java.util.Map;
import java.util.List;

/** Duplicating a scene, and marking where a clip came from. */
public final class ClipCopies {
    private ClipCopies() {}

    /** Marked by hand: {posted: true, url?} (it was posted another way) or {posted: false} (it isn't up). Needs no add-on;
     *  uploading, scheduling and the rest of publishing are the publishing add-on's routes. */
    public static Response mark(Request q, Map<String, Object> reel, String platform, String account) {
        Map<String, Object> body = q.body();
        if (Accounts.get(platform, account) == null) return Response.err(404, "No such " + Accounts.name(platform) + " account.");
        if (!(body.get(VideoKeys.POSTED) instanceof Boolean on)) return Response.err(400, "posted is true or false");
        String url = Util.str(body, Keys.URL).strip();
        if (!url.isEmpty() && !url.matches("https?://\\S{3,500}")) return Response.err(400, "url is the post's address (https://…)");
        Map<String, Object> rec = Posts.rec(reel, platform, account);
        Posts.keepSettings(rec, platform);
        if (on) {
            rec.put(Keys.STATUS, "posted"); rec.put(Keys.POSTED_AT, Util.stamp()); rec.put(VideoKeys.MANUAL, true);
            if (!url.isEmpty()) rec.put(Keys.PERMALINK, url);
        }
        StoreSaves.savePublish(reel, platform, account);
        return Response.ok(Model.reelOut(reel));
    }
    /** What a scene's copy leaves out: its own video and what came with it (made, downloaded, cropped, trimmed), its made
     *  voice (a copy makes its own), and what the studio works out again (SFX times, camera notes). Every other field is
     *  copied, so a field added later is copied too: its template's own settings, cast (each one's place and size),
     *  layers, morphs, variants, SFX, elements, background, voice pick, words, watermark choice. */
    static final List<String> NOT_COPIED = List.of("id", "status", "original", "error", "source_name", "source_site", "rendered", "rendering",
            "duration", "width", "height", "edit", "crop", "voice", "voice_remake", "voice_missing", "sfx_times", "voice_times", "camera_note", "beats", "waiting_since", "_v", "_at");
    public static Map<String, Object> duplicate(Map<String, Object> clip) {
        @SuppressWarnings("unchecked") Map<String, Object> copy = (Map<String, Object>) Json.parse(Json.write(clip));
        NOT_COPIED.forEach(copy::remove);
        if (copy.get(Keys.NARRATION_KEPT) instanceof Map<?, ?> kept) kept.keySet().removeAll(List.of(Keys.VOICE, Keys.VOICE_REMAKE));   // (its words wait with it; its voice is the other scene's)
        Map<String, Object> out = Scenes.newClip(Util.str(copy, Keys.PROMPT));
        copy.forEach((k, v) -> { if (!out.containsKey(k) || k.equals("prompt")) out.put(k, v); });
        String n = Util.str(clip, Keys.NAME);
        out.put(Keys.NAME, n.isBlank() ? "" : Util.head(n + " (copy)", Scenes.MAX_NAME));
        return out;
    }
    public static void markManual(Map<String, Object> clip, String name) {
        clip.put(Keys.SOURCE_NAME, name);
        clip.put(Keys.SOURCE_SITE, "");
        clip.put(Keys.SOURCE_URL, "");
        clip.put(Keys.SOURCE_PAGE, "");
        clip.put(Keys.SOURCE_MANUAL, true);
    }
}
