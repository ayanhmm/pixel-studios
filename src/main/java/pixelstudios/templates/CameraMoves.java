package pixelstudios.templates;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One camera setting per scene (2026-12-27, owner: the Scene tab's Camera and the template editor's Cam tracker merged).
 * The move is a camera block: the scene's own (overrides.camera), else its template's. Here the move becomes words for a
 * video site, a video's or project's default move is given to its new scenes, and a scene's {@code camera} text is only extra words.
 */
public final class CameraMoves {
    private CameraMoves() { }

    /** Is this text the id of a camera block, not words typed before the two were merged? */
    public static boolean isMove(Object camera) {
        if (!(camera instanceof String id) || id.isBlank()) return false;
        Map<String, Object> b = Templates.block(id);
        return b != null && Keys.CAMERA.equals(Util.str(b, Keys.KIND));
    }

    /** A new scene starts with its video's (or project's) default move, unless it brings its own. */
    public static void start(Map<String, Object> clip, Map<String, Object> video) {
        Map<String, Object> own = Util.map(clip.get(Keys.OVERRIDES));
        if (own.containsKey(Keys.CAMERA) || !isMove(video.get(Keys.CAMERA))) return;
        String move = Util.str(video, Keys.CAMERA);
        Map<String, Object> t = templateOf(clip, video);
        if (t != null && move.equals(Util.str(Util.map(t.get(Keys.SLOTS)), Keys.CAMERA))) return;   // its template moves like that already
        TemplateScene.applyScene(clip, Util.obj(Keys.OVERRIDES, with(own, move)));
    }

    /** What a scene's prompt says about its camera: its move in words, then its extra words ("" = nothing). */
    public static String prompt(Map<String, Object> clip, Map<String, Object> video, String extra) {
        boolean chosen = Util.map(clip.get(Keys.OVERRIDES)).containsKey(Keys.CAMERA);
        List<String> out = new ArrayList<>();
        // a move that is only its template's stays out where words were typed before: they were the whole camera then
        String move = chosen || extra.isBlank() ? words(clip, video, chosen) : "";
        if (!move.isEmpty() && !move.equalsIgnoreCase(extra.strip())) out.add(move);
        if (!extra.isBlank()) out.add(extra.strip());
        return String.join(", ", out);
    }

    private static String words(Map<String, Object> clip, Map<String, Object> video, boolean chosen) {
        Map<String, Object> t = templateOf(clip, video);
        Map<String, Object> base = t != null ? t : Util.obj(Keys.SLOTS, Util.obj(), Keys.SETTINGS, Util.obj());
        Map<String, Object> slot = Util.map(TemplateSpec.slotsSpec(base, Util.map(clip.get(Keys.OVERRIDES)), Util.map(clip.get(Keys.TEMPLATE_SETTINGS))).get(Keys.CAMERA));
        return switch (Util.str(slot, Keys.MOTION)) {
            case "still" -> chosen ? "still, no camera move" : "";   // (a template's Still is only how most templates are)
            case "push" -> "slow push-in";
            case "pull" -> "slow pull-out";
            case "pan" -> "pan " + Util.str(Util.map(slot.get(Keys.VALUES)), "direction");
            case "face" -> "zoom in on the face";
            case "shake" -> "short camera shake";
            default -> "";
        };
    }

    private static Map<String, Object> templateOf(Map<String, Object> clip, Map<String, Object> video) {
        String id = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        return id.isEmpty() ? null : Templates.rawTemplate(id);
    }

    private static Map<String, Object> with(Map<String, Object> own, String move) {
        Map<String, Object> out = new java.util.LinkedHashMap<>(own);
        out.put(Keys.CAMERA, move);
        return out;
    }
}
