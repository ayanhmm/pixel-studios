package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A video as one JSON document. */
public final class ImportExport {
    // ------------------------------------------------------------ export

    public static Map<String, Object> export(Map<String, Object> reel) {
        Map<String, Object> d = Util.obj(Keys.FORMAT, Import.FORMAT, Keys.VERSION, (long) Import.VERSION, ImportKeys.EXPORTED, Util.stamp(), Keys.TITLE, Util.str(reel, Keys.TITLE), Keys.SCRIPT, pixelstudios.scenes.script.SceneScript.now(reel));
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : Import.SETUP) if (reel.get(k) != null && !"".equals(reel.get(k)))
            setup.put(k, k.equals("template") ? ImportRefs.tplName(Util.str(reel, k)) : k.equals("sound") ? ImportRefs.blockName(Util.str(reel, k)) : reel.get(k));
        d.put(Keys.SETUP, setup);
        List<Object> tpls = new ArrayList<>();
        for (Object t : Util.list(reel.get(Keys.TEMPLATES))) tpls.add(ImportRefs.tplName(String.valueOf(t)));
        d.put(Keys.TEMPLATES, tpls);
        List<Object> vids = new ArrayList<>();   // its Videos (Components → Videos), by name
        for (Map<String, Object> v : Cards.videos(reel)) {   // its video cards: name, notes and the Catalog video (by name)
            Map<String, Object> o = Util.obj(Keys.NAME, Util.str(v, Keys.NAME));
            if (Util.truthy(v, Keys.NOTES)) o.put(Keys.NOTES, Util.str(v, Keys.NOTES));
            if (Util.truthy(v, Keys.VIDEO)) o.put(Keys.VIDEO, ImportRefs.videoRef(Util.str(v, Keys.VIDEO)));
            if (v.get(Keys.GEN) instanceof Map) o.put(Keys.GEN, ImportRefs.genOut(v.get(Keys.GEN)));
            vids.add(o);
        }
        if (!vids.isEmpty()) d.put(Keys.VIDEOS, vids);
        if (!Util.list(reel.get(Keys.ELEMENTS)).isEmpty()) d.put(Keys.ELEMENTS, elementsOut(reel.get(Keys.ELEMENTS)));   // Components → Elements
        if (!Util.list(reel.get(Keys.VOICES)).isEmpty()) d.put(Keys.VOICES, reel.get(Keys.VOICES));   // (2026-12-02) Setup → Voice: its own voice cards, with their effects
        if (!Util.map(reel.get(Keys.EMOTIONS)).isEmpty()) d.put(Keys.EMOTIONS, reel.get(Keys.EMOTIONS));   // its own versions of dialogue deliveries
        for (String k : List.of("captions", "crop", "brand", "scenes_silent")) if (reel.get(k) != null) d.put(k, reel.get(k));
        for (String f : AddOnData.videoFields()) if (reel.get(f) != null) { Object o = AddOnData.videoFieldOut(f, reel.get(f), reel); if (o != null) d.put(f, o); }   // (2026-12-09) an add-on's own field (the cover maker's cover)
        Map<String, Object> bg = Util.map(reel.get(Keys.BACKGROUND_MUSIC));
        if (!bg.isEmpty()) { Map<String, Object> b = new LinkedHashMap<>(bg); b.remove(Keys.ID); b.put(Keys.TRACK, ImportRefs.audioRef(Util.str(bg, Keys.ID))); d.put(Keys.BACKGROUND_MUSIC, b); }
        Map<String, Object> au = Util.map(reel.get(Keys.AUDIO));
        if (!au.isEmpty()) {
            Map<String, Object> a = new LinkedHashMap<>(au);
            List<Object> ts = new ArrayList<>();
            for (Map<String, Object> t : Util.maps(au.get(Keys.TRACKS))) { Map<String, Object> x = new LinkedHashMap<>(t); x.remove(Keys.ID); x.put(Keys.TRACK, ImportRefs.audioRef(Util.str(t, Keys.ID))); ts.add(x); }
            a.put(Keys.TRACKS, ts);
            d.put(Keys.AUDIO, a);
        }
        List<Object> imgs = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(reel.get(Keys.IMAGES))) {
            Map<String, Object> o = Util.obj(Keys.NAME, Util.str(x, Keys.NAME), Keys.KIND, Util.str(x, Keys.KIND), Keys.NOTES, Util.str(x, Keys.NOTES));
            if (Util.truthy(x, Keys.LIBRARY) && Store.IMAGES.containsKey(Util.str(x, Keys.LIBRARY))) {
                o.put(Keys.PICTURE, ImportRefs.imageRef(Util.str(x, Keys.LIBRARY)));
                Map<String, Object> var = Variants.find(Store.IMAGES.get(Util.str(x, Keys.LIBRARY)), Util.str(x, Keys.VARIANT));   // (2026-12-03) the card's own variant
                if (var != null) o.put(Keys.VARIANT, Util.str(var, Keys.NAME));
            }
            if (x.get(Keys.GEN) instanceof Map) o.put(Keys.GEN, ImportRefs.genOut(x.get(Keys.GEN)));
            imgs.add(o);
        }
        d.put(Keys.IMAGES, imgs);
        List<Object> scenes = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            Map<String, Object> s = Util.obj(Keys.ID, Util.str(c, Keys.ID));
            for (String k : Import.SCENE) {
                if (k.equals("id") || c.get(k) == null || "".equals(c.get(k))) continue;
                Object v = c.get(k);
                if (k.equals("template")) v = ImportRefs.tplName(String.valueOf(v));
                else if (k.equals("overrides")) { Map<String, Object> o = new LinkedHashMap<>(); for (var e : Util.map(v).entrySet()) o.put(e.getKey(), ImportRefs.blockName(String.valueOf(e.getValue()))); v = o; }
                else if (k.equals("image_refs")) { List<Object> names = new ArrayList<>(); for (Object id : Util.list(v)) { Map<String, Object> x = Story.item(reel, String.valueOf(id)); if (x != null) names.add(Util.str(x, Keys.NAME)); } v = names; }
                else if (k.equals("images")) {
                    Map<String, Object> pics = new LinkedHashMap<>(Util.map(v));
                    if (Util.truthy(pics, Keys.PLACE)) pics.put(Keys.PLACE, ImportRefs.picRef(reel, Util.str(pics, Keys.PLACE)));
                    if (pics.get(Keys.VARIANTS) != null) pics.put(Keys.VARIANTS, variantsOut(reel, Util.map(c.get(Keys.IMAGES))));   // by name (2026-12-03)
                    for (String part : List.of("characters", "things")) if (pics.get(part) != null) { List<Object> l = new ArrayList<>(); for (Object id : Util.list(pics.get(part))) l.add(ImportRefs.picRef(reel, String.valueOf(id))); pics.put(part, l); }
                    v = pics;
                }
                else if (k.equals("elements")) v = elementsOut(v);   // its own background elements, by name
                else if (k.equals("voice_more")) {   // (2026-12-08) its voice pieces after the first, their audio by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : Util.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, ImportRefs.audioRef(Util.str(x, Keys.AUDIO))); l.add(o); }
                    v = l;
                }
                else if (k.equals("sfx")) {   // its sounds by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : Util.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, ImportRefs.audioRef(Util.str(x, Keys.AUDIO))); l.add(o); }
                    v = l;
                }
                else if (k.equals("emotion_sample")) v = ImportRefs.audioRef(String.valueOf(v));
                else if (k.equals("lines")) {   // (2027-01-01) a line's emotion recording by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : Util.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); if (Util.truthy(o, Keys.EMOTION_SAMPLE)) o.put(Keys.EMOTION_SAMPLE, ImportRefs.audioRef(Util.str(x, Keys.EMOTION_SAMPLE))); l.add(o); }
                    v = l;
                }
                else if (k.equals("bg")) {
                    Map<String, Object> back = new LinkedHashMap<>(Util.map(v));
                    if (Util.truthy(back, Keys.VIDEO)) { Map<String, Object> vc = Cards.videoCard(reel, Util.str(back, Keys.VIDEO)); back.put(Keys.VIDEO, vc != null ? Util.str(vc, Keys.NAME) : ImportRefs.videoRef(Util.str(back, Keys.VIDEO))); }
                    v = back;
                }
                s.put(k, v);
            }
            scenes.add(s);
        }
        d.put(Keys.SCENES, scenes);
        if (project != null) d.put(Keys.PROJECT, Util.str(project, Keys.NAME));   // for reading only
        return d;
    }

    /** Background elements as a document has them: actions (BG elements blocks), pictures and movements by name. */
    static List<Object> elementsOut(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(v)) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put(Keys.ELEMENT, ImportRefs.blockName(Util.str(x, Keys.ELEMENT)));
            if (Util.truthy(x, Keys.IMAGE)) o.put(Keys.IMAGE, ImportRefs.imageRef(Util.str(x, Keys.IMAGE)));
            if (x.get(Keys.MOVES) != null) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : Util.maps(x.get(Keys.MOVES))) { Map<String, Object> mm = new LinkedHashMap<>(m); mm.put(Keys.MOVEMENT, movementRef(Util.str(m, Keys.MOVEMENT))); ms.add(mm); }
                o.put(Keys.MOVES, ms);
            }
            out.add(o);
        }
        return out;
    }
    /** A movement (Catalog → Templates → Movements) by its name when no other has it, else its id. */
    static String movementRef(String id) {
        Map<String, Object> m = Movements.get(id);
        if (m == null) return id;
        String n = Util.str(m, Keys.NAME);
        long same = Util.maps(Movements.list()).stream().filter(o -> Util.str(o, Keys.NAME).equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }
    static String movementId(String ref) {
        String r = ref.strip();
        if (Movements.get(r) != null) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> m : Util.maps(Movements.list())) if (Util.str(m, Keys.NAME).equalsIgnoreCase(r)) hits.add(Util.str(m, Keys.ID));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** A picture in Catalog → Images by id or (unique) name, or null. */
    static String imageId(String ref) {
        String r = ref.strip();
        if (Store.IMAGES.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (var e : Store.IMAGES.entrySet()) if (Util.str(e.getValue(), Keys.NAME).equalsIgnoreCase(r)) hits.add(e.getKey());
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** (2026-12-03) A scene's variants with each variant by its name: {key: "Night"} when it only picks one, else {use?, switch}. */
    static Map<String, Object> variantsOut(Map<String, Object> reel, Map<String, Object> images) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : Util.map(images.get(Keys.VARIANTS)).entrySet()) {
            if (e.getKey().equals("all")) { out.put(Keys.ALL, e.getValue()); continue; }   // (by name already)
            Map<String, Object> img = Variants.imageOf(reel, Variants.slotPic(images, e.getKey())), s = Util.map(e.getValue());
            java.util.function.Function<String, String> nm = (id) -> { Map<String, Object> f = img == null ? null : Variants.find(img, id); return f == null ? id : Util.str(f, Keys.NAME); };
            if (Util.list(s.get(Keys.SWITCH)).isEmpty()) { if (Util.truthy(s, Keys.USE)) out.put(e.getKey(), nm.apply(Util.str(s, Keys.USE))); continue; }
            Map<String, Object> o = new LinkedHashMap<>();
            if (Util.truthy(s, Keys.USE)) o.put(Keys.USE, nm.apply(Util.str(s, Keys.USE)));
            List<Object> sw = new ArrayList<>();
            for (Map<String, Object> w : Util.maps(s.get(Keys.SWITCH))) { Map<String, Object> x = new LinkedHashMap<>(w); x.put(Keys.TO, nm.apply(Util.str(w, Keys.TO))); sw.add(x); }
            o.put(Keys.SWITCH, sw);
            out.put(e.getKey(), o);
        }
        return out;
    }
}
