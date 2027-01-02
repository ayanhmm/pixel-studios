package pixelstudios.videos;

import pixelstudios.scenes.script.SceneScript;
import pixelstudios.util.Keys;
import pixelstudios.templates.CameraMoves;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Accounts;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.voices.VoiceRetime;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import pixelstudios.lipsync.MouthCache;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rules about projects, videos and clips that don't touch the network: phases, platform states, what will be sent. */
public final class Model {
    private Model() {}

    public static final Map<String, int[]> SIZES = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080},
            "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350}, "pin", new int[]{1080, 1620}, "classic", new int[]{1440, 1080});
    public static final Map<String, String> SHAPE_NAMES = Map.of("vertical", "Vertical 9:16", "landscape", "Landscape 16:9",
            "square", "Square 1:1", "portrait", "Portrait 4:5", "pin", "Tall 2:3", "classic", "Classic 4:3");
    /* The project's extra crop versions: [{id, name, shape, lock, top, bottom, left, right}]. */
    /** The pixel size a version is made at: its own width x height for a custom size, else its shape's. */
    public static int[] sizeOf(Map<String, Object> v) {
        if (Util.str(v, Keys.SHAPE).equals("custom")) return new int[]{(int) Util.num(v, Keys.WIDTH), (int) Util.num(v, Keys.HEIGHT)};
        return SIZES.getOrDefault(Util.str(v, Keys.SHAPE), SIZES.get(VideoKeys.VERTICAL));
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
    public static List<Map<String, Object>> versions(Map<String, Object> project) { return Util.maps(project == null ? null : project.get(Keys.CROPS)); }


    /** The project settings a video uses, which it keeps when the project's defaults change later (only new videos get
     *  the new defaults), besides each installed platform's own (its caption or title templates…). Not frozen: its name,
     *  folder, picture, story items and the accounts it may post to. */
    private static final List<String> FROZEN = List.of("site", "format", "crop", "crops", "brand", "trim", "times", "prompt_prefix", "prompt_suffix", "credit",
            "clip_length", "source_url", "audio", "caption_site", "thumb_mode", "yt_thumb", "templates",
            "language", "voice", "subtitles", "template", "music_mood", "maker", "camera",
            "video_style", "video_style_settings");   // (2026-12-27) a project's new style reaches only new videos, so old ones look as they did

    private static List<String> frozenKeys() {
        List<String> out = new ArrayList<>(FROZEN);
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(p.projectFields());
        return out;
    }

    /** Whether the project has any videos (a picture they may still use isn't deleted then). */
    public static boolean hasVideos(Map<String, Object> project) {
        for (Map<String, Object> r : Store.REELS.values()) if (Util.str(r, Keys.PROJECT).equals(Util.str(project, Keys.ID))) return true;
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
            if (!Util.str(r, Keys.PROJECT).equals(Util.str(after, Keys.ID))) continue;
            Map<String, Object> frozen = new LinkedHashMap<>(Util.map(r.get(Keys.FROZEN)));
            boolean any = false;
            for (String k : changed) if (!frozen.containsKey(k)) { frozen.put(k, Util.obj(Keys.V, Json.parse(Json.write(before.get(k))))); any = true; }
            if (!any) continue;
            r.put(Keys.FROZEN, frozen);
            StoreSaves.saveReel(r);
            StoreChanges.touchReel(r);
            n++;
        }
        return n;
    }


    public static String fullPrompt(Map<String, Object> project, String prompt) {
        List<String> parts = new ArrayList<>();
        for (String p : new String[]{Util.str(project, VideoKeys.PROMPT_PREFIX), prompt, Util.str(project, Keys.PROMPT_SUFFIX)}) {
            String t = p.strip().replaceAll("^,+|,+$", "").strip();
            if (!t.isEmpty()) parts.add(t);
        }
        return String.join(", ", parts);
    }

    /** Is this a clipping project (its site cuts long videos into shorts) rather than a generation one? */
    public static boolean isClipping(Map<String, Object> project) {
        Map<String, Object> site = SiteData.allSites().get(Util.str(project, Keys.SITE));
        return site != null && Config.siteKind(site).equals("clipping");
    }

    /** What a clipping project copies for the site: the long video's link and the moment to cut. */
    public static String clippingPrompt(Map<String, Object> reel, Map<String, Object> project, String moment) {
        StringBuilder sb = new StringBuilder();
        String src = Util.truthy(reel, Keys.SOURCE_URL) ? Util.str(reel, Keys.SOURCE_URL) : Util.str(project, Keys.SOURCE_URL);
        if (!src.isEmpty()) sb.append("Source video: ").append(src).append('\n');
        if (!moment.isBlank()) sb.append("Moment to cut: ").append(moment.strip()).append('\n');
        if (Util.num(project, Keys.CLIP_LENGTH) > 0) sb.append("Length: about ").append((long) Util.num(project, Keys.CLIP_LENGTH)).append(" seconds, vertical 9:16\n");
        return sb.toString().strip();
    }

    public static Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> out = new LinkedHashMap<>(clip);
        Map<String, Object> project = Records.project(reel);
        String story = Story.promptAddition(reel, clip);   // a story's characters and places in this clip, kept consistent
        Scenes.addEffective(out, reel, clip);   // its maker and camera, or the video's / project's
        Map<String, Object> vo = Util.map(clip.get(Keys.VOICE));   // its voice says other words than the scene now has (made before a change)
        if (Util.truthy(vo, Keys.SAID)) out.put(VideoKeys.VOICE_STALE, !Util.str(vo, Keys.SAID).equals(VoiceRetime.said(clip)));
        // (2026-12-01) its voice recording or its made video is gone (Recently deleted, or the file missing): made again at Compile
        if (!vo.isEmpty()) { Map<String, Object> a = Store.AUDIO.get(Util.str(vo, Keys.AUDIO)); if (a == null || !java.nio.file.Files.isRegularFile(Config.ud().resolve(Util.str(a, Keys.FILE)))) out.put(VideoKeys.VOICE_MISSING, true); }
        if (Util.truthy(clip, Keys.ORIGINAL) && !java.nio.file.Files.isRegularFile(Config.ud().resolve(Util.str(clip, Keys.ORIGINAL)))) out.put(VideoKeys.FILE_MISSING, true);
        if (!vo.isEmpty()) lipSync(out, vo);
        String camera = CameraMoves.prompt(clip, Records.effective(project, reel), Util.str(out, Keys.CAMERA_EFFECTIVE));
        out.put(VideoKeys.FULL_PROMPT, isClipping(project) ? clippingPrompt(reel, project, Util.str(clip, Keys.PROMPT))
                : fullPrompt(project, Util.str(clip, Keys.PROMPT)) + (story.isEmpty() ? "" : ". " + story) + (camera.isEmpty() ? "" : ". Camera: " + camera));
        out.put(Keys.FILE, Util.truthy(clip, Keys.ORIGINAL) ? "user-data/" + Util.str(clip, Keys.ORIGINAL) : "");   // the clip as downloaded; it's cropped at Build
        out.put(VideoKeys.ORIGINAL_FILE, Util.truthy(clip, Keys.ORIGINAL) ? "user-data/" + Util.str(clip, Keys.ORIGINAL) : "");
        if (out.remove(SceneBeats.KEY) != null) out.put("beats_fresh", SceneBeats.fresh(reel, clip) != null);   // (2027-01-02) measured as it is now: the page needn't send them again
        return out;
    }

    /** (2026-12-11, owner) Lip sync: each timed word of the scene's voice, and of its voice pieces, gets its mouth shapes
     *  (under "mouth"), worked out once and kept beside the voice's audio. Only the copy sent out has them. */
    private static void lipSync(Map<String, Object> out, Map<String, Object> vo) {
        String lang = Util.truthy(vo, Keys.LANGUAGE) ? Util.str(vo, Keys.LANGUAGE) : "hinglish";
        if (Util.truthy(vo, Keys.FILE) && !Util.maps(vo.get(Keys.WORDS)).isEmpty()) {
            Map<String, Object> v = new LinkedHashMap<>(vo);
            v.put(Keys.WORDS, MouthCache.words(Config.ud().resolve(Util.str(vo, Keys.FILE)), Util.maps(vo.get(Keys.WORDS)), lang));
            out.put(Keys.VOICE, v);
        }
        List<Object> more = new ArrayList<>();
        boolean any = false;
        for (Map<String, Object> p : Util.maps(out.get(Keys.VOICE_MORE))) {
            Map<String, Object> a = Store.AUDIO.get(Util.str(p, Keys.AUDIO));
            if (a == null || !Util.truthy(a, Keys.FILE) || Util.maps(p.get(Keys.WORDS)).isEmpty()) { more.add(p); continue; }
            Map<String, Object> q = new LinkedHashMap<>(p);
            q.put(Keys.WORDS, MouthCache.words(Config.ud().resolve(Util.str(a, Keys.FILE)), Util.maps(p.get(Keys.WORDS)), lang));
            more.add(q);
            any = true;
        }
        if (any) out.put(Keys.VOICE_MORE, more);
    }

    /** Where the video itself is: script, in progress (clips being made / not built), ready (built and current). */
    public static String phase(Map<String, Object> reel) {
        if (Util.str(reel, Keys.STAGE).equals("script")) return "script";
        if (Util.truthy(reel, Keys.FINAL) && !Brand.stale(reel)) return "ready";
        return "in progress";
    }

    public static String fill(String template, Map<String, Object> reel) {
        String credit = Util.truthy(reel, Keys.CREDIT) ? Util.str(reel, Keys.CREDIT) : Util.str(Records.project(reel), Keys.CREDIT);
        return (template == null ? "" : template).replace("{title}", Util.str(reel, Keys.TITLE)).replace("{script}", SceneScript.now(reel).strip())
                .replace("{credit}", credit);
    }

    public static String num(double d) { return d == Math.rint(d) ? String.valueOf((long) d) + ".0" : String.valueOf(d); }


    /** The video's record for one account, without creating it ({} if none). */
    public static Map<String, Object> record(Map<String, Object> reel, String platform, String accountId) {
        return Util.map(Util.map(Util.map(reel.get(Keys.PUBLISH)).get(platform)).get(accountId));
    }

    /** Why this built video can't go to this platform, or "" (also when its add-on isn't there to say). */
    static String unsuitable(Map<String, Object> reel, String platform) {
        AddOns.Platform p = AddOns.platform(platform);
        return p == null ? "" : p.unsuitable(reel);
    }

    /** The accounts this video's project publishes to (that still exist), in the project's order. */
    public static List<String> linked(Map<String, Object> reel, String platform) {
        List<String> out = new ArrayList<>();
        for (Object id : Util.list(Util.map(Records.project(reel).get(Keys.ACCOUNTS)).get(platform)))
            if (Accounts.get(platform, String.valueOf(id)) != null && !out.contains(String.valueOf(id))) out.add(String.valueOf(id));
        return out;
    }

    /** not linked, not ready, ready, not suitable, uploading, failed, posted. */
    public static String platformState(Map<String, Object> reel, String platform, String accountId) {
        Map<String, Object> rec = record(reel, platform, accountId);
        String st = Util.str(rec, Keys.STATUS);
        if (st.equals("posted")) return "posted";
        if (Records.isUploading(st)) return "uploading";
        if (!linked(reel, platform).contains(accountId)) return "not linked";
        if (Util.str(Util.map(rec.get(Keys.SCHEDULE)), Keys.MODE).equals("studio")) return "scheduled";   // the studio posts it at that time
        if (!phase(reel).equals("ready")) return st.equals("error") ? "failed" : "not ready";
        if (!unsuitable(reel, platform).isEmpty()) return "not suitable";
        return st.equals("error") ? "failed" : "ready";
    }

    public static Map<String, Object> reelOut(Map<String, Object> reel) { return reelOut(reel, true); }

    /** (2026-12-28) clipsInFull false: each clip as {id, status} only, without working out the rest (a list's form: reelLight). */
    private static Map<String, Object> reelOut(Map<String, Object> reel, boolean clipsInFull) {
        Map<String, Object> out = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!k.equals("clips") && !k.equals("publish")) out.put(k, v); });
        if (clipsInFull) { String s = SceneScript.shown(reel); out.put(Keys.SCRIPT, s); out.put(VideoKeys.SCRIPT_SCENES, SceneScript.headings(reel, s)); }   // (2026-12-31) always what its scenes say
        out.put(Keys.PHASE, phase(reel));
        out.put(Keys.KIND, isClipping(Records.project(reel)) ? "clipping" : "generation");
        out.put(Keys.PROJECT_ID, reel.get(Keys.PROJECT));
        out.put(Keys.GEN_DUE, Generate.dueFor(reel));   // cards to generate first (Compile does): its own, and its project's its scenes name
        Cards.decorate(reel).forEach((k, v) -> { if (k.equals("images") || k.equals("videos")) out.put(k, v); });
        out.put(Keys.FORMAT, Records.projectFormat(Records.project(reel)));
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) clips.add(clipsInFull ? clipOut(reel, c) : Util.obj(Keys.ID, c.get(Keys.ID), Keys.STATUS, c.get(Keys.STATUS)));
        out.put(Keys.CLIPS, clips);
        out.put(VideoKeys.FINAL_FILE, Util.truthy(reel, Keys.FINAL) ? "user-data/" + Util.str(reel, Keys.FINAL) : "");
        if (Brand.stale(reel) || SceneMusic.outOfDate(reel)) out.put(Keys.FINAL_STALE, true);
        out.put(VideoKeys.MUSIC_FROM, SceneMusic.other(reel));   // (2026-12-28) music of its own keeps its scenes' Audio cards silent
        if (Brand.unmarked(reel)) out.put(VideoKeys.NO_WATERMARK, Brand.warning());   // built without the watermarks it's set to carry
        out.put(VideoKeys.AUDIO_EFFECTIVE, AudioMix.audioFor(Records.project(reel), reel));
        out.put(VideoKeys.CAPTIONS_OFF, Captions.captionsOff(reel));
        Map<String, Object> bp = Progress.get(Util.str(reel, Keys.ID));   // its build: queued (and where), building (how far), done, failed, cancelled
        if (!"idle".equals(bp.get(Keys.STATE))) { Map<String, Object> b = Util.obj(Keys.STATE, bp.get(Keys.STATE), Keys.PERCENT, bp.get(Keys.PERCENT), Keys.NOW, bp.get(Keys.NOW)); if (bp.get(Keys.POSITION) != null) b.put(Keys.POSITION, bp.get(Keys.POSITION)); if (bp.get(Keys.ERROR) != null) b.put(Keys.ERROR, bp.get(Keys.ERROR)); if (bp.get(Keys.WARNING) != null && out.containsKey(VideoKeys.NO_WATERMARK)) b.put(Keys.WARNING, bp.get(Keys.WARNING)); out.put(VideoKeys.BUILD, b); }
        out.put(Keys.SETUP, Records.effective(Records.project(reel), reel));   // language, voice, subtitles, template, music mood, maker, camera   // no captions: its own choice or its project's   // its own sound, or the project's
        // the finished video in the project's other crop versions (built alongside it), and the versions not made yet
        List<Object> fv = new ArrayList<>(), missing = new ArrayList<>();
        Map<String, Object> built = Util.map(reel.get(VideoKeys.FINAL_VERSIONS));
        for (Map<String, Object> v : versions(Records.project(reel))) {
            Map<String, Object> b = Util.map(built.get(Util.str(v, Keys.ID)));
            if (Util.truthy(b, Keys.FILE)) fv.add(Util.obj(Keys.ID, v.get(Keys.ID), Keys.NAME, v.get(Keys.NAME), Keys.SHAPE, v.get(Keys.SHAPE),
                    Keys.FILE, "user-data/" + Util.str(b, Keys.FILE), Keys.BUILT, b.get(Keys.BUILT), Keys.DURATION, b.get(Keys.DURATION)));
            else if (Util.truthy(reel, Keys.FINAL)) missing.add(v.get(Keys.NAME));
        }
        out.put(VideoKeys.FINAL_VERSIONS, fv);
        out.put(VideoKeys.VERSIONS_MISSING, missing);
        out.put(VideoKeys.DOWNLOADS_FOLDER, UserData.relative(VideoDao.downloads(reel)));
        // publish.<platform>.<account id>: every linked account, plus any other account this video already has a record for
        Map<String, Object> pub = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            AddOns.Platform platform = AddOns.platform(p);
            List<String> ids = new ArrayList<>(linked(reel, p));
            for (var e : Util.map(Util.map(reel.get(Keys.PUBLISH)).get(p)).entrySet())   // unlinked accounts only if there's something to show
                if (!ids.contains(e.getKey()) && Util.map(e.getValue()).values().stream().anyMatch(Util::truthy)) ids.add(e.getKey());
            Map<String, Object> byAcc = new LinkedHashMap<>();
            for (String id : ids) {
                Map<String, Object> rec = new LinkedHashMap<>(record(reel, p, id));
                rec.put(Keys.ACCOUNT, id);
                rec.put(VideoKeys.LINKED, linked(reel, p).contains(id));
                rec.put(Keys.STATE, platformState(reel, p, id));
                rec.put(VideoKeys.WHY_NOT, unsuitable(reel, p));
                if (platform != null) rec.put(Keys.DETAILS, platform.details(reel, id));
                byAcc.put(id, rec);
            }
            pub.put(p, byAcc);
        }
        out.put(Keys.PUBLISH, pub);
        for (AddOns.Platform p : AddOns.platforms()) p.decorate(reel, out);
        return out;
    }

    /**
     * A video for lists (GET /api/outline): clips as {id, status} only, no script (has_script instead), and publish
     * records without their editable details (but what the platform shows in lists). GET /api/reels/<id> has the rest.
     */
    public static Map<String, Object> reelLight(Map<String, Object> reel) {
        Map<String, Object> out = reelOut(reel, false);   // (2026-12-28) its clips are never worked out in full only to be cut down
        out.put(VideoKeys.HAS_SCRIPT, !Util.str(reel, Keys.SCRIPT).isBlank() || Util.maps(reel.get(Keys.CLIPS)).stream().anyMatch(c -> Util.truthy(c, Keys.NARRATION) || Util.truthy(c, Keys.PROMPT)));
        out.remove(Keys.SCRIPT);
        for (var byPlatform : Util.map(out.get(Keys.PUBLISH)).entrySet()) {
            AddOns.Platform platform = AddOns.platform(byPlatform.getKey());
            for (Object rec : Util.map(byPlatform.getValue()).values()) {
                Map<String, Object> r = Util.map(rec);
                r.put(Keys.DETAILS, platform == null ? Util.obj() : new LinkedHashMap<>(platform.brief(Util.map(r.get(Keys.DETAILS)))));
            }
        }
        out.put(Keys.LIGHT, true);
        return out;
    }


    /** Why a crop {top, bottom, left, right} (percent cut from each edge) can't be used, or null. */
    public static String cropError(Map<String, Object> c) {
        for (String k : List.of("top", "bottom", "left", "right")) {
            Object x = c.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
            if (Util.num(c, k) < 0 || Util.num(c, k) > 90) return k + " must be 0 to 90 %";
        }
        if (Util.num(c, Keys.TOP) + Util.num(c, Keys.BOTTOM) > 90 || Util.num(c, Keys.LEFT) + Util.num(c, Keys.RIGHT) > 90) return "at least 10% of the picture must stay";
        return null;
    }
}
