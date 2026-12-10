package pixelstudios.catalog.service;

import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.VariantService;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finding a picture's variants, making one the default, deleting one. */
public final class VariantServiceImpl implements VariantService {
    @Override public Resp pictureRefusal(String imageId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (img == null) return Resp.err(404, "No such picture.");
        if (U.truthy(img, "lottie")) return Resp.err(400, "An animation has no variants: add each look as a picture of its own.");
        return null;
    }

    @Override public Resp variantRefusal(String imageId, String variantId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (!isDefault(img, variantId) && Variants.byId(img, variantId) == null) return Resp.err(404, "No such variant of “" + U.str(img, "name") + "”.");
        return null;
    }

    /** Whether the id means the picture's default variant. */
    static boolean isDefault(Map<String, Object> img, String vid) {
        return vid.equals(U.str(img, "variant_id")) || vid.equals("default");   // (the page names the default "default" before it has an id)
    }

    @Override public Resp makeDefault(String imageId, String variantId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        return swapDefault(img, isDefault(img, variantId) ? null : Variants.byId(img, variantId));
    }

    @Override public Resp delete(String imageId, String vid) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        boolean isDefault = isDefault(img, vid);
        Map<String, Object> v = isDefault ? null : Variants.byId(img, vid);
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

    /** Another variant becomes the default (the picture as it's shown): their drawings, names and ids change places; a
     *  variant's own movements become the image's, and the old default keeps the ones it played. */
    private static Resp swapDefault(Map<String, Object> img, Map<String, Object> v) {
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
