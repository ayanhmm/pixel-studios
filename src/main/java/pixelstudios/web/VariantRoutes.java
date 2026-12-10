package pixelstudios.web;

import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.Variants;
import pixelstudios.util.U;
import pixelstudios.util.FileTypes;
import pixelstudios.store.Store;
import pixelstudios.store.Layout;
import pixelstudios.store.Bin;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import pixelstudios.config.Config;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;

/** A picture's variants: the routes. */
public final class VariantRoutes {
    private VariantRoutes() {}

    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || !p.get(0).equals("images") || !p.get(2).equals("variants")) return null;
        Map<String, Object> img = Store.IMAGES.get(p.get(1));
        if (img == null) return Resp.err(404, "No such picture.");
        if (U.truthy(img, "lottie")) return Resp.err(400, "An animation has no variants: add each look as a picture of its own.");
        Map<String, Object> body = q.body();
        if (p.size() == 3 && q.method().equals("POST")) {   // drawn on the desk (or pasted SVG code)
            String bad = Variants.nameError(img, U.str(body, "name"), "");
            if (bad == null) bad = Variants.detailsError(body);
            if (bad != null) return Resp.err(400, bad);
            if (Variants.list(img).size() >= Variants.MAX) return Resp.err(400, "At most " + Variants.MAX + " variants a picture.");
            String saved;
            try { saved = Images.saveSvg(Layout.dir("images").resolve("library"), U.str(body, "svg"), U.str(img, "name") + " " + U.str(body, "name").strip()); }
            catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
            String rb = Variants.rigError(img, saved);
            if (rb != null) { U.deleteQuietly(Config.UD.resolve(saved)); return Resp.err(400, rb); }
            Map<String, Object> nv = Variants.add(img, U.str(body, "name"), saved, "drawn");
            Variants.applyDetails(nv, body, "description", "tags");
            Variants.save(img);
            return Resp.ok(Library.imageOut(img));
        }
        if (p.size() == 4 && p.get(3).equals("upload") && q.method().equals("POST")) {   // a file from the Mac
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture.");
            String name = q.query().getOrDefault("name", "").strip();
            if (name.isEmpty()) name = U.stem(Path.of(q.filename()).getFileName().toString());
            String bad = Variants.nameError(img, name, "");
            if (bad != null) return Resp.err(400, bad);
            if (Variants.list(img).size() >= Variants.MAX) return Resp.err(400, "At most " + Variants.MAX + " variants a picture.");
            String saved;
            try { saved = Images.save(q.upload(), q.filename(), "library", U.str(img, "name") + " " + name, 2048); }
            catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
            String rb = Variants.rigError(img, saved);
            if (rb != null) { U.deleteQuietly(Config.UD.resolve(saved)); return Resp.err(400, rb); }
            Map<String, Object> nv = Variants.add(img, name, saved, "upload");
            Map<String, Object> qd = new LinkedHashMap<>();   // ?description= and ?tags= (2026-12-03)
            if (q.query().containsKey("description")) qd.put("description", q.query().get("description"));
            if (q.query().containsKey("tags")) qd.put("tags", q.query().get("tags"));
            if (Variants.detailsError(qd) == null) { Variants.applyDetails(nv, qd, "description", "tags"); Variants.save(img); }
            return Resp.ok(Library.imageOut(img));
        }
        if (p.size() < 4) return null;
        String vid = p.get(3);
        boolean isDefault = vid.equals(U.str(img, "variant_id")) || vid.equals("default");   // (the page names the default "default" before it has an id)
        Map<String, Object> v = isDefault ? null : Variants.byId(img, vid);
        if (!isDefault && v == null) return Resp.err(404, "No such variant of “" + U.str(img, "name") + "”.");
        if (p.size() == 5 && p.get(4).equals("default") && q.method().equals("POST")) return makeDefault(img, v);
        if (p.size() != 4) return null;
        if (q.method().equals("DELETE")) {
            if (isDefault) return Resp.err(400, "The default variant is the picture itself: make another one the default first, or delete the whole picture.");
            List<String> users = MediaStore.usesOf(vid, U.str(img, "id"), false);   // (code review 2026-12-08 #10) not while a scene or template switches to it
            if (!users.isEmpty()) return Resp.err(400, MediaStore.inUse(users));
            List<Object> vs = new ArrayList<>(U.list(img.get("variants")));
            vs.removeIf(o -> U.str(U.map(o), "id").equals(vid));
            if (vs.isEmpty()) img.remove("variants"); else img.put("variants", vs);
            List<Path> gone = new ArrayList<>(List.of(Config.UD.resolve(U.str(v, "file"))));
            if (U.truthy(v, "model")) gone.add(Config.UD.resolve(U.str(v, "model")));
            Bin.put("variant", U.str(img, "name") + " – " + U.str(v, "name"), gone, U.obj("image", U.str(img, "id"), "variant", new LinkedHashMap<>(v)));
            Variants.save(img);
            return Resp.ok(Library.imageOut(img));
        }
        if (!q.method().equals("POST")) return null;
        if (body.containsKey("name")) {
            String bad = Variants.nameError(img, U.str(body, "name"), vid);
            if (bad != null) return Resp.err(400, bad);
        }
        if (body.containsKey("moves") && body.get("moves") != null) {
            Map<String, Object> shown = isDefault || Movements.pictureType(v).isEmpty() ? img : v;
            String bad = LibraryRigs.movesError(body.get("moves"), Movements.pictureType(shown));
            if (bad != null) return Resp.err(400, bad);
        }
        String badDetails = Variants.detailsError(body);
        if (badDetails != null) return Resp.err(400, badDetails);
        if (body.containsKey("svg")) {   // its drawing changed on the desk
            Map<String, Object> target = isDefault ? img : v;
            if (!U.str(target, "file").toLowerCase(Locale.ROOT).endsWith(".svg") || !U.str(target, "file").startsWith("media/images/library/"))
                return Resp.err(400, "Only an SVG variant can be changed on the drawing desk.");
            if (!isDefault) {   // checked before it replaces the old drawing
                Path tmp = Files.createTempFile(Layout.dir("images").resolve("library"), "variant-check-", ".svg");
                try {
                    Files.writeString(tmp, U.str(body, "svg"));
                    String rb = Variants.rigError(img, Store.udRel(tmp));
                    if (rb != null) return Resp.err(400, rb);
                } finally { U.deleteQuietly(tmp); }
            }
            try { Images.replaceSvg(target, U.str(body, "svg")); }
            catch (IllegalArgumentException x) { return Resp.err(400, x.getMessage()); }
            Images.noteRig(target, Config.UD.resolve(U.str(target, "file")));
            if (isDefault) LibraryRigs.syncRig(img);
            Transparency.note(target, Config.UD.resolve(U.str(target, "file")));
        }
        Variants.applyDetails(isDefault ? img : v, body, isDefault ? "variant_description" : "description", isDefault ? "variant_tags" : "tags");
        if (isDefault) {
            if (body.containsKey("name")) img.put("variant_name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {
                if (body.get("moves") == null) img.remove("moves"); else img.put("moves", U.clean(U.map(body.get("moves"))));
            }
        } else {
            if (body.containsKey("name")) v.put("name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {   // its own movements (null: it plays the image's again)
                Map<String, Object> mv = U.map(body.get("moves"));
                if (body.get("moves") == null || (U.map(mv.get("moves")).isEmpty() && U.list(mv.get("custom")).isEmpty() && mv.get("pose") == null)) v.remove("moves");   // (a pose alone is kept, 2026-12-09)
                else v.put("moves", U.clean(mv));
            }
        }
        Variants.defaultId(img);
        Variants.save(img);
        return Resp.ok(Library.imageOut(img));
    }
    /** Another variant becomes the default (the picture as it's shown): their drawings, names and ids change places; a
     *  variant's own movements become the image's, and the old default keeps the ones it played. */
    static Resp makeDefault(Map<String, Object> img, Map<String, Object> v) {
        if (v == null) return Resp.ok(Library.imageOut(img));   // already the default
        if (!U.list(img.get("rig")).isEmpty() || !U.list(v.get("rig")).isEmpty()) {   // a rigged one: every other variant must keep the new default's parts
            List<Object> need = U.list(v.get("rig"));
            List<String> lacking = new ArrayList<>();
            List<Map<String, Object>> others = new ArrayList<>();
            others.add(U.obj("name", Variants.defaultName(img), "rig", img.get("rig")));
            for (Map<String, Object> x : Variants.list(img)) if (x != v) others.add(x);
            for (Map<String, Object> x : others) for (Object part : need) if (!U.list(x.get("rig")).contains(part)) { lacking.add("“" + U.str(x, "name") + "”"); break; }
            if (!lacking.isEmpty()) return Resp.err(400, "“" + U.str(v, "name") + "” has parts that " + String.join(", ", lacking) + " lack, so it can't be the default: the default's parts must be in every variant. Add those parts to them on the desk first.");
        }
        Map<String, Object> was = new LinkedHashMap<>();
        for (String k : Variants.OWN) { if (img.get(k) != null) was.put(k, img.get(k)); img.remove(k); }
        for (String k : Variants.OWN) if (v.get(k) != null) img.put(k, v.get(k));
        Object source = v.get("source");
        if (U.truthy(v, "model") && source != null) img.put("source", source);   // a 3D version says where it came from itself
        Object shared = img.get("moves");
        if (v.get("moves") != null) {   // its own movements are the image's now; the old default keeps what it played
            img.put("moves", v.get("moves"));
            if (shared != null) was.put("moves", shared);
        }
        String oldId = Variants.defaultId(img), oldName = Variants.defaultName(img);
        Object oldDesc = img.remove("variant_description"), oldTags = img.remove("variant_tags");
        img.put("variant_id", U.str(v, "id"));
        img.put("variant_name", U.str(v, "name"));
        if (U.truthy(v, "description")) img.put("variant_description", v.get("description"));
        if (!U.list(v.get("tags")).isEmpty()) img.put("variant_tags", v.get("tags"));
        Map<String, Object> nv = new LinkedHashMap<>();
        nv.put("id", oldId);
        nv.put("name", oldName);
        if (oldDesc != null) nv.put("description", oldDesc);
        if (oldTags != null) nv.put("tags", oldTags);
        nv.putAll(was);
        nv.put("source", U.truthy(img, "source") ? U.str(img, "source") : "the picture's own");
        nv.put("created", U.truthy(img, "created") ? U.str(img, "created") : U.stamp());
        List<Object> vs = new ArrayList<>();
        for (Map<String, Object> x : Variants.list(img)) vs.add(x == v ? nv : x);
        img.put("variants", vs);
        LibraryRigs.syncRig(img);
        Variants.save(img);
        return Resp.ok(Library.imageOut(img));
    }
}
