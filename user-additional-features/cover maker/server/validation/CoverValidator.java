package pixelstudios.addons.covermaker.validation;

import pixelstudios.addons.covermaker.api.CoverMakerKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** Whether the cover designs a video keeps (its fields cover and covers) can be kept. */
public final class CoverValidator {
    private CoverValidator() {}

    private static final List<String> COVER_KEYS = List.of("way", "template", "size", "layout", "title", "frame", "place", "scene", "image", "name");
    /** A video's cover design: {way: "layout" | "scene" | "image", template?: a cover template's id (what it started from), size,
     *  layout (as a template's; its chars may also say pic: one of the video's pictures, variant: one of its variants),
     *  title?: the cover's own wording (≤ 120), frame?: s (the frame of the video behind it, 0–3600), place?: one of the
     *  video's place pictures, scene?: {clip: a scene's id, at: s (0–600), fit?: whole | fill}, image?: a picture
     *  of Catalog → Images (way image, 2026-12-25)}. Null when fine. */
    public static String coverError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "cover is {way, size, layout, …} (the cover maker's design of this video)";
        Map<String, Object> c = Util.map(v);
        for (String k : c.keySet()) if (!COVER_KEYS.contains(k)) return "cover: unknown part '" + k + "' (it has " + String.join(", ", COVER_KEYS) + ")";
        if (c.get(Keys.NAME) != null && (!(c.get(Keys.NAME) instanceof String) || Util.str(c, Keys.NAME).length() > 40)) return "cover.name is text of at most 40 characters";
        if (!List.of("layout", "scene", "image").contains(Util.str(c, CoverMakerKeys.WAY))) return "cover.way is layout (a cover layout), scene (a still of one of its scenes) or image (one of your images)";
        if (c.get(Keys.TEMPLATE) != null && !(c.get(Keys.TEMPLATE) instanceof String t0 && t0.matches(LayoutValidator.ID))) return "cover.template is a cover template's id";
        String bad = LayoutValidator.sizeError(c.get(Keys.SIZE));
        if (bad != null) return "cover.size: " + bad;
        bad = LayoutValidator.layoutError(c.get(Keys.LAYOUT), true);
        if (bad != null) return "cover.layout: " + bad;
        if (c.get(Keys.TITLE) != null && (!(c.get(Keys.TITLE) instanceof String) || Util.str(c, Keys.TITLE).length() > 120)) return "cover.title is text of at most 120 characters";
        if (c.get(Keys.FRAME) != null && (!(c.get(Keys.FRAME) instanceof Number) || !Ranges.inRange(c.get(Keys.FRAME), 0, 3600))) return "cover.frame is 0 to 3600 (seconds into the finished video)";
        if (c.get(Keys.PLACE) != null && !(c.get(Keys.PLACE) instanceof String p0 && p0.matches(LayoutValidator.ID))) return "cover.place is one of the video's place pictures (its id)";
        if (c.get(Keys.IMAGE) != null && !(c.get(Keys.IMAGE) instanceof String i0 && i0.matches(LayoutValidator.ID))) return "cover.image is one of your images (its id in Catalog → Images)";
        if (c.get(Keys.IMAGE) == null && Util.str(c, CoverMakerKeys.WAY).equals("image")) return "cover.image says which of your images (way image)";
        if (c.get(Keys.SCENE) != null) {
            if (!(c.get(Keys.SCENE) instanceof Map)) return "cover.scene is {clip, at, fit?}";
            Map<String, Object> s = Util.map(c.get(Keys.SCENE));
            for (String k : s.keySet()) if (!List.of("clip", "at", "fit").contains(k)) return "cover.scene has clip, at and fit";
            if (!(s.get(Keys.CLIP) instanceof String k0 && k0.matches(LayoutValidator.ID))) return "cover.scene.clip is one of the video's scenes (its id)";
            if (!(s.get(Keys.AT) instanceof Number) || !Ranges.inRange(s.get(Keys.AT), 0, 600)) return "cover.scene.at is 0 to 600 (seconds into that scene)";
            if (s.get(Keys.FIT) != null && !List.of("whole", "fill").contains(Util.str(s, Keys.FIT))) return "cover.scene.fit is whole or fill";
        } else if (Util.str(c, CoverMakerKeys.WAY).equals("scene")) return "cover.scene says which scene and moment (way scene)";
        return null;
    }
    /** (2026-12-09, owner: "multiple covers on the same video") covers: more designs of the video, each a cover with a name (at most 10). */
    public static String coversError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List<?> l) || l.size() > 10) return "covers is a list of at most 10 covers ({name, way, size, layout, …})";
        int k = 0;
        for (Object o : l) { k++; String bad = coverError(o); if (bad != null) return "covers[" + k + "]: " + bad.replaceFirst("^cover\\.?", ""); if (!(o instanceof Map) || Util.str(Util.map(o), Keys.NAME).isBlank()) return "covers[" + k + "] needs a name"; }
        return null;
    }
    /** What's wrong with a value of one of the cover maker's video fields, or null. */
    public static String fieldError(String field, Object v) { return field.equals("cover") ? coverError(v) : field.equals("covers") ? coversError(v) : null; }
}
