package pixelstudios.addons.covermaker.service;

import pixelstudios.addons.covermaker.api.CoverMakerKeys;
import pixelstudios.addons.covermaker.validation.CoverValidator;
import pixelstudios.catalog.Story;
import pixelstudios.store.Records;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A video's cover designs as a video document writes them, and back. */
public final class VideoCoverDocument {
    private VideoCoverDocument() {}

    /** In a video document: a character's pic and the place as the picture's name, the scene as its number (1, 2…). */
    public static Object out(String field, Object v, Map<String, Object> reel) {
        if (field.equals("covers") && v instanceof List<?> l) { List<Object> out = new ArrayList<>(); for (Object o : l) out.add(out("cover", o, reel)); return out; }
        if (!field.equals("cover") || !(v instanceof Map)) return v;
        Map<String, Object> c = Json.copy(Util.map(v));
        for (Map<String, Object> ch : Util.maps(Util.map(c.get(Keys.LAYOUT)).get(CoverMakerKeys.CHARS))) if (ch.get(CoverMakerKeys.PIC) != null) {
            Map<String, Object> it = Story.item(reel, Util.str(ch, CoverMakerKeys.PIC));
            if (it != null) ch.put(CoverMakerKeys.PIC, Util.str(it, Keys.NAME)); else { ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); }
        }
        if (c.get(Keys.PLACE) != null) { Map<String, Object> it = Story.item(reel, Util.str(c, Keys.PLACE)); if (it != null) c.put(Keys.PLACE, Util.str(it, Keys.NAME)); else c.remove(Keys.PLACE); }
        Map<String, Object> sc = Util.map(c.get(Keys.SCENE));
        if (!sc.isEmpty()) {
            List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
            int k = 0; while (k < clips.size() && !Util.str(clips.get(k), Keys.ID).equals(Util.str(sc, Keys.CLIP))) k++;
            if (k < clips.size()) sc.put(Keys.CLIP, (long) (k + 1)); else sc.remove(Keys.CLIP);
        }
        return c;
    }
    /** Back from a document: names to this video's pictures (its own or its project's), numbers to its scenes (an id that is
     *  one already is kept). What can't be found is left out with a note; a cover that's wrong is left out whole. */
    public static Object in(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        if (field.equals("covers")) {
            if (!(v instanceof List<?> l)) { if (v != null) problems.add("covers is a list of covers: left out"); return null; }
            List<Object> out = new ArrayList<>();
            for (Object o : l) { if (out.size() >= 10) { problems.add("covers: only the first 10 are kept"); break; } Object x = in("cover", o, reel, sceneIds, checking, problems); if (x != null && !Util.str(Util.map(x), Keys.NAME).isBlank()) out.add(x); else if (x != null) problems.add("covers: one has no name: left out"); }
            return out.isEmpty() ? null : out;
        }
        if (!field.equals("cover") || !(v instanceof Map)) { if (field.equals("cover") && v != null) problems.add("cover is {way, size, layout, …}: left out"); return field.equals("cover") && v != null ? null : v; }
        Map<String, Object> c = Json.copy(Util.map(v));
        java.util.function.Function<Object, String> pic = (ref) -> {
            String r = String.valueOf(ref).strip();
            if (Story.item(reel, r) != null) return r;
            for (Map<String, Object> owner : List.of(reel, Records.project(reel))) for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.NAME).equalsIgnoreCase(r)) return Util.str(x, Keys.ID);
            return null;
        };
        int n = 0;
        for (Map<String, Object> ch : Util.maps(Util.map(c.get(Keys.LAYOUT)).get(CoverMakerKeys.CHARS))) {
            n++;
            if (ch.get(CoverMakerKeys.PIC) == null) continue;
            if (!(ch.get(CoverMakerKeys.PIC) instanceof String r) || r.isBlank() || r.length() > 80) { problems.add("cover: character " + n + "'s pic is a picture's name: left empty"); ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); continue; }
            String id = pic.apply(r);
            if (id != null) ch.put(CoverMakerKeys.PIC, id);
            else if (checking) ch.put(CoverMakerKeys.PIC, "pending");   // (a picture this document adds isn't made yet)
            else { problems.add("cover: this video has no picture called “" + r + "”: character " + n + " is left empty"); ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); }
        }
        if (c.get(Keys.PLACE) != null) {
            String id = c.get(Keys.PLACE) instanceof String r && !r.isBlank() && r.length() <= 80 ? pic.apply(r) : null;
            if (id != null) c.put(Keys.PLACE, id); else if (checking && c.get(Keys.PLACE) instanceof String) c.put(Keys.PLACE, "pending");
            else { problems.add("cover: no place picture called “" + c.get(Keys.PLACE) + "”: left out (the first scene's place is used)"); c.remove(Keys.PLACE); }
        }
        Map<String, Object> sc = Util.map(c.get(Keys.SCENE));
        if (!sc.isEmpty() && sc.get(Keys.CLIP) != null) {
            Object k = sc.get(Keys.CLIP);
            String id = k instanceof Number num && num.doubleValue() == Math.rint(num.doubleValue()) && num.intValue() >= 1 && num.intValue() <= sceneIds.size() ? sceneIds.get(num.intValue() - 1)
                : k instanceof String s0 && Util.maps(reel.get(Keys.CLIPS)).stream().anyMatch(x -> Util.str(x, Keys.ID).equals(s0)) ? s0 : null;
            if (id != null) sc.put(Keys.CLIP, id);
            else if (checking && k instanceof Number num && num.intValue() >= 1) sc.put(Keys.CLIP, "pending");
            else { problems.add("cover: scene " + k + " isn't one of this video's scenes: the cover is left out"); return null; }
        }
        String bad = CoverValidator.coverError(c);
        if (bad != null) { problems.add("Cover: " + bad + ": left out (the video keeps the cover design it had)"); return null; }
        return c;
    }
}
