package pixelstudios.projects.validation;

import pixelstudios.util.Keys;
import pixelstudios.videos.Model;
import pixelstudios.addons.AddOns;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks of a project's fields. */
public final class ProjectValidator {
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
        if (body.get(Keys.NAME) != null && (!(body.get(Keys.NAME) instanceof String s) || s.strip().length() > MAX_PROJECT_NAME)) return "Names are at most " + MAX_PROJECT_NAME + " characters";
        for (String k : projectText()) if (body.get(k) != null && (!(body.get(k) instanceof String v) || v.length() > MAX_PROJECT_TEXT)) return k + " must be text (at most 5,000 characters)";
        return null;
    }

    /** A video's title (1 to 200 characters; a new one's may be left blank: "Untitled reel") and script (at most 100,000), as far as they're sent: the problem, or null. */
    public static String reelTextError(Map<String, Object> body, boolean isNew) {
        if (body.containsKey(Keys.TITLE) && !(isNew && (body.get(Keys.TITLE) == null || "".equals(U.str(body, Keys.TITLE).strip())))
                && (!(body.get(Keys.TITLE) instanceof String t) || t.isBlank() || t.length() > MAX_TITLE)) return "The title must be text of 1 to 200 characters";
        if (body.get(Keys.SCRIPT) != null && !(body.get(Keys.SCRIPT) instanceof String)) return "The script must be text";
        if (U.str(body, Keys.SCRIPT).length() > MAX_SCRIPT) return "The script is over 100,000 characters";
        return null;
    }

    /** Its extra crop versions (at most 4), each made from every clip alongside the main one: each checked and put in
     *  its saved form {id, name, shape, preset, lock, top, bottom, left, right, width?, height?}. The 400 message, or null. */
    public static String cleanProjectCrops(Map<String, Object> body) {
        if (!body.containsKey(Keys.CROPS)) return null;
        List<Object> vs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Object o : U.list(body.get(Keys.CROPS))) {
            Map<String, Object> v = U.map(o);
            String shape = U.str(v, Keys.SHAPE);
            boolean custom = shape.equals("custom");
            if (custom) {
                String bad = Model.sizeError(v.get(Keys.WIDTH), v.get(Keys.HEIGHT));
                if (bad != null) return "Custom size: " + bad + ".";
            }
            if (!custom && !Model.SIZES.containsKey(shape)) return "A crop version's shape must be one of " + String.join(", ", new java.util.TreeSet<>(Model.SIZES.keySet())) + ".";
            String preset = U.str(v, Keys.PRESET);   // which platform it's for ("ig-post-square"…): only a label for the page
            if (!preset.matches("[a-z0-9-]{0,40}")) return "Bad preset.";
            String name = U.str(v, Keys.NAME).trim();
            if (name.isEmpty()) name = custom ? (long) U.num(v, Keys.WIDTH) + "×" + (long) U.num(v, Keys.HEIGHT) : Model.SHAPE_NAMES.get(shape);
            if (name.length() > 40) return "Crop version names are at most 40 characters.";
            String bad = Model.cropError(v);
            if (bad != null) return name + ": " + bad;
            String id = U.str(v, Keys.ID);
            if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("v");
            ids.add(id);
            Map<String, Object> out = U.obj(Keys.ID, id, Keys.NAME, name, Keys.SHAPE, shape, Keys.PRESET, preset, Keys.LOCK, U.truthy(v, Keys.LOCK),
                    Keys.TOP, U.num(v, Keys.TOP), Keys.BOTTOM, U.num(v, Keys.BOTTOM), Keys.LEFT, U.num(v, Keys.LEFT), Keys.RIGHT, U.num(v, Keys.RIGHT));
            if (custom) { out.put(Keys.WIDTH, (long) U.num(v, Keys.WIDTH)); out.put(Keys.HEIGHT, (long) U.num(v, Keys.HEIGHT)); }
            vs.add(out);
        }
        if (vs.size() > 4) return "At most 4 extra crop versions.";
        body.put(Keys.CROPS, vs);
        return null;
    }
}
