package pixelstudios.videos;

import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.VariantParts;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-29, the owner: "a warning before you compile, if a scene uses a movement that the chosen variant can't do") The movements of one
 * scene's characters and things that need a part the shown variant hasn't, though another variant of the same picture has it: the one it
 * starts with (its own pick, else as the scene before ended, else its card's, else the default) and each one it changes to. Only drawn
 * pictures with variants; the small loops a picture has by itself (blinking, a wagging tail) say nothing, a speaker with no mouth does.
 */
final class VariantMovementWarnings {
    private VariantMovementWarnings() {}

    /** One thing that plays: its name in words ("the movement “Wave”") and the parts of its steps. */
    private record Plays(String name, Set<String> parts) {}

    /** Its warnings for one scene (WarningList.warn of "movement-cant-play"; words in the list). clip: as saved; tpl: the template it uses. */
    static List<Map<String, Object>> of(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> tpl) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> pics = Util.map(clip.get(Keys.IMAGES)), cast = Util.map(clip.get(Keys.CAST) != null ? clip.get(Keys.CAST) : tpl.get(Keys.CAST));
        int need = Util.map(tpl.get(Keys.NEEDS)).get(Keys.CHARACTERS) instanceof Number n ? n.intValue() : 0;   // the template shows no more than these
        slots(reel, clip, pics, "characters", need, Util.maps(cast.get(Keys.CHARACTERS)), out);
        slots(reel, clip, pics, "things", Integer.MAX_VALUE, Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS)), out);
        return out;
    }

    private static void slots(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> pics, String kind, int most, List<Map<String, Object>> members, List<Map<String, Object>> out) {
        List<Object> ids = Util.list(pics.get(kind));
        for (int i = 0; i < Math.min(ids.size(), most); i++) {
            String pic = String.valueOf(ids.get(i)), key = kind + "." + i;
            Map<String, Object> img = Variants.imageOf(reel, pic);
            if (img == null || Util.truthy(img, Keys.MODEL) || Variants.list(img).isEmpty()) continue;
            Map<String, Object> layer = Util.map(Util.map(pics.get(Keys.LAYERS)).get(key)), member = i < members.size() ? members.get(i) : Map.of();
            if (Util.truthy(layer, "hide")) continue;
            boolean talks = kind.equals("characters") && Boolean.TRUE.equals(layer.get("talks") != null ? layer.get("talks") : member.get("talks"))
                    && (Util.truthy(clip, Keys.VOICE) || !Util.str(clip, Keys.NARRATION).isBlank());
            Set<String> shown = new LinkedHashSet<>();
            String first = startsAs(reel, clip, pic, key, img);
            shown.add(first);
            for (Map<String, Object> w : switches(img, pics, key)) shown.add(Util.str(w, Keys.TO));
            for (String id : shown) variant(img, Variants.find(img, id), !id.equals(first), member, talks, out);
        }
    }

    private static void variant(Map<String, Object> img, Map<String, Object> v, boolean later, Map<String, Object> member, boolean talks, List<Map<String, Object>> out) {
        if (v == null || Util.truthy(v, Keys.MODEL)) return;
        List<Object> have = Util.list(v.get(Keys.RIG));
        Set<String> all = new LinkedHashSet<>();
        for (Object p : Util.list(img.get(Keys.RIG))) all.add(String.valueOf(p));
        for (Map<String, Object> x : Variants.list(img)) for (Object p : Util.list(x.get(Keys.RIG))) all.add(String.valueOf(p));
        List<Plays> plays = new ArrayList<>();
        for (Object id : Util.list(member.get(Keys.MOVES))) add(plays, movement(img, Util.obj(Keys.MOVEMENT, id)));
        for (String phase : List.of("enter", "exit", "path")) for (Object id : Util.list(Util.map(member.get(phase)).get(Keys.MOVES))) add(plays, movement(img, Util.obj(Keys.MOVEMENT, id)));
        for (Map<String, Object> a : Util.maps(member.get(Keys.ACTIONS))) add(plays, movement(img, Util.obj(Keys.MOVEMENT, a.get(Keys.MOVE))));
        Map<String, Object> own = Util.map(v.get(Keys.MOVES) != null ? v.get(Keys.MOVES) : img.get(Keys.MOVES));   // the picture's, or this variant's own
        for (Map<String, Object> c : Util.maps(own.get(Keys.CUSTOM))) if (!Boolean.FALSE.equals(c.get(Keys.ON)) && c.get(Keys.ELEMENT) == null) add(plays, movement(img, c));
        Object pose = member.get("pose") != null ? member.get("pose") : own.get("pose");
        Map<String, Object> q = pose instanceof String s && !s.isBlank() ? Poses.get(s) : null;
        if (q != null && !"3d".equals(q.get(Keys.TYPE))) add(plays, new Plays("the pose “" + Util.str(q, Keys.NAME) + "”", parts(Util.maps(q.get("joints")))));
        if (talks && !Boolean.FALSE.equals(Util.map(Util.map(own.get(Keys.MOVES)).get("talk")).get(Keys.ON))) add(plays, new Plays("talking", new LinkedHashSet<>(List.of("mouth"))));
        Set<String> said = new LinkedHashSet<>();
        for (Plays p : plays) {
            List<String> lacks = p.parts().stream().filter(x -> !has(have, x) && has(all, x)).toList();
            if (lacks.isEmpty() || !said.add(p.name())) continue;
            boolean none = p.parts().stream().noneMatch(x -> x.equals("whole") || has(have, x));
            String form = (p.name().equals("talking") ? "talks" : none ? "wont_play" : "partly") + (later ? "_later" : "");
            out.add(pixelstudios.catalog.WarningList.warn("movement-cant-play", form, "picture", Util.str(img, Keys.NAME), "variant", Util.str(v, Keys.NAME),
                    "parts", VariantParts.anyOf(VariantParts.words(lacks, have)), "movement", p.name()));
        }
    }

    private static void add(List<Plays> to, Plays p) { if (p != null && !p.parts().isEmpty()) to.add(p); }

    /** A part, or for one with positions (mouth, eyes) any of them. */
    private static boolean has(java.util.Collection<?> parts, String p) {
        return parts.contains(p) || parts.stream().anyMatch(x -> List.of("mouth", "eyes", "brows").contains(p) && String.valueOf(x).startsWith(p + "-"));
    }

    private static Set<String> parts(List<Map<String, Object>> steps) {
        Set<String> out = new LinkedHashSet<>();
        boolean face = steps.stream().anyMatch(s -> Util.str(s, Keys.KIND).equals("show"));
        for (Map<String, Object> s : steps) {
            String p = Util.str(s, Keys.PART);
            if (!p.isBlank() && !p.startsWith("f-") && !(face && p.startsWith("fingers-"))) out.add(p);   // (extras, as in the page's moveFitsAll)
        }
        return out;
    }

    /** A picture's own entry or a member's movement, with the steps this picture would play; null when there's nothing to say about it. */
    private static Plays movement(Map<String, Object> img, Map<String, Object> c) {
        Map<String, Object> m = Util.truthy(c, Keys.MOVEMENT) ? Movements.get(Util.str(c, Keys.MOVEMENT)) : null;
        if (Util.truthy(c, Keys.MOVEMENT) && (m == null || Util.truthy(m, Keys.ACTION) || Util.truthy(m, CatalogKeys.LOOSE) || "3d".equals(m.get(Keys.TYPE)))) return null;
        List<Map<String, Object>> steps = Util.maps(c.get(Keys.STEPS));
        if (steps.isEmpty() && m != null) {
            steps = Util.maps(m.get(Keys.STEPS));
            for (Map<String, Object> w : Util.maps(m.get(Keys.VARIANTS)))   // its way for a kind of picture (an animal's walk)
                if (!Util.list(w.get(Keys.TAGS)).isEmpty() && Util.list(img.get(Keys.TAGS)).containsAll(Util.list(w.get(Keys.TAGS)))) { steps = Util.maps(w.get(Keys.STEPS)); break; }
        }
        if (steps.isEmpty() && Util.truthy(c, Keys.PART)) steps = List.of(c);
        String name = m != null ? Util.str(m, Keys.NAME) : Util.str(c, Keys.NAME);
        return new Plays(name.isBlank() ? "a movement of its own" : "the movement “" + name + "”", parts(steps));
    }

    /** The changes of one picture: its own and the whole scene's (by name), in the order given. */
    private static List<Map<String, Object>> switches(Map<String, Object> img, Map<String, Object> pics, String key) {
        List<Map<String, Object>> out = new ArrayList<>(Util.maps(Util.map(Util.map(pics.get(Keys.VARIANTS)).get(key)).get(Keys.SWITCH)));
        for (Map<String, Object> w : Util.maps(Util.map(Util.map(pics.get(Keys.VARIANTS)).get("all")).get(Keys.SWITCH))) {
            Map<String, Object> f = Variants.find(img, Util.str(w, Keys.TO));
            if (f != null) { Map<String, Object> x = new LinkedHashMap<>(w); x.put(Keys.TO, Util.str(f, Keys.ID)); out.add(x); }
        }
        return out;
    }

    /** The variant a scene starts with, as the page shows it (editors/variants.js, carriedVariant). */
    private static String startsAs(Map<String, Object> reel, Map<String, Object> clip, String pic, String key, Map<String, Object> img) {
        String own = Util.str(Util.map(Util.map(Util.map(clip.get(Keys.IMAGES)).get(Keys.VARIANTS)).get(key)), Keys.USE);
        if (!own.isBlank()) return own;
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS)).stream().filter(x -> !Util.truthy(Util.map(x.get(Keys.EDIT)), Keys.SKIP)).toList();
        int at = 0;
        while (at < clips.size() && !Util.str(clips.get(at), Keys.ID).equals(Util.str(clip, Keys.ID))) at++;
        for (int i = Math.min(at, clips.size()) - 1; i >= 0; i--) {   // the scene before, and on back while it only carried it in too
            Map<String, Object> pics = Util.map(clips.get(i).get(Keys.IMAGES));
            String k = slot(pics, pic);
            if (k.isEmpty()) break;
            List<Map<String, Object>> sw = switches(img, pics, k);
            if (!sw.isEmpty()) return Util.str(sw.stream().filter(w -> Util.str(w, Keys.WHEN).equals("end")).findFirst().orElse(sw.get(sw.size() - 1)), Keys.TO);
            String use = Util.str(Util.map(Util.map(pics.get(Keys.VARIANTS)).get(k)), Keys.USE);
            if (!use.isBlank()) return use;
        }
        Map<String, Object> card = Story.item(reel, pic);
        return card != null && Util.truthy(card, Keys.VARIANT) ? Util.str(card, Keys.VARIANT) : Variants.defaultName(img);
    }

    private static String slot(Map<String, Object> pics, String pic) {
        if (Util.str(pics, Keys.PLACE).equals(pic)) return "place";
        for (String kind : List.of("characters", "things")) { int i = Util.list(pics.get(kind)).indexOf(pic); if (i >= 0) return kind + "." + i; }
        return "";
    }
}
