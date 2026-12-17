package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** A scene's template fields. */
public final class TemplateScene {
    /** A scene's template and overrides: problem, or null. */
    public static String sceneError(Map<String, Object> body) {
        if (body.get(Keys.CAST) != null) { String bad = TemplateNeeds.castError(body.get(Keys.CAST)); if (bad != null) return "cast: " + bad; }   // its own cast (its template pop-up → Cast)
        if (body.get(Keys.SFX) != null) { String bad = TemplateElements.sfxError(body.get(Keys.SFX)); if (bad != null) return "sfx: " + bad; }
        if (body.get(Keys.ELEMENTS) != null) { String bad = TemplateElements.elementsError(body.get(Keys.ELEMENTS)); if (bad != null) return "elements: " + bad; }   // its own background elements
        if (body.get(Keys.TEMPLATE) != null && !"".equals(body.get(Keys.TEMPLATE)) && TemplateNeeds.resolve(body.get(Keys.TEMPLATE)) == null) return "No template called “" + body.get(Keys.TEMPLATE) + "”";
        if (body.get(Keys.OVERRIDES) != null) {
            if (!(body.get(Keys.OVERRIDES) instanceof Map)) return "overrides must be {slot: block}";
            for (Map.Entry<String, Object> e : Util.map(body.get(Keys.OVERRIDES)).entrySet()) {
                if (!Templates.SLOTS.contains(e.getKey())) return "overrides: no slot " + e.getKey() + " (slots: " + Templates.SLOTS + ")";
                if (e.getValue() != null && !"".equals(e.getValue()) && TemplateNeeds.resolveBlock(e.getKey(), e.getValue()) == null) return "overrides: no " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”";
            }
        }
        return null;
    }

    public static void applyScene(Map<String, Object> clip, Map<String, Object> body) {
        if (body.containsKey(Keys.CAST)) { Map<String, Object> c = Util.clean(Util.map(body.get(Keys.CAST))); if (body.get(Keys.CAST) == null || c.isEmpty()) clip.remove(Keys.CAST); else clip.put(Keys.CAST, c); }   // null: the template's
        if (body.containsKey(Keys.SFX)) { if (body.get(Keys.SFX) == null) clip.remove(Keys.SFX); else clip.put(Keys.SFX, new ArrayList<>(Util.list(body.get(Keys.SFX)))); }   // null: the template's; [] = none
        if (body.containsKey(Keys.ELEMENTS)) { if (body.get(Keys.ELEMENTS) == null) clip.remove(Keys.ELEMENTS); else clip.put(Keys.ELEMENTS, TemplateElements.elementsClean(body.get(Keys.ELEMENTS))); }   // null: the template's; [] = none
        if (body.containsKey(Keys.TEMPLATE)) { String id = TemplateNeeds.resolve(body.get(Keys.TEMPLATE)); if (id == null) clip.remove(Keys.TEMPLATE); else clip.put(Keys.TEMPLATE, id); }
        if (body.containsKey(Keys.OVERRIDES)) {
            Map<String, Object> o = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : Util.map(body.get(Keys.OVERRIDES)).entrySet()) {
                String id = TemplateNeeds.resolveBlock(e.getKey(), e.getValue());
                if (id != null) o.put(e.getKey(), id);
            }
            if (o.isEmpty()) clip.remove(Keys.OVERRIDES); else clip.put(Keys.OVERRIDES, o);
        }
        if (body.containsKey(Keys.TEMPLATE_SETTINGS)) {
            Map<String, Object> ts = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : Util.map(body.get(Keys.TEMPLATE_SETTINGS)).entrySet()) if (!Util.map(e.getValue()).isEmpty()) ts.put(e.getKey(), Util.map(e.getValue()));
            if (ts.isEmpty()) clip.remove(Keys.TEMPLATE_SETTINGS); else clip.put(Keys.TEMPLATE_SETTINGS, ts);
        }
    }

    /** What a clip shows about its template: which applies, its sound, and what's missing. */
    public static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> video) {
        String t = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        out.put(TemplateKeys.TEMPLATE_EFFECTIVE, t);
        Map<String, Object> raw = t.isEmpty() ? null : Templates.rawTemplate(t);
        out.put(TemplateKeys.SOUND_EFFECTIVE, Util.truthy(reel, Keys.SOUND) ? Util.str(reel, Keys.SOUND) : raw == null ? "" : Util.str(Util.map(raw.get(Keys.SLOTS)), Keys.SOUND));
        out.put(TemplateKeys.TEMPLATE_CHECK, TemplateNeeds.check(reel, clip, t));
    }
}
