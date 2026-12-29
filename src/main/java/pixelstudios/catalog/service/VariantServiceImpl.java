package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.LibraryRigs;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.api.VariantService;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finding a picture's variants, making one the default, deleting one. */
public final class VariantServiceImpl implements VariantService {
    @Override public Response pictureRefusal(String imageId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (img == null) return Response.err(404, "No such picture.");
        if (Util.truthy(img, Keys.LOTTIE)) return Response.err(400, "An animation has no variants: add each look as a picture of its own.");
        return null;
    }

    @Override public Response variantRefusal(String imageId, String variantId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        if (!isDefault(img, variantId) && Variants.byId(img, variantId) == null) return Response.err(404, "No such variant of “" + Util.str(img, Keys.NAME) + "”.");
        return null;
    }

    /** Whether the id means the picture's default variant. */
    static boolean isDefault(Map<String, Object> img, String vid) {
        return vid.equals(Util.str(img, Keys.VARIANT_ID)) || vid.equals("default");   // (the page names the default "default" before it has an id)
    }

    @Override public Response makeDefault(String imageId, String variantId) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        return swapDefault(img, isDefault(img, variantId) ? null : Variants.byId(img, variantId));
    }

    @Override public Response delete(String imageId, String vid) {
        Map<String, Object> img = Store.IMAGES.get(imageId);
        boolean isDefault = isDefault(img, vid);
        Map<String, Object> v = isDefault ? null : Variants.byId(img, vid);
        if (isDefault) return Response.err(400, "The default variant is the picture itself: make another one the default first, or delete the whole picture.");
        List<String> users = MediaStore.usesOf(vid, Util.str(img, Keys.ID), false);   // (code review 2026-12-08 #10) not while a scene or template switches to it
        if (!users.isEmpty()) return Response.err(400, MediaStore.inUse(users));
        List<Object> vs = new ArrayList<>(Util.list(img.get(Keys.VARIANTS)));
        vs.removeIf(o -> Util.str(Util.map(o), Keys.ID).equals(vid));
        if (vs.isEmpty()) img.remove(Keys.VARIANTS); else img.put(Keys.VARIANTS, vs);
        List<Path> gone = new ArrayList<>(List.of(Config.ud().resolve(Util.str(v, Keys.FILE))));
        if (Util.truthy(v, Keys.MODEL)) gone.add(Config.ud().resolve(Util.str(v, Keys.MODEL)));
        if (Util.truthy(v, Keys.UNCLEANED)) gone.add(Config.ud().resolve(Util.str(v, Keys.UNCLEANED)));   // (2026-12-29) its cut-out before clean-up
        Bin.put(Keys.VARIANT, Util.str(img, Keys.NAME) + " – " + Util.str(v, Keys.NAME), gone, Util.obj(Keys.IMAGE, Util.str(img, Keys.ID), Keys.VARIANT, new LinkedHashMap<>(v)));
        Variants.save(img);
        return Response.ok(Library.imageOut(img));
    }

    /** Another variant becomes the default (the picture as it's shown): their drawings, names and ids change places; a
     *  variant's own movements become the image's, and the old default keeps the ones it played. */
    private static Response swapDefault(Map<String, Object> img, Map<String, Object> v) {
        if (v == null) return Response.ok(Library.imageOut(img));   // already the default
        if (!Util.list(img.get(Keys.RIG)).isEmpty() || !Util.list(v.get(Keys.RIG)).isEmpty()) {   // a rigged one: every other variant must keep the new default's parts
            List<Object> need = Util.list(v.get(Keys.RIG));
            List<String> lacking = new ArrayList<>();
            List<Map<String, Object>> others = new ArrayList<>();
            others.add(Util.obj(Keys.NAME, Variants.defaultName(img), Keys.RIG, img.get(Keys.RIG)));
            for (Map<String, Object> x : Variants.list(img)) if (x != v) others.add(x);
            for (Map<String, Object> x : others) for (Object part : need) if (!Util.list(x.get(Keys.RIG)).contains(part)) { lacking.add("“" + Util.str(x, Keys.NAME) + "”"); break; }
            if (!lacking.isEmpty()) return Response.err(400, "“" + Util.str(v, Keys.NAME) + "” has parts that " + String.join(", ", lacking) + " lack, so it can't be the default: the default's parts must be in every variant. Add those parts to them on the desk first.");
        }
        Map<String, Object> was = new LinkedHashMap<>();
        for (String k : Variants.OWN) { if (img.get(k) != null) was.put(k, img.get(k)); img.remove(k); }
        for (String k : Variants.OWN) if (v.get(k) != null) img.put(k, v.get(k));
        Object source = v.get(Keys.SOURCE);
        if (Util.truthy(v, Keys.MODEL) && source != null) img.put(Keys.SOURCE, source);   // a 3D version says where it came from itself
        Object shared = img.get(Keys.MOVES);
        if (v.get(Keys.MOVES) != null) {   // its own movements are the image's now; the old default keeps what it played
            img.put(Keys.MOVES, v.get(Keys.MOVES));
            if (shared != null) was.put(Keys.MOVES, shared);
        }
        String oldId = Variants.defaultId(img), oldName = Variants.defaultName(img);
        Object oldDesc = img.remove(CatalogKeys.VARIANT_DESCRIPTION), oldTags = img.remove(CatalogKeys.VARIANT_TAGS);
        img.put(Keys.VARIANT_ID, Util.str(v, Keys.ID));
        img.put(Keys.VARIANT_NAME, Util.str(v, Keys.NAME));
        if (Util.truthy(v, Keys.DESCRIPTION)) img.put(CatalogKeys.VARIANT_DESCRIPTION, v.get(Keys.DESCRIPTION));
        if (!Util.list(v.get(Keys.TAGS)).isEmpty()) img.put(CatalogKeys.VARIANT_TAGS, v.get(Keys.TAGS));
        Map<String, Object> nv = new LinkedHashMap<>();
        nv.put(Keys.ID, oldId);
        nv.put(Keys.NAME, oldName);
        if (oldDesc != null) nv.put(Keys.DESCRIPTION, oldDesc);
        if (oldTags != null) nv.put(Keys.TAGS, oldTags);
        nv.putAll(was);
        nv.put(Keys.SOURCE, Util.truthy(img, Keys.SOURCE) ? Util.str(img, Keys.SOURCE) : "the picture's own");
        nv.put(Keys.CREATED, Util.truthy(img, Keys.CREATED) ? Util.str(img, Keys.CREATED) : Util.stamp());
        List<Object> vs = new ArrayList<>();
        for (Map<String, Object> x : Variants.list(img)) vs.add(x == v ? nv : x);
        img.put(Keys.VARIANTS, vs);
        LibraryRigs.syncRig(img);
        Variants.save(img);
        return Response.ok(Library.imageOut(img));
    }
}
