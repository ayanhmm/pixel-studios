package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A scene's template fields. */
final class TemplateScene {
    /** A scene's template and overrides: problem, or null. */
    static String sceneError(Map<String, Object> body) {
        if (body.get("cast") != null) { String bad = TemplateNeeds.castError(body.get("cast")); if (bad != null) return "cast: " + bad; }   // its own cast (its template pop-up → Cast)
        if (body.get("sfx") != null) { String bad = SceneElementFields.sfxError(body.get("sfx")); if (bad != null) return "sfx: " + bad; }
        if (body.get("elements") != null) { String bad = SceneElementFields.elementsError(body.get("elements")); if (bad != null) return "elements: " + bad; }   // its own background elements
        if (body.get("template") != null && !"".equals(body.get("template")) && TemplateNeeds.resolve(body.get("template")) == null) return "No template called “" + body.get("template") + "”";
        if (body.get("overrides") != null) {
            if (!(body.get("overrides") instanceof Map)) return "overrides must be {slot: block}";
            for (Map.Entry<String, Object> e : U.map(body.get("overrides")).entrySet()) {
                if (!Templates.SLOTS.contains(e.getKey())) return "overrides: no slot " + e.getKey() + " (slots: " + Templates.SLOTS + ")";
                if (e.getValue() != null && !"".equals(e.getValue()) && TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) == null) return "overrides: no " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”";
            }
        }
        return null;
    }

    static void applyScene(Map<String, Object> clip, Map<String, Object> body) {
        if (body.containsKey("cast")) { Map<String, Object> c = U.clean(U.map(body.get("cast"))); if (body.get("cast") == null || c.isEmpty()) clip.remove("cast"); else clip.put("cast", c); }   // null: the template's
        if (body.containsKey("sfx")) { if (body.get("sfx") == null) clip.remove("sfx"); else clip.put("sfx", new ArrayList<>(U.list(body.get("sfx")))); }   // null: the template's; [] = none
        if (body.containsKey("elements")) { if (body.get("elements") == null) clip.remove("elements"); else clip.put("elements", SceneElementFields.elementsClean(body.get("elements"))); }   // null: the template's; [] = none
        if (body.containsKey("template")) { String id = TemplateNeeds.resolve(body.get("template")); if (id == null) clip.remove("template"); else clip.put("template", id); }
        if (body.containsKey("overrides")) {
            Map<String, Object> o = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(body.get("overrides")).entrySet()) {
                String id = TemplateNeeds.resolveBlock(e.getKey(), e.getValue());
                if (id != null) o.put(e.getKey(), id);
            }
            if (o.isEmpty()) clip.remove("overrides"); else clip.put("overrides", o);
        }
        if (body.containsKey("template_settings")) {
            Map<String, Object> ts = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(body.get("template_settings")).entrySet()) if (!U.map(e.getValue()).isEmpty()) ts.put(e.getKey(), U.map(e.getValue()));
            if (ts.isEmpty()) clip.remove("template_settings"); else clip.put("template_settings", ts);
        }
    }

    /** What a clip shows about its template: which applies, its sound, and what's missing. */
    static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> video) {
        String t = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        out.put("template_effective", t);
        Map<String, Object> raw = t.isEmpty() ? null : Templates.rawTemplate(t);
        out.put("sound_effective", U.truthy(reel, "sound") ? U.str(reel, "sound") : raw == null ? "" : U.str(U.map(raw.get("slots")), "sound"));
        out.put("template_check", TemplateNeeds.check(reel, clip, t));
    }
}
