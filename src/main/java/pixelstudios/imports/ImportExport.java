package pixelstudios.imports;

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
        Map<String, Object> d = U.obj("format", Import.FORMAT, "version", (long) Import.VERSION, "exported", U.stamp(), "title", U.str(reel, "title"), "script", U.str(reel, "script"));
        Map<String, Object> setup = new LinkedHashMap<>();
        for (String k : Import.SETUP) if (reel.get(k) != null && !"".equals(reel.get(k)))
            setup.put(k, k.equals("template") ? ImportRefs.tplName(U.str(reel, k)) : k.equals("sound") ? ImportRefs.blockName(U.str(reel, k)) : reel.get(k));
        d.put("setup", setup);
        List<Object> tpls = new ArrayList<>();
        for (Object t : U.list(reel.get("templates"))) tpls.add(ImportRefs.tplName(String.valueOf(t)));
        d.put("templates", tpls);
        List<Object> vids = new ArrayList<>();   // its Videos (Components → Videos), by name
        for (Map<String, Object> v : Cards.videos(reel)) {   // its video cards: name, notes and the Catalog video (by name)
            Map<String, Object> o = U.obj("name", U.str(v, "name"));
            if (U.truthy(v, "notes")) o.put("notes", U.str(v, "notes"));
            if (U.truthy(v, "video")) o.put("video", ImportRefs.videoRef(U.str(v, "video")));
            if (v.get("gen") instanceof Map) o.put("gen", ImportRefs.genOut(v.get("gen")));
            vids.add(o);
        }
        if (!vids.isEmpty()) d.put("videos", vids);
        if (!U.list(reel.get("elements")).isEmpty()) d.put("elements", elementsOut(reel.get("elements")));   // Components → Elements
        if (!U.list(reel.get("voices")).isEmpty()) d.put("voices", reel.get("voices"));   // (2026-12-02) Setup → Voice: its own voice cards, with their effects
        for (String k : List.of("captions", "crop", "brand")) if (reel.get(k) != null) d.put(k, reel.get(k));
        for (String f : AddOnData.videoFields()) if (reel.get(f) != null) { Object o = AddOnData.videoFieldOut(f, reel.get(f), reel); if (o != null) d.put(f, o); }   // (2026-12-09) an add-on's own field (the cover maker's cover)
        Map<String, Object> bg = U.map(reel.get("background_music"));
        if (!bg.isEmpty()) { Map<String, Object> b = new LinkedHashMap<>(bg); b.remove("id"); b.put("track", ImportRefs.audioRef(U.str(bg, "id"))); d.put("background_music", b); }
        Map<String, Object> au = U.map(reel.get("audio"));
        if (!au.isEmpty()) {
            Map<String, Object> a = new LinkedHashMap<>(au);
            List<Object> ts = new ArrayList<>();
            for (Map<String, Object> t : U.maps(au.get("tracks"))) { Map<String, Object> x = new LinkedHashMap<>(t); x.remove("id"); x.put("track", ImportRefs.audioRef(U.str(t, "id"))); ts.add(x); }
            a.put("tracks", ts);
            d.put("audio", a);
        }
        List<Object> imgs = new ArrayList<>();
        for (Map<String, Object> x : U.maps(reel.get("images"))) {
            Map<String, Object> o = U.obj("name", U.str(x, "name"), "kind", U.str(x, "kind"), "notes", U.str(x, "notes"));
            if (U.truthy(x, "library") && Store.IMAGES.containsKey(U.str(x, "library"))) {
                o.put("picture", ImportRefs.imageRef(U.str(x, "library")));
                Map<String, Object> var = Variants.find(Store.IMAGES.get(U.str(x, "library")), U.str(x, "variant"));   // (2026-12-03) the card's own variant
                if (var != null) o.put("variant", U.str(var, "name"));
            }
            if (x.get("gen") instanceof Map) o.put("gen", ImportRefs.genOut(x.get("gen")));
            imgs.add(o);
        }
        d.put("images", imgs);
        List<Object> scenes = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        for (Map<String, Object> c : U.maps(reel.get("clips"))) {
            Map<String, Object> s = U.obj("id", U.str(c, "id"));
            for (String k : Import.SCENE) {
                if (k.equals("id") || c.get(k) == null || "".equals(c.get(k))) continue;
                Object v = c.get(k);
                if (k.equals("template")) v = ImportRefs.tplName(String.valueOf(v));
                else if (k.equals("overrides")) { Map<String, Object> o = new LinkedHashMap<>(); for (var e : U.map(v).entrySet()) o.put(e.getKey(), ImportRefs.blockName(String.valueOf(e.getValue()))); v = o; }
                else if (k.equals("image_refs")) { List<Object> names = new ArrayList<>(); for (Object id : U.list(v)) { Map<String, Object> x = Story.item(reel, String.valueOf(id)); if (x != null) names.add(U.str(x, "name")); } v = names; }
                else if (k.equals("images")) {
                    Map<String, Object> pics = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(pics, "place")) pics.put("place", ImportRefs.picRef(reel, U.str(pics, "place")));
                    if (pics.get("variants") != null) pics.put("variants", variantsOut(reel, U.map(c.get("images"))));   // by name (2026-12-03)
                    for (String part : List.of("characters", "things")) if (pics.get(part) != null) { List<Object> l = new ArrayList<>(); for (Object id : U.list(pics.get(part))) l.add(ImportRefs.picRef(reel, String.valueOf(id))); pics.put(part, l); }
                    v = pics;
                }
                else if (k.equals("elements")) v = elementsOut(v);   // its own background elements, by name
                else if (k.equals("voice_more")) {   // (2026-12-08) its voice pieces after the first, their audio by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", ImportRefs.audioRef(U.str(x, "audio"))); l.add(o); }
                    v = l;
                }
                else if (k.equals("sfx")) {   // its sounds by name
                    List<Object> l = new ArrayList<>();
                    for (Map<String, Object> x : U.maps(v)) { Map<String, Object> o = new LinkedHashMap<>(x); o.put("audio", ImportRefs.audioRef(U.str(x, "audio"))); l.add(o); }
                    v = l;
                }
                else if (k.equals("bg")) {
                    Map<String, Object> back = new LinkedHashMap<>(U.map(v));
                    if (U.truthy(back, "video")) { Map<String, Object> vc = Cards.videoCard(reel, U.str(back, "video")); back.put("video", vc != null ? U.str(vc, "name") : ImportRefs.videoRef(U.str(back, "video"))); }
                    v = back;
                }
                s.put(k, v);
            }
            scenes.add(s);
        }
        d.put("scenes", scenes);
        if (project != null) d.put("project", U.str(project, "name"));   // for reading only
        return d;
    }

    /** Background elements as a document has them: actions (BG elements blocks), pictures and movements by name. */
    static List<Object> elementsOut(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("element", ImportRefs.blockName(U.str(x, "element")));
            if (U.truthy(x, "image")) o.put("image", ImportRefs.imageRef(U.str(x, "image")));
            if (x.get("moves") != null) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : U.maps(x.get("moves"))) { Map<String, Object> mm = new LinkedHashMap<>(m); mm.put("movement", movementRef(U.str(m, "movement"))); ms.add(mm); }
                o.put("moves", ms);
            }
            out.add(o);
        }
        return out;
    }
    /** A movement (Catalog → Templates → Movements) by its name when no other has it, else its id. */
    static String movementRef(String id) {
        Map<String, Object> m = Movements.get(id);
        if (m == null) return id;
        String n = U.str(m, "name");
        long same = U.maps(Movements.list()).stream().filter(o -> U.str(o, "name").equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }
    static String movementId(String ref) {
        String r = ref.strip();
        if (Movements.get(r) != null) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> m : U.maps(Movements.list())) if (U.str(m, "name").equalsIgnoreCase(r)) hits.add(U.str(m, "id"));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** A picture in Catalog → Images by id or (unique) name, or null. */
    static String imageId(String ref) {
        String r = ref.strip();
        if (Store.IMAGES.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (var e : Store.IMAGES.entrySet()) if (U.str(e.getValue(), "name").equalsIgnoreCase(r)) hits.add(e.getKey());
        return hits.size() == 1 ? hits.get(0) : null;
    }
    /** (2026-12-03) A scene's variants with each variant by its name: {key: "Night"} when it only picks one, else {use?, switch}. */
    static Map<String, Object> variantsOut(Map<String, Object> reel, Map<String, Object> images) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : U.map(images.get("variants")).entrySet()) {
            if (e.getKey().equals("all")) { out.put("all", e.getValue()); continue; }   // (by name already)
            Map<String, Object> img = Variants.imageOf(reel, Variants.slotPic(images, e.getKey())), s = U.map(e.getValue());
            java.util.function.Function<String, String> nm = (id) -> { Map<String, Object> f = img == null ? null : Variants.find(img, id); return f == null ? id : U.str(f, "name"); };
            if (U.list(s.get("switch")).isEmpty()) { if (U.truthy(s, "use")) out.put(e.getKey(), nm.apply(U.str(s, "use"))); continue; }
            Map<String, Object> o = new LinkedHashMap<>();
            if (U.truthy(s, "use")) o.put("use", nm.apply(U.str(s, "use")));
            List<Object> sw = new ArrayList<>();
            for (Map<String, Object> w : U.maps(s.get("switch"))) { Map<String, Object> x = new LinkedHashMap<>(w); x.put("to", nm.apply(U.str(w, "to"))); sw.add(x); }
            o.put("switch", sw);
            out.put(e.getKey(), o);
        }
        return out;
    }
}
