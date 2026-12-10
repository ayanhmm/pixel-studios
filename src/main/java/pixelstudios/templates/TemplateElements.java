package pixelstudios.templates;

import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.U;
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
        String el = TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get("element")), im = U.str(e, "image");
        for (Map<String, Object> o : java.util.Arrays.asList(reel, project))
            if (o != null) for (Map<String, Object> x : U.maps(o.get("elements")))
                if (U.str(x, "element").equals(el) && U.str(x, "image").equals(im)) return true;
        return false;
    }
    public static String sfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 12) return "sfx is a list of at most 12 sounds {audio, when, offset?, volume?}";
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, offset?, volume?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "offset", "volume").contains(k)) return "a sound has audio, when, offset and volume";
            if (!Store.AUDIO.containsKey(U.str(x, "audio"))) return "no sound '" + U.str(x, "audio") + "' in Catalog → Audios";
            if (!SoundMoments.SFX_WHEN.matcher(U.str(x, "when")).matches()) return "a sound's when is start, end, text, word:first|last|<n>, enter|in|exit|path|pathend:characters.<n>|things.<n>, or action|actionend:characters.<n>.<k>|things.<n>.<k>";
            for (String k : List.of("offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (!Ranges.inRange(x.get("offset"), -5, 30) || !Ranges.inRange(x.get("volume"), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    public static String elementsError(Object v) { return elementsError(v, MAX_ELEMENTS, false); }
    public static String elementsError(Object v, int max, boolean named) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > max) return "elements is a list of at most " + max + " background elements {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
        int i = 0;
        List<String> keys = named ? List.of("name", "element", "image", "settings", "moves", "note") : List.of("element", "image", "settings", "moves", "note", "carry", "variant");   // carry: across cuts (2026-12-01); variant: only while the place shows it (2026-12-03)
        for (Object o : U.list(v)) {
            i++;
            if (!(o instanceof Map)) return "each element is {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!keys.contains(k)) return "element " + i + ": it has " + String.join(", ", keys) + ", not " + k;
            if (named && (!(x.get("name") instanceof String) || U.str(x, "name").isBlank() || U.str(x, "name").length() > 80)) return "element " + i + ": give it a name (at most 80 characters)";
            if (x.get("carry") != null && !List.of("place", "any", "never").contains(String.valueOf(x.get("carry")))) return "element " + i + ": carry is place, any or never";
            if (x.get("moves") != null) {
                if (!(x.get("moves") instanceof List) || U.list(x.get("moves")).size() > MAX_ELEMENT_MOVES) return "element " + i + ": moves is a list of at most " + MAX_ELEMENT_MOVES + " movements {movement, speed?, amount?}";
                for (Object mo : U.list(x.get("moves"))) {
                    if (!(mo instanceof Map)) return "element " + i + ": each move is {movement, speed?, amount?}";
                    Map<String, Object> m = U.map(mo);
                    for (String k : m.keySet()) if (!List.of("movement", "speed", "amount").contains(k)) return "element " + i + ": a move has movement, speed and amount, not " + k;
                    if (Movements.get(U.str(m, "movement")) == null) return "element " + i + ": no movement '" + U.str(m, "movement") + "' in Catalog → Templates → Movements";
                    String badSA = Movements.speedAmountError(m, " (1 = as built)");
                    if (badSA != null) return "element " + i + ": " + badSA;
                }
            }
            String id = TemplateNeeds.resolveBlock(Templates.ELEMENT, x.get("element"));
            if (id == null) return "element " + i + ": no BG elements block “" + x.get("element") + "” (Catalog → Template blocks → BG elements)";
            if (U.truthy(x, "image") && !Store.IMAGES.containsKey(U.str(x, "image"))) return "element " + i + ": no picture '" + U.str(x, "image") + "' in Catalog → Images";
            if (x.get("settings") != null && !(x.get("settings") instanceof Map)) return "element " + i + ": settings is {key: value}";
            String bad = TemplateSettingsChecks.valuesError(Templates.block(id), U.map(x.get("settings")));
            if (bad != null) return "element " + i + ": " + bad;
            if (U.str(x, "note").length() > 300) return "element " + i + ": a note is at most 300 characters";
        }
        return null;
    }
    /** The elements as saved: block names made ids, empty settings left out. */
    public static List<Object> elementsClean(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> e = U.obj("element", TemplateNeeds.resolveBlock(Templates.ELEMENT, x.get("element")));
            if (U.truthy(x, "image")) e.put("image", U.str(x, "image"));
            if (!U.map(x.get("settings")).isEmpty()) e.put("settings", new LinkedHashMap<>(U.map(x.get("settings"))));
            if (U.truthy(x, "note")) e.put("note", U.str(x, "note").strip());
            if (List.of("any", "never").contains(U.str(x, "carry"))) e.put("carry", U.str(x, "carry"));   // across cuts ("place", the default, left out)
            if (U.truthy(x, "variant")) e.put("variant", U.str(x, "variant"));   // (2026-12-03) only while the scene's place shows that variant
            if (!U.list(x.get("moves")).isEmpty()) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : U.maps(x.get("moves"))) {
                    Map<String, Object> mm = U.obj("movement", U.str(m, "movement"));
                    for (String k : List.of("speed", "amount")) if (m.get(k) instanceof Number n && n.doubleValue() != 1) mm.put(k, n);
                    ms.add(mm);
                }
                e.put("moves", ms);
            }
            if (U.truthy(x, "name")) { Map<String, Object> named = U.obj("name", U.str(x, "name").strip()); named.putAll(e); e = named; }
            out.add(e);
        }
        return out;
    }
    /** Each element as a renderer needs it: its action (block), values, picture and filled instruction. */
    public static List<Object> elementsSpec(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> b = Templates.block(U.str(x, "element"));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : U.maps(b.get("settings"))) values.put(U.str(s, "key"), s.get("default"));
            values.putAll(U.map(x.get("settings")));
            Map<String, Object> img = Store.IMAGES.get(U.str(x, "image"));
            List<Object> moves = new ArrayList<>();
            List<String> said = new ArrayList<>();
            for (Map<String, Object> m : U.maps(x.get("moves"))) {
                Map<String, Object> mv = Movements.get(U.str(m, "movement"));
                if (mv == null) continue;
                Map<String, Object> o = U.obj("movement", U.str(mv, "id"), "name", U.str(mv, "name"));
                for (String k : List.of("speed", "amount")) if (m.get(k) != null) o.put(k, m.get(k));
                moves.add(o);
                said.add("“" + U.str(mv, "name") + "”");
            }
            Map<String, Object> o = U.obj("element", U.str(b, "id"), "name", U.str(b, "name"), "motion", U.str(b, "motion"), "values", values,
                    "picture", img == null ? null : U.obj("id", U.str(img, "id"), "name", U.str(img, "name"), "file", "user-data/" + U.str(img, "file")),
                    "instruction", TemplateSpec.fill(b, values) + (img == null ? " (No picture is set yet, so it isn't drawn.)" : " Its picture: “" + U.str(img, "name") + "”.")
                            + (said.isEmpty() ? "" : " Its parts (a rigged picture) do " + String.join(", ", said) + " all the time, each copy a little out of step."));
            if (!moves.isEmpty()) o.put("moves", moves);
            out.add(o);
        }
        return out;
    }
    public static String elementsText(List<Object> els) {
        StringBuilder sb = new StringBuilder();
        for (Object o : els) sb.append(U.str(U.map(o), "instruction")).append('\n');
        return sb.toString().strip();
    }

    /** Background elements (2026-12-01): [{element: a BG elements block (id or name), image?: a Catalog → Images id,
     *  settings?: {that block's settings}, note?}], at most 8; problem, or null. */
    public static final int MAX_ELEMENTS = 8;
    /** The movements a rigged element's parts do (2026-12-01): [{movement: a Catalog → Movements id, speed?, amount?}]. */
    public static final int MAX_ELEMENT_MOVES = 4;

    /** Is this element (the same element with the same picture) in the list? */
    public static boolean sameEl(List<Map<String, Object>> list, Map<String, Object> e) {
        for (Map<String, Object> x : list) if (U.str(x, "element").equals(U.str(e, "element")) && U.str(x, "image").equals(U.str(e, "image"))) return true;
        return false;
    }
}
