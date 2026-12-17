package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Rigged pictures and their movements. */
public final class LibraryRigs {
    // ------------------------------------------------------------ rigged pictures (2026-11-30)
    /** When a picture is added: an SVG drawing with named parts (ps-head, ps-arm-l…) is rigged, and tagged "rigged", so
     *  a filter or an agent finds it. (A tag added by hand later is checked in POST /images/<id>.) True when it changed. */
    public static boolean syncRig(Map<String, Object> e) {
        boolean changed = false;
        if (Util.str(e, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") && Util.str(e, Keys.LOTTIE).isEmpty()) {
            List<String> rig;
            try { rig = Images.rigParts(Files.readString(Config.ud().resolve(Util.str(e, Keys.FILE)))); } catch (IOException | RuntimeException x) { rig = null; }
            if (rig != null) {
                if (rig.isEmpty() && e.containsKey(Keys.RIG)) { e.remove(Keys.RIG); changed = true; }
                else if (!rig.isEmpty() && !rig.equals(Util.list(e.get(Keys.RIG)))) { e.put(Keys.RIG, new ArrayList<Object>(rig)); changed = true; }
            }
        }
        List<Object> tags = new ArrayList<>(Util.list(e.get(Keys.TAGS)));
        boolean rigged = !Util.list(e.get(Keys.RIG)).isEmpty(), has = tags.contains("rigged");
        if (rigged && !has && tags.size() < 12) { tags.add("rigged"); e.put(Keys.TAGS, tags); changed = true; }
        if (!rigged && has) { tags.remove(CatalogKeys.RIGGED); e.put(Keys.TAGS, tags); changed = true; }
        return changed;
    }


    /** What a rigged picture does in scenes, as the owner set it (✎ Edit → Movements): {moves: {<action>: {on?, speed?,
     *  amount?, part?, note?}}, custom: [{name, part, kind, amount?, speed?, note?}]}. Built-in actions: talk, blink,
     *  nod, wave, walk, idle (a part's own loop: tail, wings…). A custom move loops a part all through the scene. */


    /** Why these Movements can't be a picture's of this type (Movements.pictureType), or null. */
    public static String movesError(Object v, String pictureType) {
        String bad = movesError(v);
        if (bad != null || v == null) return bad;
        Map<String, Object> m = Util.map(v);
        if (m.get(Keys.POSE) != null) { String badP = Poses.pickError(m.get(Keys.POSE), pictureType); if (badP != null) return "moves.pose: " + badP + "."; }   // (2026-12-09) a pose from Catalog → Templates → Poses
        if (Util.map(m.get(Keys.MOVES)).isEmpty() && Util.list(m.get(Keys.CUSTOM)).isEmpty()) return null;
        if (pictureType.isEmpty()) return "This picture isn't rigged (it has no named parts), so it does no movements.";
        for (Object o : Util.list(m.get(Keys.CUSTOM))) {
            Map<String, Object> c = Util.map(o), mv = c.containsKey(Keys.MOVEMENT) ? Movements.get(Util.str(c, Keys.MOVEMENT)) : null;
            String noTip = Movements.typeTurnError(c.get(Keys.STEPS), pictureType);   // (2026-12-09) a drawn picture's own steps can't tip forward
            if (noTip != null) return noTip + ".";
            if (mv == null) continue;
            String wrong = Movements.typeError(mv, pictureType);
            if (wrong != null) return wrong + ".";
        }
        for (Object a : Util.map(m.get(Keys.MOVES)).values()) { String noTip = Movements.typeTurnError(Util.map(a).get(Keys.STEPS), pictureType); if (noTip != null) return noTip + "."; }
        return null;
    }

    public static String movesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "moves must be {moves: {action: {…}}, custom: [...]}";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("moves", "custom", "pose").contains(k)) return "moves: unknown part '" + k + "' (moves, custom, pose)";
        for (var e : Util.map(m.get(Keys.MOVES)).entrySet()) {
            if (!Movements.ACTIONS.contains(e.getKey())) return "moves: '" + e.getKey() + "' isn't one of " + Movements.ACTIONS;
            String bad = moveError(Util.map(e.getValue()), false);
            if (bad != null) return "moves." + e.getKey() + ": " + bad;
            if (Util.map(e.getValue()).get(Keys.STEPS) != null) { String badS = Movements.stepsError(Util.map(e.getValue()).get(Keys.STEPS)); if (badS != null) return "moves." + e.getKey() + " (its own way): " + badS; }
        }
        if (m.get(Keys.CUSTOM) != null && !(m.get(Keys.CUSTOM) instanceof List)) return "moves.custom must be a list";
        if (Util.list(m.get(Keys.CUSTOM)).size() > 60) return "at most 60 moves of your own (a scene's elements' and its timeline's included)";
        for (Object o : Util.list(m.get(Keys.CUSTOM))) {
            Map<String, Object> c = Util.map(o);
            if (c.containsKey(Keys.MOVEMENT)) {   // one of Catalog → Templates → Movements
                Map<String, Object> mv = Movements.get(Util.str(c, Keys.MOVEMENT));
                if (mv == null) return "there's no movement '" + Util.str(c, Keys.MOVEMENT) + "' in Catalog → Templates → Movements";
                if (Util.truthy(mv, Keys.ACTION)) return "“" + Util.str(mv, Keys.NAME) + "” is one of the built-in actions: set it in moves." + Util.str(mv, Keys.ACTION);
                if (c.get(Keys.STEPS) != null) { String badS = Movements.stepsError(c.get(Keys.STEPS)); if (badS != null) return Util.str(mv, Keys.NAME) + " (its own way): " + badS; }
                String bad = moveError(c, true);
                if (bad != null) return Util.str(mv, Keys.NAME) + ": " + bad;
                continue;
            }
            if (Util.str(c, Keys.NAME).isBlank() || Util.str(c, Keys.NAME).length() > 40) return "each move of your own needs a name of at most 40 characters (or a movement from the catalog)";
            if (!Movements.KINDS.contains(Util.str(c, Keys.KIND))) return "a move's kind is one of " + Movements.KINDS;
            if (!Util.str(c, Keys.PART).matches(Movements.PART_RE)) return "a move names one of the drawing's parts (e.g. tail, arm-l)";
            String bad = moveError(c, true);
            if (bad != null) return Util.str(c, Keys.NAME) + ": " + bad;
        }
        return null;
    }
    /** A movement's sounds (2026-12-01): [{audio, when: start | each | end, every?: 1–20, offset?: -5–30 s, volume?: 0–300}], at most 4. */
    static String moveSfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || Util.list(v).size() > 4) return "sfx is a list of at most 4 sounds {audio, when, every?, offset?, volume?}";
        for (Object o : Util.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, every?, offset?, volume?}";
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "every", "offset", "volume").contains(k)) return "a sound has audio, when, every, offset and volume";
            if (!Store.AUDIO.containsKey(Util.str(x, Keys.AUDIO))) return "no sound '" + Util.str(x, Keys.AUDIO) + "' in Catalog → Audios";
            if (!List.of("start", "each", "end").contains(Util.str(x, Keys.WHEN))) return "a sound's when is start, each (each time it repeats) or end";
            for (String k : List.of("every", "offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (x.get(Keys.EVERY) != null && (Util.num(x, Keys.EVERY) < 1 || Util.num(x, Keys.EVERY) > 20 || Util.num(x, Keys.EVERY) != Math.floor(Util.num(x, Keys.EVERY)))) return "every is a whole number 1–20";
            if (!Ranges.inRange(x.get(Keys.OFFSET), -5, 30) || !Ranges.inRange(x.get(Keys.VOLUME), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    private static String moveError(Map<String, Object> x, boolean custom) {
        for (String k : x.keySet()) if (!List.of("on", "speed", "amount", "part", "note", "name", "kind", "when", "movement", "steps", "sfx", "once", "element", "from", "to", "after").contains(k)) return "unknown setting '" + k + "'";
        // (2026-12-01) a scene's moving element (its parts are named e1-wing-l…), and the scene timeline: from (s), to (s;
        // none = until the end) or after another timeline entry (its number, from 0)
        if (x.get(Keys.ELEMENT) != null && !Util.str(x, Keys.ELEMENT).matches("e[0-9]{1,2}")) return "element is one of the scene's elements (e1, e2…)";
        if (!custom && (x.get(Keys.ELEMENT) != null || x.get(Keys.FROM) != null || x.get(Keys.TO) != null || x.get(Keys.AFTER) != null)) return "element, from, to and after are for a picture's own moves";
        for (String k : List.of("from", "to")) if (x.get(k) != null && (!(x.get(k) instanceof Number) || Util.num(x, k) < 0 || Util.num(x, k) > 600)) return k + " is a number of seconds, 0–600";
        if (x.get(Keys.TO) != null && x.get(Keys.FROM) == null) return "to needs a from";
        if (x.get(Keys.TO) != null && Util.num(x, Keys.TO) <= Util.num(x, Keys.FROM)) return "to comes after from";
        if (x.get(Keys.AFTER) != null && (!(x.get(Keys.AFTER) instanceof Number) || Util.num(x, Keys.AFTER) < 0 || Util.num(x, Keys.AFTER) > 59 || Util.num(x, Keys.AFTER) != Math.floor(Util.num(x, Keys.AFTER)))) return "after is the number of another timeline entry (0–59)";
        if (x.get(Keys.ONCE) != null && !(x.get(Keys.ONCE) instanceof Boolean)) return "once is true or false";
        String badSfx = moveSfxError(x.get(Keys.SFX));
        if (badSfx != null) return badSfx;
        if (x.get(Keys.ON) != null && !(x.get(Keys.ON) instanceof Boolean)) return "on is true or false";
        String badSA = Movements.speedAmountError(x, " (1 = as built)");
        if (badSA != null) return badSA;
        if (x.get(Keys.PART) != null && !Util.str(x, Keys.PART).matches(Movements.PART_RE)) return "part is one of the drawing's parts";
        if (Util.str(x, Keys.NOTE).length() > 300) return "a note is at most 300 characters";
        if (custom && x.get(Keys.WHEN) != null && !Movements.WHEN.contains(Util.str(x, Keys.WHEN))) return "when is always, talking or still";
        return null;
    }

    /** The owner's tabs of Catalog → Images, Audios or Videos (beside "All …"): [{id, name, tags?, any?, q?, kind?}], each
     *  a filter on top of all of them. Kept in user-data/media/image-tabs.json, audio-tabs.json and video-tabs.json. */
    public static final Map<String, String> TAB_FILES = Map.of("images", "image-tabs.json", "audio", "audio-tabs.json", "videos", "video-tabs.json");
    public static final Map<String, List<String>> TAB_KINDS = Map.of("images", List.of("picture", "svg", "lottie"), "audio", List.of("music", "effect", "voice"), "videos", List.of());
}
