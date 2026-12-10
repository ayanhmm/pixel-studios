package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Checks of a project's fields. */
public final class ProjectChecks {
    // ------------------------------------------------------------ projects
    private static final List<String> OWN_FIELDS = List.of("name", "topic", "description", "folder", "site", "source_url", "credit", "clip_length", "format", "prompt_prefix", "prompt_suffix",
            "color", "crop", "crops", "brand", "yt_thumb_style", "trim", "times", "audio", "caption_site", "thumb_mode", "thumb_pool", "accounts", "timing_model");
    /** A project's settings: the studio's, and each installed platform's own (a missing platform's stay as they are). */
    static List<String> projectFields() {
        List<String> out = new ArrayList<>(OWN_FIELDS);
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(out.indexOf(p.projectFieldsAfter()) + 1, p.projectFields());
        return out;
    }
    /** A project's text settings: each text of at most MAX_PROJECT_TEXT characters (or null). */
    static List<String> projectText() {
        List<String> out = new ArrayList<>(List.of("topic", "description", "folder", "prompt_prefix", "prompt_suffix"));
        for (AddOns.Platform p : AddOns.platforms()) out.addAll(p.projectText());
        out.addAll(List.of("source_url", "credit"));
        return out;
    }
    static final int MAX_PROJECT_NAME = 80, MAX_PROJECT_TEXT = 5000, MAX_TITLE = 200, MAX_SCRIPT = 100_000;

    /** A project's name and text settings, as far as they're sent: the problem, or null. */
    static String projectError(Map<String, Object> body) {
        if (body.get("name") != null && (!(body.get("name") instanceof String s) || s.strip().length() > MAX_PROJECT_NAME)) return "Names are at most " + MAX_PROJECT_NAME + " characters";
        for (String k : projectText()) if (body.get(k) != null && (!(body.get(k) instanceof String v) || v.length() > MAX_PROJECT_TEXT)) return k + " must be text (at most 5,000 characters)";
        return null;
    }

    /** A video's title (1 to 200 characters; a new one's may be left blank: "Untitled reel") and script (at most 100,000), as far as they're sent: the problem, or null. */
    static String reelTextError(Map<String, Object> body, boolean isNew) {
        if (body.containsKey("title") && !(isNew && (body.get("title") == null || "".equals(U.str(body, "title").strip())))
                && (!(body.get("title") instanceof String t) || t.isBlank() || t.length() > MAX_TITLE)) return "The title must be text of 1 to 200 characters";
        if (body.get("script") != null && !(body.get("script") instanceof String)) return "The script must be text";
        if (U.str(body, "script").length() > MAX_SCRIPT) return "The script is over 100,000 characters";
        return null;
    }

    static List<Object> cleanTimes(List<Object> in) {
        List<Object> out = new ArrayList<>();
        for (Object o : in) { Map<String, Object> t = U.map(o); out.add(Config.time(U.round2(U.num(t, "from")), U.round2(U.num(t, "to")), U.truthy(t, "end"))); }
        return out;
    }

    /** Why a crop {top, bottom, left, right} (percent cut from each edge) can't be used, or null. */
    static String cropError(Map<String, Object> c) {
        for (String k : List.of("top", "bottom", "left", "right")) {
            Object x = c.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
            if (U.num(c, k) < 0 || U.num(c, k) > 90) return k + " must be 0 to 90 %";
        }
        if (U.num(c, "top") + U.num(c, "bottom") > 90 || U.num(c, "left") + U.num(c, "right") > 90) return "at least 10% of the picture must stay";
        return null;
    }

    /** Folder names in menu order: the saved list (empty folders too), then any other folder a project names, A to Z. */
    static List<Object> folders() {
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(Store.LAYOUT.get("folders"))) { String f = String.valueOf(o).trim(); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        List<String> more = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) { String f = U.str(p, "folder").trim(); if (!f.isEmpty() && !out.contains(f) && !more.contains(f)) more.add(f); }
        more.sort(String.CASE_INSENSITIVE_ORDER);
        out.addAll(more);
        return out;
    }
}
