package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Util;
import pixelstudios.util.Ranges;
import pixelstudios.store.Store;
import pixelstudios.store.Records;
import pixelstudios.catalog.Movements;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Elements and sound effects of a scene or a template: checking, cleaning and describing them. */
public final class TemplateElements {
    private TemplateElements() {}

    /** A background element that is one of the video's or project's ready ones (Components → Elements): the same action
     *  and the same picture (the scene's own copy may change its settings and movements). */
    public static boolean ownElement(Map<String, Object> reel, Map<String, Object> e) { return ownElement(reel, reel == null ? null : Records.project(reel), e); }
    public static boolean ownElement(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> e) {
        if (reel == null) return false;
        String el = TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get(Keys.ELEMENT)), im = Util.str(e, Keys.IMAGE);
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> x : Util.maps(o.get(Keys.ELEMENTS)))
                if (Util.str(x, Keys.ELEMENT).equals(el) && Util.str(x, Keys.IMAGE).equals(im)) return true;
        return false;
    }
    public static String sfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || Util.list(v).size() > 12) return "sfx is a list of at most 12 sounds {audio, when, offset?, volume?}";
        for (Object o : Util.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, offset?, volume?}";
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "offset", "volume").contains(k)) return "a sound has audio, when, offset and volume";
            if (!Store.AUDIO.containsKey(Util.str(x, Keys.AUDIO))) return "no sound '" + Util.str(x, Keys.AUDIO) + "' in Catalog → Audios";
            if (!SoundMoments.SFX_WHEN.matcher(Util.str(x, Keys.WHEN)).matches()) return "a sound's when is start, end, text, word:first|last|<n>, enter|in|exit|path|pathend:characters.<n>|things.<n>, or action|actionend:characters.<n>.<k>|things.<n>.<k>";
            for (String k : List.of("offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (!Ranges.inRange(x.get(Keys.OFFSET), -5, 30) || !Ranges.inRange(x.get(Keys.VOLUME), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    public static String elementsError(Object v) { return elementsError(v, MAX_ELEMENTS, false); }
    public static String elementsError(Object v, int max, boolean named) {
        if (v == null) return null;
        if (!(v instanceof List) || Util.list(v).size() > max) return "elements is a list of at most " + max + " background elements {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
        int i = 0;
        List<String> keys = named ? List.of("name", "element", "image", "settings", "moves", "note") : List.of("element", "image", "settings", "moves", "note", "carry", "variant");   // carry: across cuts (2026-12-01); variant: only while the place shows it (2026-12-03)
        for (Object o : Util.list(v)) {
            i++;
            if (!(o instanceof Map)) return "each element is {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!keys.contains(k)) return "element " + i + ": it has " + String.join(", ", keys) + ", not " + k;
            if (named && (!(x.get(Keys.NAME) instanceof String) || Util.str(x, Keys.NAME).isBlank() || Util.str(x, Keys.NAME).length() > 80)) return "element " + i + ": give it a name (at most 80 characters)";
            if (x.get(Keys.CARRY) != null && !List.of("place", "any", "never").contains(String.valueOf(x.get(Keys.CARRY)))) return "element " + i + ": carry is place, any or never";
            if (x.get(Keys.MOVES) != null) {
                if (!(x.get(Keys.MOVES) instanceof List) || Util.list(x.get(Keys.MOVES)).size() > MAX_ELEMENT_MOVES) return "element " + i + ": moves is a list of at most " + MAX_ELEMENT_MOVES + " movements {movement, speed?, amount?}";
                for (Object mo : Util.list(x.get(Keys.MOVES))) {
                    if (!(mo instanceof Map)) return "element " + i + ": each move is {movement, speed?, amount?}";
                    Map<String, Object> m = Util.map(mo);
                    for (String k : m.keySet()) if (!List.of("movement", "speed", "amount").contains(k)) return "element " + i + ": a move has movement, speed and amount, not " + k;
                    if (Movements.get(Util.str(m, Keys.MOVEMENT)) == null) return "element " + i + ": no movement '" + Util.str(m, Keys.MOVEMENT) + "' in Catalog → Templates → Movements";
                    String badSA = Movements.speedAmountError(m, " (1 = as built)");
                    if (badSA != null) return "element " + i + ": " + badSA;
                }
            }
            String id = TemplateNeeds.resolveBlock(Templates.ELEMENT, x.get(Keys.ELEMENT));
            if (id == null) return "element " + i + ": no ambient motion “" + x.get(Keys.ELEMENT) + "” (Catalog → Ambient motion)";
            if (Util.truthy(x, Keys.IMAGE) && !Store.IMAGES.containsKey(Util.str(x, Keys.IMAGE))) return "element " + i + ": no picture '" + Util.str(x, Keys.IMAGE) + "' in Catalog → Images";
            if (x.get(Keys.SETTINGS) != null && !(x.get(Keys.SETTINGS) instanceof Map)) return "element " + i + ": settings is {key: value}";
            String bad = TemplateSettingsChecks.valuesError(Templates.block(id), Util.map(x.get(Keys.SETTINGS)));
            if (bad != null) return "element " + i + ": " + bad;
            if (Util.str(x, Keys.NOTE).length() > 300) return "element " + i + ": a note is at most 300 characters";
        }
        return null;
    }
    /** The elements as saved: block names made ids, empty settings left out. */
    public static List<Object> elementsClean(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(v)) {
            Map<String, Object> e = Util.obj(Keys.ELEMENT, TemplateNeeds.resolveBlock(Templates.ELEMENT, x.get(Keys.ELEMENT)));
            if (Util.truthy(x, Keys.IMAGE)) e.put(Keys.IMAGE, Util.str(x, Keys.IMAGE));
            if (!Util.map(x.get(Keys.SETTINGS)).isEmpty()) e.put(Keys.SETTINGS, new LinkedHashMap<>(Util.map(x.get(Keys.SETTINGS))));
            if (Util.truthy(x, Keys.NOTE)) e.put(Keys.NOTE, Util.str(x, Keys.NOTE).strip());
            if (List.of("any", "never").contains(Util.str(x, Keys.CARRY))) e.put(Keys.CARRY, Util.str(x, Keys.CARRY));   // across cuts ("place", the default, left out)
            if (Util.truthy(x, Keys.VARIANT)) e.put(Keys.VARIANT, Util.str(x, Keys.VARIANT));   // (2026-12-03) only while the scene's place shows that variant
            if (!Util.list(x.get(Keys.MOVES)).isEmpty()) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : Util.maps(x.get(Keys.MOVES))) {
                    Map<String, Object> mm = Util.obj(Keys.MOVEMENT, Util.str(m, Keys.MOVEMENT));
                    for (String k : List.of("speed", "amount")) if (m.get(k) instanceof Number n && n.doubleValue() != 1) mm.put(k, n);
                    ms.add(mm);
                }
                e.put(Keys.MOVES, ms);
            }
            if (Util.truthy(x, Keys.NAME)) { Map<String, Object> named = Util.obj(Keys.NAME, Util.str(x, Keys.NAME).strip()); named.putAll(e); e = named; }
            out.add(e);
        }
        return out;
    }
    /** Each element as a renderer needs it: its action (block), values, picture and filled instruction. */
    public static List<Object> elementsSpec(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(v)) {
            Map<String, Object> b = Templates.block(Util.str(x, Keys.ELEMENT));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : Util.maps(b.get(Keys.SETTINGS))) values.put(Util.str(s, Keys.KEY), s.get(Keys.DEFAULT));
            values.putAll(Util.map(x.get(Keys.SETTINGS)));
            Map<String, Object> img = Store.IMAGES.get(Util.str(x, Keys.IMAGE));
            List<Object> moves = new ArrayList<>();
            List<String> said = new ArrayList<>();
            for (Map<String, Object> m : Util.maps(x.get(Keys.MOVES))) {
                Map<String, Object> mv = Movements.get(Util.str(m, Keys.MOVEMENT));
                if (mv == null) continue;
                Map<String, Object> o = Util.obj(Keys.MOVEMENT, Util.str(mv, Keys.ID), Keys.NAME, Util.str(mv, Keys.NAME));
                for (String k : List.of("speed", "amount")) if (m.get(k) != null) o.put(k, m.get(k));
                moves.add(o);
                said.add("“" + Util.str(mv, Keys.NAME) + "”");
            }
            Map<String, Object> o = Util.obj(Keys.ELEMENT, Util.str(b, Keys.ID), Keys.NAME, Util.str(b, Keys.NAME), Keys.MOTION, Util.str(b, Keys.MOTION), Keys.VALUES, values,
                    Keys.PICTURE, img == null ? null : Util.obj(Keys.ID, Util.str(img, Keys.ID), Keys.NAME, Util.str(img, Keys.NAME), Keys.FILE, "user-data/" + Util.str(img, Keys.FILE)),
                    TemplateKeys.INSTRUCTION, TemplateSpec.fill(b, values) + (img == null ? " (No picture is set yet, so it isn't drawn.)" : " Its picture: “" + Util.str(img, Keys.NAME) + "”.")
                            + (said.isEmpty() ? "" : " Its parts (a rigged picture) do " + String.join(", ", said) + " all the time, each copy a little out of step."));
            if (!moves.isEmpty()) o.put(Keys.MOVES, moves);
            out.add(o);
        }
        return out;
    }
    public static String elementsText(List<Object> els) {
        StringBuilder sb = new StringBuilder();
        for (Object o : els) sb.append(Util.str(Util.map(o), TemplateKeys.INSTRUCTION)).append('\n');
        return sb.toString().strip();
    }

    /** Background elements (2026-12-01): [{element: a BG elements block (id or name), image?: a Catalog → Images id,
     *  settings?: {that block's settings}, note?}], at most 8; problem, or null. */
    public static final int MAX_ELEMENTS = pixelstudios.config.Limits.value("template-elements");   // configs/lists/limits.json
    /** The movements a rigged element's parts do (2026-12-01): [{movement: a Catalog → Movements id, speed?, amount?}]. */
    public static final int MAX_ELEMENT_MOVES = pixelstudios.config.Limits.value("element-movements");

    /** Is this element (the same element with the same picture) in the list? */
    public static boolean sameEl(List<Map<String, Object>> list, Map<String, Object> e) {
        for (Map<String, Object> x : list) if (Util.str(x, Keys.ELEMENT).equals(Util.str(e, Keys.ELEMENT)) && Util.str(x, Keys.IMAGE).equals(Util.str(e, Keys.IMAGE))) return true;
        return false;
    }
}
