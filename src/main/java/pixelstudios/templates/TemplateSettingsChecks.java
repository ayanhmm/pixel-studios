package pixelstudios.templates;

import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.TemplateData;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.store.Store;
import pixelstudios.config.Fonts;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Checks of settings, and where a template is used. */
public final class TemplateSettingsChecks {
    // ------------------------------------------------------------ checks for settings
    /** Checks values against a block's settings; the problem, or null. */
    public static String valuesError(Map<String, Object> blk, Map<String, Object> values) {
        Map<String, Map<String, Object>> byKey = new LinkedHashMap<>();
        for (Map<String, Object> s : Util.maps(blk.get(Keys.SETTINGS))) byKey.put(Util.str(s, Keys.KEY), s);
        for (Map<String, Object> s : AddOnData.blockSettings(Util.str(blk, Keys.KIND), Util.str(blk, Keys.MOTION))) byKey.putIfAbsent(Util.str(s, Keys.KEY), s);   // (2026-12-12) what installed add-ons add to its kind (and motion)
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Map<String, Object> s = byKey.get(e.getKey());
            String name = Util.str(blk, Keys.NAME) + " → " + e.getKey();
            // (2026-12-01) a moving camera starts at a moment of the scene (when, like a sound's) plus offset seconds;
            // without when, at its seconds as before
            if (s == null && "camera".equals(Util.str(blk, Keys.KIND)) && List.of("push", "pull", "pan", "face", "shake").contains(Util.str(blk, Keys.MOTION)) && List.of("when", "offset").contains(e.getKey())) {
                Object v = e.getValue();
                if (e.getKey().equals("when") && v != null && !"".equals(v) && !SoundMoments.SFX_WHEN.matcher(String.valueOf(v)).matches())
                    return name + " is a moment like a sound's: start, end, text, word:first|last|<n>, enter|in|exit|path|pathend:characters.<n>|things.<n>, or action|actionend:characters.<n>.<k>|things.<n>.<k> (\"\" = at its seconds)";
                if (e.getKey().equals("offset") && (!(v instanceof Number n) || n.doubleValue() < -5 || n.doubleValue() > 30)) return name + " must be a number from -5 to 30 (seconds after the moment)";
                continue;
            }
            if (s == null && e.getKey().startsWith(AddOnData.SETTING_PREFIX) && !AddOnData.knowsSetting(e.getKey())) {   // an add-on's that isn't installed: kept as it is, if it's a plain value
                String bad = AddOnData.unknownSettingError(e.getValue());
                if (bad != null) return name + " " + bad;
                continue;
            }
            if (s == null) return name + ": no such setting";
            Object v = e.getValue();
            switch (Util.str(s, Keys.TYPE)) {
                case "number" -> {
                    if (!(v instanceof Number n) || n.doubleValue() < Util.num(s, Keys.MIN) || n.doubleValue() > Util.num(s, Keys.MAX))
                        return name + " must be a number from " + Util.num(s, Keys.MIN) + " to " + Util.num(s, Keys.MAX);
                }
                case "colour" -> { if (!(v instanceof String c) || !c.matches("#[0-9a-fA-F]{6}")) return name + " must be a colour like #ffcc00"; }
                case "select" -> { if (!Util.list(s.get(Keys.OPTIONS)).contains(v)) return name + " must be one of " + Util.list(s.get(Keys.OPTIONS)); }
                case "font" -> { if (Fonts.all().stream().noneMatch(f -> f[0].equals(String.valueOf(v)))) return name + ": unknown font"; }
                case "image" -> { if (!"".equals(v) && !Store.IMAGES.containsKey(String.valueOf(v))) return name + ": no such picture in Catalog → Images"; }
                case "audio" -> { if (!"".equals(v) && !Store.AUDIO.containsKey(String.valueOf(v))) return name + ": no such audio in Catalog → Audios"; }
                default -> { return name + ": can't be set"; }
            }
        }
        return null;
    }

    /** A template's slots and settings: every slot a block of its kind, settings only for keys those blocks have. */
    public static String templateError(Map<String, Object> slots, Map<String, Object> settings) {
        for (String k : Templates.SLOTS) {
            Map<String, Object> b = Templates.block(Util.str(slots, k));
            if (b == null || !Util.str(b, Keys.KIND).equals(k)) return "slot " + k + " needs a " + k.replace('_', ' ') + " block";
        }
        for (String k : settings.keySet()) if (!Templates.SLOTS.contains(k)) return "settings: no slot " + k;
        for (String k : Templates.SLOTS) {
            String bad = valuesError(Templates.block(Util.str(slots, k)), Util.map(settings.get(k)));
            if (bad != null) return bad;
        }
        return null;
    }

    /** Where a template is used (projects, videos, scenes), for a refusal to delete it. */
    public static List<String> usesOfTemplate(String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values())
            if (Util.str(p, Keys.TEMPLATE).equals(id) || Util.list(p.get(Keys.TEMPLATES)).contains(id)) out.add("project “" + Util.str(p, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Util.str(r, Keys.TEMPLATE).equals(id) || Util.list(r.get(Keys.TEMPLATES)).contains(id)) out.add("video “" + Util.str(r, Keys.TITLE) + "”");
            else for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (Util.str(c, Keys.TEMPLATE).equals(id)) { out.add("a scene of “" + Util.str(r, Keys.TITLE) + "”"); break; }
        }
        return out;
    }

    public static List<String> usesOfBlock(String id) {
        List<String> out = new ArrayList<>();
        for (String tid : TemplateData.MY_TEMPLATES.keySet()) if (Util.map(TemplateData.MY_TEMPLATES.get(tid).get(Keys.SLOTS)).containsValue(id) || usesElement(TemplateData.MY_TEMPLATES.get(tid), id) || castBlock(TemplateData.MY_TEMPLATES.get(tid), id)) out.add("template “" + Util.str(TemplateData.MY_TEMPLATES.get(tid), Keys.NAME) + "”");
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Util.str(p, Keys.SOUND).equals(id)) out.add("project “" + Util.str(p, Keys.NAME) + "”"); else if (usesElement(p, id)) out.add("project “" + Util.str(p, Keys.NAME) + "” (Components → Elements)");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Util.str(r, Keys.SOUND).equals(id) || usesElement(r, id)) out.add("video “" + Util.str(r, Keys.TITLE) + "”");
            else for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (Util.map(c.get(Keys.OVERRIDES)).containsValue(id) || usesElement(c, id) || castBlock(c, id)) { out.add("a scene of “" + Util.str(r, Keys.TITLE) + "”"); break; }
        }
        return out;
    }
    /** (code review 2026-12-08 #10) a cast member (its template's or a scene's own cast) drawn by this Characters block. */
    private static boolean castBlock(Map<String, Object> x, String id) {
        Map<String, Object> cast = Util.map(x.get(Keys.CAST));
        return Util.maps(cast.get(Keys.CHARACTERS)).stream().anyMatch(m -> Util.str(m, Keys.BLOCK).equals(id))
            || Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS)).stream().anyMatch(m -> Util.str(m, Keys.BLOCK).equals(id));
    }
    private static boolean usesElement(Map<String, Object> x, String id) { return Util.maps(x.get(Keys.ELEMENTS)).stream().anyMatch(e -> Util.str(e, Keys.ELEMENT).equals(id)); }
}
