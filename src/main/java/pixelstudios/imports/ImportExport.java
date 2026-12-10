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
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A video as one JSON document. */
public final class ImportExport {
    // ------------------------------------------------------------ export

    public static Map<String, Object> export(Map<String, Object> reel) {
        Map<String, Object> d = U.obj(Keys.FORMAT, Import.FORMAT, Keys.VERSION, (long) Import.VERSION, ImportKeys.EXPORTED, U.stamp(), Keys.TITLE, U.str(reel, Keys.TITLE), Keys.SCRIPT, U.str(reel, Keys.SCRIPT));
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : Import.SETUP) if (reel.get(k) != null && !"".equals(reel.get(k)))
            setup.put(k, k.equals("template") ? ImportRefs.tplName(U.str(reel, k)) : k.equals("sound") ? ImportRefs.blockName(U.str(reel, k)) : reel.get(k));
        d.put(Keys.SETUP, setup);
        List<Object> tpls = new ArrayList<>();
        for (Object t : U.list(reel.get(Keys.TEMPLATES))) tpls.add(ImportRefs.tplName(String.valueOf(t)));
        d.put(Keys.TEMPLATES, tpls);
        List<Object> vids = new ArrayList<>();   // its Videos (Components → Videos), by name
        for (Map<String, Object> v : Cards.videos(reel)) {   // its video cards: name, notes and the Catalog video (by name)
            Map<String, Object> o = U.obj(Keys.NAME, U.str(v, Keys.NAME));
            if (U.truthy(v, Keys.NOTES)) o.put(Keys.NOTES, U.str(v, Keys.NOTES));
            if (U.truthy(v, Keys.VIDEO)) o.put(Keys.VIDEO, ImportRefs.videoRef(U.str(v, Keys.VIDEO)));
            if (v.get(Keys.GEN) instanceof Map) o.put(Keys.GEN, ImportRefs.genOut(v.get(Keys.GEN)));
            vids.add(o);
        }
        if (!vids.isEmpty()) d.put(Keys.VIDEOS, vids);
        if (!U.list(reel.get(Keys.ELEMENTS)).isEmpty()) d.put(Keys.ELEMENTS, elementsOut(reel.get(Keys.ELEMENTS)));   // Components → Elements
        if (!U.list(reel.get(Keys.VOICES)).isEmpty()) d.put(Keys.VOICES, reel.get(Keys.VOICES));   // (2026-12-02) Setup → Voice: its own voice cards, with their effects
        for (String k : List.of("captions", "crop", "brand")) if (reel.get(k) != null) d.put(k, reel.get(k));
        for (String f : AddOnData.videoFields()) if (reel.get(f) != null) { Object o = AddOnData.videoFieldOut(f, reel.get(f), reel); if (o != null) d.put(f, o); }   // (2026-12-09) an add-on's own field (the cover maker's cover)
        Map<String, Object> bg = U.map(reel.get(Keys.BACKGROUND_MUSIC));
        if (!bg.isEmpty()) { Map<String, Object> b = new LinkedHashMap<>(bg); b.remove(Keys.ID); b.put(Keys.TRACK, ImportRefs.audioRef(U.str(bg, Keys.ID))); d.put(Keys.BACKGROUND_MUSIC, b); }
        Map<String, Object> au = U.map(reel.get(Keys.AUDIO));
        if (!au.isEmpty()) {
            Map<String, Object> a = new LinkedHashMap<>(au);
            List<Object> ts = new ArrayList<>();
            for (Map<String, Object> t : U.maps(au.get(Keys.TRACKS))) { Map<String, Object> x = new LinkedHashMap<>(t); x.remove(Keys.ID); x.put(Keys.TRACK, ImportRefs.audioRef(U.str(t, Keys.ID))); ts.add(x); }
            a.put(Keys.TRACKS, ts);
            d.put(Keys.AUDIO, a);
        }
        List<Object> imgs = new ArrayList<>();
        for (Map<String, Object> x : U.maps(reel.get(Keys.IMAGES))) {
            Map<String, Object> o = U.obj(Keys.NAME, U.str(x, Keys.NAME), Keys.KIND, U.str(x, Keys.KIND), Keys.NOTES, U.str(x, Keys.NOTES));
            if (U.truthy(x, Keys.LIBRARY) && Store.IMAGES.containsKey(U.str(x, Keys.LIBRARY))) {
                o.put(Keys.PICTURE, ImportRefs.imageRef(U.str(x, Keys.LIBRARY)));
                Map<String, Object> var = Variants.find(Store.IMAGES.get(U.str(x, Keys.LIBRARY)), U.str(x, Keys.VARIANT));   // (2026-12-03) the card's own variant
                if (var != null) o.put(Keys.VARIANT, U.str(var, Keys.NAME));
            }
            if (x.get(Keys.GEN) instanceof Map) o.put(Keys.GEN, ImportRefs.genOut(x.get(Keys.GEN)));
            imgs.add(o);
        }
        d.put(Keys.IMAGES, imgs);
        List<Object> scenes = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        for (Map<String, Object> c : U.maps(reel.get(Keys.CLIPS))) {
            Map<String, Object> s = U.obj(Keys.ID, U.str(c, Keys.ID));
            for (String k : Import.SCENE) {
                if (k.equals("id") || c.get(k) == null || "".equals(c.get(k))) continue;
                Object v = c.get(k);
                if (k.equals("template")) v = ImportRefs.tplName(String.valueOf(v));
                else if (k.equals("overrides")) { Map<String, Object> o = new LinkedHashMap<>(); for (var e : U.map(v).entrySet()) o.put(e.getKey(), ImportRefs.blockName(String.valueOf(e.getValue()))); v = o; }
                else if (k.equals("image_refs")) { List<Object> names = new ArrayList<>(); for (Object id : U.list(v)) { Map<String, Object> x = Story.item(reel, String.valueOf(id)); if (x != null) names.add(U.str(x, Keys.NAME)); } v = names; }
                else if (k.equals("images")) {
                    Map<String, Object> pics = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(pics, Keys.PLACE)) pics.put(Keys.PLACE, ImportRefs.picRef(reel, U.str(pics, Keys.PLACE)));
                    if (pics.get(Keys.VARIANTS) != null) pics.put(Keys.VARIANTS, variantsOut(reel, U.map(c.get(Keys.IMAGES))));   // by name (2026-12-03)
                    for (String part : List.of("characters", "things")) if (pics.get(part) != null) { List<Object> l = new ArrayList<>(); for (Object id : U.list(pics.get(part))) l.add(ImportRefs.picRef(reel, String.valueOf(id))); pics.put(part, l); }
                    v = pics;
                }
                else if (k.equals("elements")) v = elementsOut(v);   // its own background elements, by name
                else if (k.equals("voice_more")) {   // (2026-12-08) its voice pieces after the first, their audio by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, ImportRefs.audioRef(U.str(x, Keys.AUDIO))); l.add(o); }
                    v = l;
                }
                else if (k.equals("sfx")) {   // its sounds by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put(Keys.AUDIO, ImportRefs.audioRef(U.str(x, Keys.AUDIO))); l.add(o); }
                    v = l;
                }
                else if (k.equals("bg")) {
                    Map<String, Object> back = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(back, Keys.VIDEO)) { Map<String, Object> vc = Cards.videoCard(reel, U.str(back, Keys.VIDEO)); back.put(Keys.VIDEO, vc != null ? U.str(vc, Keys.NAME) : ImportRefs.videoRef(U.str(back, Keys.VIDEO))); }
                    v = back;
                }
                s.put(k, v);
            }
            scenes.add(s);
        }
        d.put(Keys.SCENES, scenes);
        if (project != null) d.put(Keys.PROJECT, U.str(project, Keys.NAME));   // for reading only
        return d;
    }

    /** Background elements as a document has them: actions (BG elements blocks), pictures and movements by name. */
    static List<Object> elementsOut(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put(Keys.ELEMENT, ImportRefs.blockName(U.str(x, Keys.ELEMENT)));
            if (U.truthy(x, Keys.IMAGE)) o.put(Keys.IMAGE, ImportRefs.imageRef(U.str(x, Keys.IMAGE)));
            if (x.get(Keys.MOVES) != null) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : U.maps(x.get(Keys.MOVES))) { Map<String, Object> mm = new LinkedHashMap<>(m); mm.put(Keys.MOVEMENT, movementRef(U.str(m, Keys.MOVEMENT))); ms.add(mm); }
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
        String n = U.str(m, Keys.NAME);
        long same = U.maps(Movements.list()).stream().filter(o -> U.str(o, Keys.NAME).equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }
    static String movementId(String ref) {
        String r = ref.strip();
        if (Movements.get(r) != null) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> m : U.maps(Movements.list())) if (U.str(m, Keys.NAME).equalsIgnoreCase(r)) hits.add(U.str(m, Keys.ID));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** A picture in Catalog → Images by id or (unique) name, or null. */
    static String imageId(String ref) {
        String r = ref.strip();
        if (Store.IMAGES.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (var e : Store.IMAGES.entrySet()) if (U.str(e.getValue(), Keys.NAME).equalsIgnoreCase(r)) hits.add(e.getKey());
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** (2026-12-03) A scene's variants with each variant by its name: {key: "Night"} when it only picks one, else {use?, switch}. */
    static Map<String, Object> variantsOut(Map<String, Object> reel, Map<String, Object> images) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : U.map(images.get(Keys.VARIANTS)).entrySet()) {
            if (e.getKey().equals("all")) { out.put(Keys.ALL, e.getValue()); continue; }   // (by name already)
            Map<String, Object> img = Variants.imageOf(reel, Variants.slotPic(images, e.getKey())), s = U.map(e.getValue());
            java.util.function.Function<String, String> nm = (id) -> { Map<String, Object> f = img == null ? null : Variants.find(img, id); return f == null ? id : U.str(f, Keys.NAME); };
            if (U.list(s.get(Keys.SWITCH)).isEmpty()) { if (U.truthy(s, Keys.USE)) out.put(e.getKey(), nm.apply(U.str(s, Keys.USE))); continue; }
            Map<String, Object> o = new LinkedHashMap<>();
            if (U.truthy(s, Keys.USE)) o.put(Keys.USE, nm.apply(U.str(s, Keys.USE)));
            List<Object> sw = new ArrayList<>();
            for (Map<String, Object> w : U.maps(s.get(Keys.SWITCH))) { Map<String, Object> x = new LinkedHashMap<>(w); x.put(Keys.TO, nm.apply(U.str(w, Keys.TO))); sw.add(x); }
            o.put(Keys.SWITCH, sw);
            out.put(e.getKey(), o);
        }
        return out;
    }
}
