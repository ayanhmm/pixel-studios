package pixelstudios.addons.player3d.service;

import pixelstudios.util.Log;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.dao.UserData;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.addons.player3d.api.ModelService;
import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.addons.player3d.dao.ModelFiles;
import pixelstudios.addons.player3d.validation.ModelValidator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The 3D models: pictures with a .glb of their own. */
public final class ModelServiceImpl implements ModelService {
    /** (2026-12-03) Posters the studio had cut to their drawing go back whole: the model is drawn in the poster's full view. */
    @Override public void restorePosters() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : Store.IMAGES.values()) {
                if (!Util.truthy(e, Keys.MODEL) || !(e.get(Keys.CROPPED) instanceof Map<?, ?> c)) continue;
                Path was = Config.ud().resolve(Util.str(Util.map(c), Keys.ORIGINAL)).normalize(), now = Config.ud().resolve(Util.str(e, Keys.FILE)).normalize();
                try {
                    if (!Files.isRegularFile(was) || !now.startsWith(CatalogFiles.get().picturesDir().normalize())) continue;
                    Files.copy(was, now, StandardCopyOption.REPLACE_EXISTING);
                    e.remove(Keys.CROPPED); e.remove(Keys.FIT);
                    MediaStore.saveImage(e);
                } catch (IOException x) { Log.warn("3D player: a poster couldn't be put back whole: " + x.getMessage()); }
            }
        }
    }

    @Override public Response upload(Request q) throws IOException {
        if (q.upload() == null) return Response.err(400, "Send the model's bytes.");
        String ext = FileTypes.ext(Path.of(q.filename().isEmpty() ? "x" : q.filename()));
        try {
            String bad = ModelValidator.fileError(q.upload(), ext);
            if (bad != null) return Response.err(400, bad);
            String name = q.query().getOrDefault(Keys.NAME, "").strip();
            if (name.isEmpty()) name = Util.stem(Path.of(q.filename()).getFileName().toString());
            Files.createDirectories(ModelFiles.modelsDir());
            Path dst = ModelFiles.modelsDir().resolve(Util.slug(name, "model") + "-" + Util.hex(3) + ext);
            Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
            Map<String, Object> ok = Util.obj(Keys.FILE, UserData.relative(dst), Keys.BYTES, Files.size(dst));
            long packed = ModelFiles.packed(dst).length();   // (code review 2026-12-08 #35) as it goes inside a scene to render
            if (packed > SceneEmbedderImpl.RENDER_MAX * 3 / 4)
                ok.put(Keys.WARNING, "This model is " + SceneEmbedderImpl.mb(packed) + " MB packed for rendering, and a scene's renderer takes " + SceneEmbedderImpl.mb(SceneEmbedderImpl.RENDER_MAX)
                        + " MB in all: it previews, but a scene with it " + (packed > SceneEmbedderImpl.RENDER_MAX ? "can't" : "may not") + " be made. A smaller model (fewer polygons, smaller textures) renders.");
            return Response.ok(ok);
        } finally { if (q.upload() != null) Files.deleteIfExists(q.upload()); }
    }

    @Override public Response add(Map<String, Object> b) throws IOException {
        String title = Util.str(b, Keys.NAME).strip(), file = Util.str(b, Keys.FILE), poster = Util.str(b, Keys.POSTER);
        Path glb = Config.ud().resolve(file).normalize();
        if (!glb.startsWith(ModelFiles.modelsDir().normalize()) || !Files.isRegularFile(glb)) return Response.err(400, "Upload the model first (POST /api/3d-player/upload).");
        if (glb.startsWith(ModelFiles.modelsDir().resolve("previews").normalize())) {   // (code review 2026-12-08 #48) a builder's preview is removed after a day: the model gets its own copy
            Path own = ModelFiles.modelsDir().resolve(Util.slug(title, "model") + "-" + Util.hex(3) + ".glb");
            Files.copy(glb, own);
            glb = own; file = UserData.relative(own);
        }
        String wrong = ModelValidator.formError(title, poster);
        if (wrong != null) return Response.err(400, wrong);
        byte[] png = ModelValidator.png(poster);
        List<Object> tags = new ArrayList<>(List.of("3d"));
        for (Object t : Util.list(b.get(Keys.TAGS))) if (t instanceof String s && !s.isBlank() && !tags.contains(s.strip()) && tags.size() < 12) tags.add(s.strip());
        Path lib = CatalogFiles.get().libraryPictures();
        Files.createDirectories(lib);
        Path out = lib.resolve(Util.slug(title, "model") + "-" + Util.hex(3) + ".png");
        Files.write(out, png);
        Map<String, Object> e;
        synchronized (Store.LOCK) {
            Map<String, Object> old = Util.truthy(b, Keys.ID) ? Store.IMAGES.get(Util.str(b, Keys.ID)) : null;   // a model made again (the 3D characters builder's Edit): same picture, new files
            if (Util.truthy(b, Keys.ID) && (old == null || !Util.truthy(old, Keys.MODEL))) { Files.deleteIfExists(out); return refused(glb, file, 404, "No such 3D model."); }
            String variant = Util.str(b, Keys.VARIANT);   // "new", or a variant's id: that version of the picture; empty (or the default's id): the picture itself
            if (old != null && !variant.isEmpty() && !variant.equals("default") && !variant.equals(Util.str(old, Keys.VARIANT_ID))) {
                Map<String, Object> v;
                if (variant.equals("new")) {
                    String bad = Variants.nameError(old, title, "");
                    if (bad == null && Variants.list(old).size() >= Variants.MAX) bad = "At most " + Variants.MAX + " variants a picture.";
                    // (code review 2026-12-08 #7) the request's .glb only when nothing uses it (an API call can name another picture's model)
                    if (bad != null) { Files.deleteIfExists(out); if (!modelInUse(file)) Files.deleteIfExists(glb); return Response.err(400, bad); }
                    v = Variants.add(old, title, UserData.relative(out), "3d model");
                } else {
                    v = Variants.byId(old, variant);
                    if (v == null) { Files.deleteIfExists(out); return refused(glb, file, 404, "No such variant of that model."); }
                    Path oldPoster = Config.ud().resolve(Util.str(v, Keys.FILE)).normalize(), oldGlb = Config.ud().resolve(Util.str(v, Keys.MODEL)).normalize();
                    v.put(Keys.FILE, UserData.relative(out));
                    v.put(Keys.MODEL, file);
                    if (b.get(Keys.META) instanceof Map<?, ?> m) v.put(Player3dKeys.MODEL_META, Util.map(m));
                    Variants.save(old);
                    dropReplaced(oldPoster, oldGlb, glb, title);   // (code review 2026-12-08 #7) after the new record is saved
                    return Response.ok(Library.imageOut(old));
                }
                v.put(Keys.MODEL, file);
                if (b.get(Keys.META) instanceof Map<?, ?> m) v.put(Player3dKeys.MODEL_META, Util.map(m));
                Variants.save(old);
                return Response.ok(Library.imageOut(old));
            }
            if (old != null) {
                Path oldPoster = Config.ud().resolve(Util.str(old, Keys.FILE)).normalize(), oldGlb = Config.ud().resolve(Util.str(old, Keys.MODEL)).normalize();
                old.put(Keys.FILE, UserData.relative(out)); old.put(Keys.MODEL, file); old.remove(Keys.FIT); old.remove(Keys.TRANSPARENT);
                Transparency.note(old, out);
                if (Boolean.TRUE.equals(b.get(Player3dKeys.RENAME))) old.put(Keys.NAME, title);
                if (b.get(Keys.META) instanceof Map<?, ?> m) old.put(Player3dKeys.MODEL_META, Util.map(m));
                MediaStore.saveImageAndIndex(old);
                dropReplaced(oldPoster, oldGlb, glb, Util.str(old, Keys.NAME));   // (code review 2026-12-08 #7) after the new record is saved
                return Response.ok(Library.imageOut(old));
            }
            e = MediaStore.addImage(title, UserData.relative(out), "3d model", tags);
            e.put(Keys.MODEL, file);
            if (b.get(Keys.META) instanceof Map<?, ?> m) e.put(Player3dKeys.MODEL_META, Util.map(m));
            MediaStore.saveImageAndIndex(e);
        }
        return Response.ok(Library.imageOut(e));
    }

    @Override public Response list() {
        List<Object> out = new ArrayList<>();
        synchronized (Store.LOCK) { for (Map<String, Object> e : Store.IMAGES.values()) if (Util.truthy(e, Keys.MODEL)) out.add(Library.imageOut(e)); }
        return Response.ok(Util.obj(Keys.MODELS, out));
    }

    /** A model made again: the poster and the .glb it replaces go to Recently deleted (code review 2026-12-08 #7; only files
     *  in their own folders, never the new .glb, nor one another picture or variant still uses). */
    private static void dropReplaced(Path oldPoster, Path oldGlb, Path glb, String name) {
        List<Path> out = new ArrayList<>();
        if (oldPoster.startsWith(CatalogFiles.get().libraryPictures().normalize()) && !modelInUse(UserData.relative(oldPoster))) out.add(oldPoster);
        if (oldGlb.startsWith(ModelFiles.modelsDir().normalize()) && !oldGlb.equals(glb) && !modelInUse(UserData.relative(oldGlb))) out.add(oldGlb);
        if (!out.isEmpty()) Bin.put(Keys.FILE, "Earlier 3D model of “" + name + "”", out, Util.obj());
    }

    /** (code review 2026-12-08 #48) A refused add: the uploaded .glb goes (only one in the models folder itself, and only
     *  when no picture or variant uses it: an API call can name another picture's model). */
    private static Response refused(Path glb, String file, int status, String why) throws IOException {
        if (glb.getParent() != null && glb.getParent().equals(ModelFiles.modelsDir().normalize()) && !modelInUse(file)) Files.deleteIfExists(glb);
        return Response.err(status, why);
    }

    /** A picture's or variant's file or model is this path (inside user-data). */
    private static boolean modelInUse(String rel) {
        for (Map<String, Object> e : Store.IMAGES.values()) {
            if (rel.equals(Util.str(e, Keys.MODEL)) || rel.equals(Util.str(e, Keys.FILE))) return true;
            for (Map<String, Object> v : Util.maps(e.get(Keys.VARIANTS))) if (rel.equals(Util.str(v, Keys.MODEL)) || rel.equals(Util.str(v, Keys.FILE))) return true;
        }
        return false;
    }
}
