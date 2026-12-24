package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-15, found supervising a run: scenes were left out and a place was blank, and the model was never told) after a
 * tool saves or edits a video it gets the video's warnings as short lines, from the studio's own route
 * {@code GET /api/reels/<id>/warnings}: only for the scenes that changed (the one the call named, or one whose warnings
 * differ from before) plus the whole video's. Warnings that leave something out are marked MUST FIX.
 */
public final class AutopilotWarnings {
    private AutopilotWarnings() {}

    static final int LINES = 12, WIDTH = 320;

    /** The video's warnings now, the studio's and Auto-pilot's own (empty when the studio can't say). */
    public static List<Map<String, Object>> fetch(String rid) {
        try {
            var r = AutopilotTools.api("GET", null, "reels", rid, "warnings");
            if (r.status() != 200) return List.of();
            List<Map<String, Object>> all = new ArrayList<>(Util.maps(Util.map(r.body()).get("warnings")));
            all.addAll(AutopilotStillScenes.warnings(rid));   // (2026-12-24) Auto-pilot's own: scenes where nothing happens
            return all;
        } catch (IOException | RuntimeException e) { return List.of(); }
    }

    /** The video a call edits (a POST, PUT or DELETE under reels/<id>, but not the whole video's delete, a post, an import or a build), else null. */
    static String editedVideo(String method, List<String> parts) {
        if (method.equals("GET") || parts.size() < 2 || !parts.get(0).equals("reels") || parts.get(1).equals("import")) return null;
        if (parts.size() == 2 && method.equals("DELETE")) return null;
        return parts.size() >= 3 && List.of("publish", "import", "build", "thumbnail", "caption").contains(parts.get(2)) ? null : parts.get(1);
    }

    private static String key(Map<String, Object> w) { return Util.str(w, "scene_id") + "|" + Util.str(w, Keys.KIND) + "|" + Util.str(w, Keys.TEXT); }

    /**
     * The lines to add to a tool's answer ("" when there is nothing to say). {@code before}: the warnings before the change
     * (empty for a new video); {@code named}: scenes the call named (shown even if nothing differs); the rest is judged by
     * what differs from before.
     */
    public static String note(String rid, List<Map<String, Object>> before, Set<String> named) {
        return format(fetch(rid), before, named);
    }

    /**
     * (2026-12-15, PR #9) how many of the warnings hold a build: MUST FIX ones (something left out) that a build doesn't take
     * care of itself (build_makes: a scene not downloaded yet, a made scene whose file is gone).
     */
    public static long holdsBuild(List<Map<String, Object>> ws) { return ws.stream().filter(w -> Util.truthy(w, "must_fix") && !Util.truthy(w, "build_makes")).count(); }

    /** (2026-12-15, PR #9) every one of the warnings as lines ("" when there are none), MUST FIX ones first. */
    public static String all(List<Map<String, Object>> ws) { return format(ws, List.of(), null); }

    static String format(List<Map<String, Object>> after, List<Map<String, Object>> before, Set<String> named) {
        Set<String> was = new HashSet<>(), changed = new HashSet<>(named == null ? Set.of() : named);
        for (Map<String, Object> w : before) was.add(key(w));
        for (Map<String, Object> w : after) if (!was.contains(key(w))) changed.add(Util.str(w, "scene_id"));
        List<String> must = new ArrayList<>(), rest = new ArrayList<>();
        for (Map<String, Object> w : after) {
            String id = Util.str(w, "scene_id");
            if (!id.isEmpty() && !changed.contains(id)) continue;
            String line = Util.str(w, "scene") + " (" + Util.str(w, Keys.KIND) + "): " + Util.cut(Util.str(w, Keys.TEXT), WIDTH);
            if (Util.truthy(w, "must_fix")) must.add("MUST FIX " + line); else rest.add(line);
        }
        if (must.isEmpty() && rest.isEmpty()) return "";
        List<String> all = new ArrayList<>(must);
        all.addAll(rest);
        String more = all.size() > LINES ? "\n(" + (all.size() - LINES) + " more: the tool video_warnings lists them all)" : "";
        return "\n\nWarnings for this video" + (must.isEmpty() ? "" : " (fix every MUST FIX one before you go on: it leaves something out)") + ":\n- "
                + String.join("\n- ", all.subList(0, Math.min(LINES, all.size()))) + more;
    }
}
