package reelstudio;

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

    public static final Map<String, int[]> SIZES = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080});
    public static final List<String> UPLOADING = List.of("queued", "creating container", "uploading video",
            "instagram is processing", "publishing", "starting upload");
    public static final Map<String, List<String>> PUBLISH_FIELDS = Map.of(
            "instagram", List.of("caption"),
            "youtube", List.of("title", "description", "tags", "privacy", "category", "made_for_kids", "synthetic"));

    public static Map<String, Object> project(Map<String, Object> reel) {
        return Store.PROJECTS.getOrDefault(U.str(reel, "project"), new LinkedHashMap<>());
    }

    public static String projectFormat(Map<String, Object> project) {
        String f = U.str(project, "format");
        return SIZES.containsKey(f) ? f : "vertical";
    }

    public static String fullPrompt(Map<String, Object> project, String prompt) {
        List<String> parts = new ArrayList<>();
        for (String p : new String[]{U.str(project, "prompt_prefix"), prompt, U.str(project, "prompt_suffix")}) {
            String t = p.strip().replaceAll("^,+|,+$", "").strip();
            if (!t.isEmpty()) parts.add(t);
        }
        return String.join(", ", parts);
    }

    public static Map<String, Object> clipOut(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> out = new LinkedHashMap<>(clip);
        out.put("full_prompt", fullPrompt(project(reel), U.str(clip, "prompt")));
        out.put("file", U.truthy(clip, "cropped") ? "user-data/" + U.str(clip, "cropped") : "");
        out.put("original_file", U.truthy(clip, "original") ? "user-data/" + U.str(clip, "original") : "");
        return out;
    }

    /** Where the video itself is: script, in progress (clips being made / not built), ready (built and current). */
    public static String phase(Map<String, Object> reel) {
        if (U.str(reel, "stage").equals("script")) return "script";
        if (U.truthy(reel, "final") && !U.truthy(reel, "final_stale")) return "ready";
        return "in progress";
    }

    public static String fill(String template, Map<String, Object> reel) {
        return (template == null ? "" : template).replace("{title}", U.str(reel, "title")).replace("{script}", U.str(reel, "script").strip());
    }

    /** YouTube forbids &lt; and &gt;; titles are at most 100 characters, descriptions 5000 bytes. */
    public static String ytClean(String text, int limitChars, int limitBytes) {
        String t = (text == null ? "" : text).replaceAll("[<>]", "");
        if (limitChars > 0 && t.codePointCount(0, t.length()) > limitChars) t = t.substring(0, t.offsetByCodePoints(0, limitChars));
        if (limitBytes > 0) while (t.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > limitBytes) t = t.substring(0, t.length() - 1);
        return t;
    }

    /** Comma-separated tags, kept within YouTube's 500-character total (a tag with spaces counts 2 extra). */
    public static List<Object> ytTags(String text) {
        List<Object> out = new ArrayList<>();
        int total = 0;
        for (String raw : (text == null ? "" : text).replaceAll("[<>]", "").split(",")) {
            String t = raw.strip();
            if (t.isEmpty()) continue;
            int cost = t.length() + (t.contains(" ") ? 2 : 0) + (out.isEmpty() ? 0 : 1);
            if (total + cost > 500) break;
            out.add(t);
            total += cost;
        }
        return out;
    }

    /** The text that will be sent: the video's own edits, else the project's templates. */
    public static Map<String, Object> publishDetails(Map<String, Object> reel, String platform) {
        Map<String, Object> project = project(reel);
        Map<String, Object> rec = U.map(U.map(reel.get("publish")).get(platform));
        if (platform.equals("instagram")) {
            return U.obj("caption", rec.get("caption") != null ? U.str(rec, "caption")
                    : fill(project.containsKey("caption_template") ? U.str(project, "caption_template") : "{title}", reel));
        }
        String titleSrc = rec.get("title") != null ? U.str(rec, "title")
                : fill(U.truthy(project, "yt_title_template") ? U.str(project, "yt_title_template") : "{title}", reel);
        String title = ytClean(titleSrc, 100, 0);
        if (title.isEmpty()) title = ytClean(U.str(reel, "title"), 100, 0);
        String desc = ytClean(rec.get("description") != null ? U.str(rec, "description")
                : fill(U.str(project, "yt_description_template"), reel), 0, 5000);
        String privacy = U.truthy(rec, "privacy") ? U.str(rec, "privacy") : U.truthy(project, "yt_privacy") ? U.str(project, "yt_privacy") : "public";
        String category = U.truthy(rec, "category") ? U.str(rec, "category") : U.truthy(project, "yt_category") ? U.str(project, "yt_category") : "22";
        boolean kids = rec.containsKey("made_for_kids") ? U.truthy(rec, "made_for_kids") : U.truthy(project, "yt_made_for_kids");
        boolean synthetic = rec.containsKey("synthetic") ? U.truthy(rec, "synthetic")
                : !project.containsKey("yt_synthetic") || U.truthy(project, "yt_synthetic");
        return U.obj("title", title, "description", desc,
                "tags", rec.get("tags") != null ? U.str(rec, "tags") : U.str(project, "yt_tags"),
                "privacy", privacy, "category", category, "made_for_kids", kids, "synthetic", synthetic);
    }

    /** YouTube files a square/vertical video of up to 3 minutes as a Short; anything else is a normal video. */
    public static String youtubeKind(Map<String, Object> reel) {
        String fmt = U.truthy(reel, "final_format") ? U.str(reel, "final_format") : "vertical";
        return fmt.equals("vertical") && U.num(reel, "final_duration") <= 180 ? "short" : "video";
    }

    /** Why this built video can't go to this platform, or "". */
    public static String unsuitable(Map<String, Object> reel, String platform) {
        if (!U.truthy(reel, "final")) return "";
        double d = U.num(reel, "final_duration");
        long size = 0;
        try {
            Path f = Config.UD.resolve(U.str(reel, "final"));
            if (Files.exists(f)) size = Files.size(f);
        } catch (IOException ignored) { /* treat as 0 */ }
        if (platform.equals("instagram")) {
            if (U.str(reel, "final_format").equals("landscape")) return "Landscape (16:9) videos aren't suited to Reels. Use YouTube for this one.";
            if (d < 3 || d > 900) return "Instagram Reels must be 3 seconds to 15 minutes long; this one is " + num(d) + " s.";
            if (size > 300L * 1024 * 1024) return "Instagram Reels must be 300 MB or smaller.";
        }
        return "";
    }

    static String num(double d) { return d == Math.rint(d) ? String.valueOf((long) d) + ".0" : String.valueOf(d); }

    public static boolean isUploading(String status) { return UPLOADING.contains(status) || status.startsWith("uploading"); }

    /** not ready, ready, not suitable, uploading, failed, posted. */
    public static String platformState(Map<String, Object> reel, String platform) {
        Map<String, Object> rec = U.map(U.map(reel.get("publish")).get(platform));
        String st = U.str(rec, "status");
        if (st.equals("posted")) return "posted";
        if (isUploading(st)) return "uploading";
        if (!phase(reel).equals("ready")) return st.equals("error") ? "failed" : "not ready";
        if (!unsuitable(reel, platform).isEmpty()) return "not suitable";
        return st.equals("error") ? "failed" : "ready";
    }

    public static Map<String, Object> reelOut(Map<String, Object> reel) {
        Map<String, Object> out = new LinkedHashMap<>();
        reel.forEach((k, v) -> { if (!k.equals("clips") && !k.equals("publish")) out.put(k, v); });
        out.put("phase", phase(reel));
        out.put("project_id", reel.get("project"));
        out.put("format", projectFormat(project(reel)));
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) clips.add(clipOut(reel, c));
        out.put("clips", clips);
        out.put("final_file", U.truthy(reel, "final") ? "user-data/" + U.str(reel, "final") : "");
        out.put("downloads_folder", Store.udRel(Store.downloadsDir(reel)));
        Map<String, Object> pub = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            Map<String, Object> rec = new LinkedHashMap<>(U.map(U.map(reel.get("publish")).get(p)));
            rec.put("state", platformState(reel, p));
            rec.put("why_not", unsuitable(reel, p));
            rec.put("details", publishDetails(reel, p));
            if (p.equals("youtube")) rec.put("kind", youtubeKind(reel));
            pub.put(p, rec);
        }
        out.put("publish", pub);
        return out;
    }

    public static Map<String, Object> findClip(Map<String, Object> reel, String cid) {
        for (Map<String, Object> c : U.maps(reel.get("clips"))) if (U.str(c, "id").equals(cid)) return c;
        return null;
    }
}
