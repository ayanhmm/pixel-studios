package pixelstudios.imports;

import pixelstudios.templates.TemplateElements;
import pixelstudios.catalog.Story;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Names in a document turned into ids, and back. */
final class ImportRefs {
    /** Background elements from a document, as they're saved: actions, pictures and movements by name or id ("picture"
     *  is taken for "image"). A bad one is left out and said in bad; one whose picture isn't found is kept without it. */
    static List<Object> elementsIn(Object raw, boolean named, int max, List<String> bad) {
        List<Object> out = new ArrayList<>();
        if (!(raw instanceof List)) { bad.add("elements must be a list of {" + (named ? "name, " : "") + "element, image, settings?, moves?}: left out"); return null; }
        int i = 0;
        for (Object o : U.list(raw)) {
            i++;
            if (!(o instanceof Map)) { bad.add("element " + i + " isn't {" + (named ? "name, " : "") + "element, image…}: left out"); continue; }
            Map<String, Object> x = new LinkedHashMap<>(U.map(o));
            if (x.containsKey("picture") && !x.containsKey("image")) x.put("image", x.remove("picture"));
            String eid = TemplateNeeds.resolveBlock(Templates.ELEMENT, x.get("element"));
            if (eid == null) { bad.add("element " + i + ": no BG elements action “" + x.get("element") + "” (Catalog → Template blocks → BG elements): left out"); continue; }
            x.put("element", eid);
            if (U.truthy(x, "image")) {
                String id = ImportExport.imageId(U.str(x, "image"));
                if (id == null) { bad.add("element " + i + ": no picture “" + U.str(x, "image") + "” in Catalog → Images: kept without a picture"); x.remove("image"); }
                else x.put("image", id);
            } else x.remove("image");
            if (x.get("moves") instanceof List<?> ms) {
                List<Object> l = new ArrayList<>();
                for (Object mo : ms) {
                    if (!(mo instanceof Map)) continue;
                    Map<String, Object> m = new LinkedHashMap<>(U.map(mo));
                    String mid = ImportExport.movementId(U.str(m, "movement"));
                    if (mid == null) { bad.add("element " + i + ": no movement “" + U.str(m, "movement") + "” in Catalog → Templates → Movements: that move left out"); continue; }
                    m.put("movement", mid);
                    l.add(m);
                }
                x.put("moves", l);
            }
            String e = TemplateElements.elementsError(List.of(x), max, named);
            if (e != null) { bad.add(e.replaceFirst("^element 1", "element " + i) + ": left out"); continue; }
            if (out.size() >= max) { bad.add("at most " + max + " elements: element " + i + " left out"); continue; }
            out.add(x);
        }
        return out;
    }

    static String tplName(String id) { Map<String, Object> t = Templates.rawTemplate(id); return t == null ? id : U.str(t, "name"); }
    static String blockName(String id) { Map<String, Object> b = Templates.block(id); return b == null ? id : U.str(b, "name"); }
    /** An image as the document names it: its name when no other image has it, else its id. */
    static String imageRef(String id) { return uniqueName(Store.IMAGES, id); }
    /** A scene's picture in a document: a card by its name, else one of your images by name (or id). */
    static String picRef(Map<String, Object> reel, String id) { Map<String, Object> c = Story.item(reel, id); return c != null ? U.str(c, "name") : imageRef(id); }
    /** A card's Generate settings in a document: as set, without what it last made. */
    static Map<String, Object> genOut(Object gen) { Map<String, Object> g = new LinkedHashMap<>(U.map(gen)); g.remove("result"); return g; }
    static String audioRef(String id) { return uniqueName(Store.AUDIO, id); }
    static String videoRef(String id) { return uniqueName(Store.VIDEOS, id); }
    /** A video in Catalog → Videos by its id or (unique) name, or null. */
    static String videoId(Object ref) {
        String r = String.valueOf(ref).strip();
        if (Store.VIDEOS.containsKey(r)) return r;
        List<String> hits = new ArrayList<>();
        for (Map<String, Object> x : Store.VIDEOS.values()) if (U.str(x, "name").equalsIgnoreCase(r)) hits.add(U.str(x, "id"));
        return hits.size() == 1 ? hits.get(0) : null;
    }
    private static String uniqueName(Map<String, Map<String, Object>> all, String id) {
        Map<String, Object> x = all.get(id);
        if (x == null) return id;
        String n = U.str(x, "name");
        long same = all.values().stream().filter(o -> U.str(o, "name").equalsIgnoreCase(n)).count();
        return same == 1 && !n.isBlank() ? n : id;
    }
}
