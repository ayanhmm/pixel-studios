package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.store.Records;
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

    /** (2026-12-28) A scene's Audio card with the values that apply: {block, values}, or null (no template and none picked). The
     *  scene's own changes win over the card the video picked, which wins over its project's, which wins over the template's. video: the video's settings as they apply. */
    public static Map<String, Object> sound(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> video) {
        String t = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        Map<String, Object> raw = t.isEmpty() ? null : Templates.rawTemplate(t), tweaks = Util.map(Util.map(clip.get(Keys.TEMPLATE_SETTINGS)).get(Keys.SOUND));
        String own = Util.str(Util.map(clip.get(Keys.OVERRIDES)), Keys.SOUND), id = own;
        boolean ofScene = !own.isEmpty() || !tweaks.isEmpty();
        if (!ofScene) { id = Util.str(reel, Keys.SOUND); if (id.isEmpty()) id = Util.str(Records.project(reel), Keys.SOUND); }   // (2026-12-29) the video's, else its project's
        boolean ofTemplate = id.isEmpty();
        if (ofTemplate) id = raw == null ? "" : Util.str(Util.map(raw.get(Keys.SLOTS)), Keys.SOUND);
        Map<String, Object> b = id.isEmpty() ? null : Templates.block(id);
        if (b == null) return null;
        Map<String, Object> values = new LinkedHashMap<>();
        for (Map<String, Object> s : Util.maps(b.get(Keys.SETTINGS))) values.put(Util.str(s, Keys.KEY), s.get(Keys.DEFAULT));
        if (ofTemplate) values.putAll(Util.map(Util.map(raw.get(Keys.SETTINGS)).get(Keys.SOUND)));
        if (ofScene) values.putAll(tweaks);
        return Util.obj(Keys.BLOCK, id, Keys.VALUES, values);
    }

    /** What a clip shows about its template: which applies, its sound, and what's missing. */
    public static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> video) {
        String t = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        out.put(TemplateKeys.TEMPLATE_EFFECTIVE, t);
        Map<String, Object> card = sound(reel, clip, video);
        out.put(TemplateKeys.SOUND_EFFECTIVE, card == null ? "" : Util.str(card, Keys.BLOCK));
        out.put(TemplateKeys.TEMPLATE_CHECK, TemplateNeeds.check(reel, clip, t));
    }
}
