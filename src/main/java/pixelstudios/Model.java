package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rules about projects, videos and clips that don't touch the network: phases, platform states, what will be sent. */
public final class Model {
    private Model() {}

    public static final Map<String, int[]> SIZES = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080},
            "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350}, "pin", new int[]{1080, 1620}, "classic", new int[]{1440, 1080});
    /** A project's own shape (what is posted) is one of these; extra crop versions may use any of SIZES. */
    public static final List<String> MAIN_FORMATS = List.of("vertical", "landscape");
    public static final Map<String, String> SHAPE_NAMES = Map.of("vertical", "Vertical 9:16", "landscape", "Landscape 16:9",
            "square", "Square 1:1", "portrait", "Portrait 4:5", "pin", "Tall 2:3", "classic", "Classic 4:3");
    /** The project's extra crop versions: [{id, name, shape, lock, top, bottom, left, right}]. */
    /** The pixel size a version is made at: its own width x height for a custom size, else its shape's. */
    public static int[] sizeOf(Map<String, Object> v) {
        if (U.str(v, "shape").equals("custom")) return new int[]{(int) U.num(v, "width"), (int) U.num(v, "height")};
        return SIZES.getOrDefault(U.str(v, "shape"), SIZES.get("vertical"));
    }
    /** Why a custom size can't be made, or null: whole even numbers (the video encoder needs them), 64 to 4096 pixels. */
    public static String sizeError(Object w, Object h) {
        for (Object x : new Object[]{w, h}) {
            if (!(x instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue())) return "width and height must be whole numbers";
            long v = n.longValue();
            if (v < 64 || v > 4096) return "width and height must be 64 to 4096 pixels";
            if (v % 2 != 0) return "width and height must be even numbers";
        }
        return null;
    }
    public static List<Map<String, Object>> versions(Map<String, Object> project) { return U.maps(project == null ? null : project.get("crops")); }
    public static final List<String> UPLOADING = List.of("queued", "creating container", "uploading video",
            "instagram is processing", "publishing", "starting upload");

    /** A video's project, as that video sees it: the project's settings, except the ones that changed after the video was
     *  made, which it keeps as they were then (reel.frozen = {field: {v: value}}). Read only: never save what this returns. */
    public static Map<String, Object> project(Map<String, Object> reel) {
        Map<String, Object> p = Store.PROJECTS.getOrDefault(U.str(reel, "project"), new LinkedHashMap<>());
        Map<String, Object> frozen = U.map(reel == null ? null : reel.get("frozen"));
        if (frozen.isEmpty()) return p;
        Map<String, Object> out = new LinkedHashMap<>(p);
        for (Map.Entry<String, Object> e : frozen.entrySet()) {
            Object v = U.map(e.getValue()).get("v");
            if (v == null) out.remove(e.getKey()); else out.put(e.getKey(), v);
        }
        return out;
    }

    /** The project settings a video uses, which it keeps when the project's defaults change later (only new videos get
     *  the new defaults), besides each installed platform's own (its caption or title templates…). Not frozen: its name,
     *  folder, picture, story items and the accounts it may post to. */
    private static final List<String> FROZEN = List.of("site", "format", "crop", "crops", "brand", "trim", "times", "prompt_prefix", "prompt_suffix", "credit",
            "clip_length", "source_url", "audio", "caption_site", "thumb_mode", "yt_thumb", "templates",
            "language", "voice", "subtitles", "template", "music_mood", "maker", "camera");

    private static List<String> frozenKeys() {
        List<String> out = new ArrayList<>(FROZEN);
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(p.projectFields());
        return out;
    }

    /** Whether the project has any videos (a picture they may still use isn't deleted then). */
    public static boolean hasVideos(Map<String, Object> project) {
        for (Map<String, Object> r : Store.REELS.values()) if (U.str(r, "project").equals(U.str(project, "id"))) return true;
        return false;
    }

    /** The project changed from `before` to `after`: every existing video keeps the old value of each setting that
     *  changed (unless it already kept one). Call under the lock. Returns how many videos kept something. */
    public static int freezeForVideos(Map<String, Object> before, Map<String, Object> after) {
        List<String> changed = new ArrayList<>();
        for (String k : frozenKeys()) if (!Json.write(before.get(k)).equals(Json.write(after.get(k)))) changed.add(k);
        if (changed.isEmpty()) return 0;
        int n = 0;
        for (Map<String, Object> r : Store.REELS.values()) {
            if (!U.str(r, "project").equals(U.str(after, "id"))) continue;
            Map<String, Object> frozen = new LinkedHashMap<>(U.map(r.get("frozen")));
            boolean any = false;
            for (String k : changed) if (!frozen.containsKey(k)) { frozen.put(k, U.obj("v", Json.parse(Json.write(before.get(k))))); any = true; }
            if (!any) continue;
            r.put("frozen", frozen);
            StoreSaves.saveReel(r);
            StoreChanges.touchReel(r);
            n++;
        }
        return n;
    }

    public static String projectFormat(Map<String, Object> project) {
        String f = U.str(project, "format");
        return MAIN_FORMATS.contains(f) ? f : "vertical";
    }

    public static String fullPrompt(Map<String, Object> project, String prompt) {
        List<String> parts = new ArrayList<>();
        for (String p : new String[]{U.str(project, "prompt_prefix"), prompt, U.str(project, "prompt_suffix")}) {
            String t = p.strip().replaceAll("^,+|,+$", "").strip();
            if (!t.isEmpty()) parts.add(t);
        }
        return String.join(", ", parts);
    }

    /** Is this a clipping project (its site cuts long videos into shorts) rather than a generation one? */
    public static boolean isClipping(Map<String, Object> project) {
        Map<String, Object> site = Config.allSites().get(U.str(project, "site"));
        return site != null && Config.siteKind(site).equals("clipping");
    }

    /** What a clipping project copies for the site: the long video's link and the moment to cut. */
    public static String clippingPrompt(Map<String, Object> reel, Map<String, Object> project, String moment) {
        StringBuilder sb = new StringBuilder();
        String src = U.truthy(reel, "source_url") ? U.str(reel, "source_url") : U.str(project, "source_url");
        if (!src.isEmpty()) sb.append("Source video: ").append(src).append('\n');
        if (!moment.isBlank()) sb.append("Moment to cut: ").append(moment.strip()).append('\n');
        if (U.num(project, "clip_length") > 0) sb.append("Length: about ").append((long) U.num(project, "clip_length")).append(" seconds, vertical 9:16\n");
        return sb.toString().strip();
    }

    public static Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> out = new LinkedHashMap<>(clip);
        Map<String, Object> project = project(reel);
        String story = Story.promptAddition(reel, clip);   // a story's characters and places in this clip, kept consistent
        Scenes.addEffective(out, reel, clip);   // its maker and camera, or the video's / project's
        Map<String, Object> vo = U.map(clip.get("voice"));   // its voice says other words than the scene now has (made before a change)
        if (U.truthy(vo, "said")) out.put("voice_stale", !U.str(vo, "said").equals(VoiceRetime.said(clip)));
        // (2026-12-01) its voice recording or its made video is gone (Recently deleted, or the file missing): made again at Compile
        if (!vo.isEmpty()) { Map<String, Object> a = Store.AUDIO.get(U.str(vo, "audio")); if (a == null || !java.nio.file.Files.isRegularFile(Config.UD.resolve(U.str(a, "file")))) out.put("voice_missing", true); }
        if (U.truthy(clip, "original") && !java.nio.file.Files.isRegularFile(Config.UD.resolve(U.str(clip, "original")))) out.put("file_missing", true);
        String camera = U.str(out, "camera_effective").strip();
        out.put("full_prompt", isClipping(project) ? clippingPrompt(reel, project, U.str(clip, "prompt"))
                : fullPrompt(project, U.str(clip, "prompt")) + (story.isEmpty() ? "" : ". " + story) + (camera.isEmpty() ? "" : ". Camera: " + camera));
        out.put("file", U.truthy(clip, "original") ? "user-data/" + U.str(clip, "original") : "");   // the clip as downloaded; it's cropped at Build
        out.put("original_file", U.truthy(clip, "original") ? "user-data/" + U.str(clip, "original") : "");
        return out;
    }

    /** Where the video itself is: script, in progress (clips being made / not built), ready (built and current). */
    public static String phase(Map<String, Object> reel) {
        if (U.str(reel, "stage").equals("script")) return "script";
        if (U.truthy(reel, "final") && !Brand.stale(reel)) return "ready";
        return "in progress";
    }

    public static String fill(String template, Map<String, Object> reel) {
        String credit = U.truthy(reel, "credit") ? U.str(reel, "credit") : U.str(project(reel), "credit");
        return (template == null ? "" : template).replace("{title}", U.str(reel, "title")).replace("{script}", U.str(reel, "script").strip())
                .replace("{credit}", credit);
    }

    static String num(double d) { return d == Math.rint(d) ? String.valueOf((long) d) + ".0" : String.valueOf(d); }

    public static boolean isUploading(String status) { return UPLOADING.contains(status) || status.startsWith("uploading"); }

    /** The video's record for one account, without creating it ({} if none). */
    public static Map<String, Object> record(Map<String, Object> reel, String platform, String accountId) {
        return U.map(U.map(U.map(reel.get("publish")).get(platform)).get(accountId));
    }

    /** Why this built video can't go to this platform, or "" (also when its add-on isn't there to say). */
    static String unsuitable(Map<String, Object> reel, String platform) {
        AddOns.Platform p = AddOns.platform(platform);
        return p == null ? "" : p.unsuitable(reel);
    }

    /** The accounts this video's project publishes to (that still exist), in the project's order. */
    public static List<String> linked(Map<String, Object> reel, String platform) {
        List<String> out = new ArrayList<>();
        for (Object id : U.list(U.map(project(reel).get("accounts")).get(platform)))
            if (Accounts.get(platform, String.valueOf(id)) != null && !out.contains(String.valueOf(id))) out.add(String.valueOf(id));
        return out;
    }

    /** not linked, not ready, ready, not suitable, uploading, failed, posted. */
    public static String platformState(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> rec = record(reel, platform, accountId);
        String st = U.str(rec, "status");
        if (st.equals("posted")) return "posted";
        if (isUploading(st)) return "uploading";
        if (!linked(reel, platform).contains(accountId)) return "not linked";
        if (U.str(U.map(rec.get("schedule")), "mode").equals("studio")) return "scheduled";   // the studio posts it at that time
        if (!phase(reel).equals("ready")) return st.equals("error") ? "failed" : "not ready";
        if (!unsuitable(reel, platform).isEmpty()) return "not suitable";
        return st.equals("error") ? "failed" : "ready";
    }

    public static Map<String, Object> reelOut(Map<String, Object> reel) {
        Map<String, Object> out = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!k.equals("clips") && !k.equals("publish")) out.put(k, v); });
        out.put("phase", phase(reel));
        out.put("kind", isClipping(project(reel)) ? "clipping" : "generation");
        out.put("project_id", reel.get("project"));
        out.put("gen_due", Generate.dueFor(reel));   // cards to generate first (Compile does): its own, and its project's its scenes name
        Cards.decorate(reel).forEach((k, v) -> { if (k.equals("images") || k.equals("videos")) out.put(k, v); });
        out.put("format", projectFormat(project(reel)));
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) clips.add(clipOut(reel, c));
        out.put("clips", clips);
        out.put("final_file", U.truthy(reel, "final") ? "user-data/" + U.str(reel, "final") : "");
        if (Brand.stale(reel)) out.put("final_stale", true);
        if (Brand.unmarked(reel)) out.put("no_watermark", Brand.warning());   // built without the watermarks it's set to carry
        out.put("audio_effective", AudioMix.audioFor(project(reel), reel));
        out.put("captions_off", Captions.captionsOff(reel));
        Map<String, Object> bp = Progress.get(U.str(reel, "id"));   // its build: queued (and where), building (how far), done, failed, cancelled
        if (!"idle".equals(bp.get("state"))) { Map<String, Object> b = U.obj("state", bp.get("state"), "percent", bp.get("percent"), "now", bp.get("now")); if (bp.get("position") != null) b.put("position", bp.get("position")); if (bp.get("error") != null) b.put("error", bp.get("error")); if (bp.get("warning") != null && out.containsKey("no_watermark")) b.put("warning", bp.get("warning")); out.put("build", b); }
        out.put("setup", Scenes.effective(project(reel), reel));   // language, voice, subtitles, template, music mood, maker, camera   // no captions: its own choice or its project's   // its own sound, or the project's
        // the finished video in the project's other crop versions (built alongside it), and the versions not made yet
        List<Object> fv = new ArrayList<>(), missing = new ArrayList<>();
        Map<String, Object> built = U.map(reel.get("final_versions"));
        for (Map<String, Object> v : versions(project(reel))) {
            Map<String, Object> b = U.map(built.get(U.str(v, "id")));
            if (U.truthy(b, "file")) fv.add(U.obj("id", v.get("id"), "name", v.get("name"), "shape", v.get("shape"),
                    "file", "user-data/" + U.str(b, "file"), "built", b.get("built"), "duration", b.get("duration")));
            else if (U.truthy(reel, "final")) missing.add(v.get("name"));
        }
        out.put("final_versions", fv);
        out.put("versions_missing", missing);
        out.put("downloads_folder", Store.udRel(Store.downloadsDir(reel)));
        // publish.<platform>.<account id>: every linked account, plus any other account this video already has a record for
        Map<String, Object> pub = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            AddOns.Platform platform = AddOns.platform(p);
            List<String> ids = new ArrayList<>(linked(reel, p));
            for (var e : U.map(U.map(reel.get("publish")).get(p)).entrySet())   // unlinked accounts only if there's something to show
                if (!ids.contains(e.getKey()) && U.map(e.getValue()).values().stream().anyMatch(U::truthy)) ids.add(e.getKey());
            Map<String, Object> byAcc = new LinkedHashMap<>();
            for (String id : ids) {
                Map<String, Object> rec = new LinkedHashMap<>(record(reel, p, id));
                rec.put("account", id);
                rec.put("linked", linked(reel, p).contains(id));
                rec.put("state", platformState(reel, p, id));
                rec.put("why_not", unsuitable(reel, p));
                if (platform != null) rec.put("details", platform.details(reel, id));
                byAcc.put(id, rec);
            }
            pub.put(p, byAcc);
        }
        out.put("publish", pub);
        for (AddOns.Platform p : AddOns.platforms()) p.decorate(reel, out);
        return out;
    }

    /**
     * A video for lists (GET /api/outline): clips as {id, status} only, no script (has_script instead), and publish
     * records without their editable details (but what the platform shows in lists). GET /api/reels/<id> has the rest.
     */
    public static Map<String, Object> reelLight(Map<String, Object> reel) {
        Map<String, Object> out = reelOut(reel);
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : U.maps(out.get("clips"))) clips.add(U.obj("id", c.get("id"), "status", c.get("status")));
        out.put("clips", clips);
        out.put("has_script", !U.str(reel, "script").isBlank());
        out.remove("script");
        for (var byPlatform : U.map(out.get("publish")).entrySet()) {
            AddOns.Platform platform = AddOns.platform(byPlatform.getKey());
            for (Object rec : U.map(byPlatform.getValue()).values()) {
                Map<String, Object> r = U.map(rec);
                r.put("details", platform == null ? U.obj() : new LinkedHashMap<>(platform.brief(U.map(r.get("details")))));
            }
        }
        out.put("light", true);
        return out;
    }

    public static Map<String, Object> findClip(Map<String, Object> reel, String cid) {
        for (Map<String, Object> c : U.maps(reel.get("clips"))) if (U.str(c, "id").equals(cid)) return c;
        return null;
    }
}
