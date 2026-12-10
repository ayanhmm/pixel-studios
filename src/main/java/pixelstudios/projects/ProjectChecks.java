package pixelstudios.projects;

import pixelstudios.videos.Model;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks of a project's fields. */
public final class ProjectChecks {
    // ------------------------------------------------------------ projects
    private static final List<String> OWN_FIELDS = List.of("name", "topic", "description", "folder", "site", "source_url", "credit", "clip_length", "format", "prompt_prefix", "prompt_suffix",
            "color", "crop", "crops", "brand", "yt_thumb_style", "trim", "times", "audio", "caption_site", "thumb_mode", "thumb_pool", "accounts", "timing_model");
    /** A project's settings: the studio's, and each installed platform's own (a missing platform's stay as they are). */
    public static List<String> projectFields() {
        List<String> out = new ArrayList<>(OWN_FIELDS);
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(out.indexOf(p.projectFieldsAfter()) + 1, p.projectFields());
        return out;
    }
    /** A project's text settings: each text of at most MAX_PROJECT_TEXT characters (or null). */
    public static List<String> projectText() {
        List<String> out = new ArrayList<>(List.of("topic", "description", "folder", "prompt_prefix", "prompt_suffix"));
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(p.projectText());
        out.addAll(List.of("source_url", "credit"));
        return out;
    }
    public static final int MAX_PROJECT_NAME = 80, MAX_PROJECT_TEXT = 5000, MAX_TITLE = 200, MAX_SCRIPT = 100_000;

    /** A project's name and text settings, as far as they're sent: the problem, or null. */
    public static String projectError(Map<String, Object> body) {
        if (body.get("name") != null && (!(body.get("name") instanceof String s) || s.strip().length() > MAX_PROJECT_NAME)) return "Names are at most " + MAX_PROJECT_NAME + " characters";
        for (String k : projectText()) if (body.get(k) != null && (!(body.get(k) instanceof String v) || v.length() > MAX_PROJECT_TEXT)) return k + " must be text (at most 5,000 characters)";
        return null;
    }

    /** A video's title (1 to 200 characters; a new one's may be left blank: "Untitled reel") and script (at most 100,000), as far as they're sent: the problem, or null. */
    public static String reelTextError(Map<String, Object> body, boolean isNew) {
        if (body.containsKey("title") && !(isNew && (body.get("title") == null || "".equals(U.str(body, "title").strip())))
                && (!(body.get("title") instanceof String t) || t.isBlank() || t.length() > MAX_TITLE)) return "The title must be text of 1 to 200 characters";
        if (body.get("script") != null && !(body.get("script") instanceof String)) return "The script must be text";
        if (U.str(body, "script").length() > MAX_SCRIPT) return "The script is over 100,000 characters";
        return null;
    }



    /** Folder names in menu order: the saved list (empty folders too), then any other folder a project names, A to Z. */
    public static List<Object> folders() {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(Store.LAYOUT.get("folders"))) { String f = String.valueOf(o).trim(); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        List<String> more = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) { String f = U.str(p, "folder").trim(); if (!f.isEmpty() && !out.contains(f) && !more.contains(f)) more.add(f); }
        more.sort(String.CASE_INSENSITIVE_ORDER);
        out.addAll(more);
        return out;
    }

    /** Its extra crop versions (at most 4), each made from every clip alongside the main one: each checked and put in
     *  its saved form {id, name, shape, preset, lock, top, bottom, left, right, width?, height?}. The 400 message, or null. */
    public static String cleanProjectCrops(Map<String, Object> body) {
        if (!body.containsKey("crops")) return null;
        List<Object> vs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Object o : U.list(body.get("crops"))) {
            Map<String, Object> v = U.map(o);
            String shape = U.str(v, "shape");
            boolean custom = shape.equals("custom");
            if (custom) {
                String bad = Model.sizeError(v.get("width"), v.get("height"));
                if (bad != null) return "Custom size: " + bad + ".";
            }
            if (!custom && !Model.SIZES.containsKey(shape)) return "A crop version's shape must be one of " + String.join(", ", new java.util.TreeSet<>(Model.SIZES.keySet())) + ".";
            String preset = U.str(v, "preset");   // which platform it's for ("ig-post-square"…): only a label for the page
            if (!preset.matches("[a-z0-9-]{0,40}")) return "Bad preset.";
            String name = U.str(v, "name").trim();
            if (name.isEmpty()) name = custom ? (long) U.num(v, "width") + "×" + (long) U.num(v, "height") : Model.SHAPE_NAMES.get(shape);
            if (name.length() > 40) return "Crop version names are at most 40 characters.";
            String bad = Model.cropError(v);
            if (bad != null) return name + ": " + bad;
            String id = U.str(v, "id");
            if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("v");
            ids.add(id);
            Map<String, Object> out = U.obj("id", id, "name", name, "shape", shape, "preset", preset, "lock", U.truthy(v, "lock"),
                    "top", U.num(v, "top"), "bottom", U.num(v, "bottom"), "left", U.num(v, "left"), "right", U.num(v, "right"));
            if (custom) { out.put("width", (long) U.num(v, "width")); out.put("height", (long) U.num(v, "height")); }
            vs.add(out);
        }
        if (vs.size() > 4) return "At most 4 extra crop versions.";
        body.put("crops", vs);
        return null;
    }
}
