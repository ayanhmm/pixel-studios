package pixelstudios.addons.player3d;

import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The 3D player as an add-on (2026-12-03): 3D characters (.glb) as pictures that play in scenes.
 *
 * <p>A model is a picture of the studio's own kind, with one more field: {@code model} (the .glb's path inside user-data/)
 * and {@code model_meta}. Its {@code file} is the poster (a PNG made when it was added, from the same view the player uses),
 * so everything that knows pictures (Catalog, cards, thumbnails, exports) keeps working, and a studio without this add-on
 * shows the poster. Routes: {@code POST /api/3d-player/upload} (the .glb, header X-Filename; kept in media/images/models/),
 * {@code POST /api/3d-player/models {name, file, poster (a data: PNG), meta, tags?}} (adds the picture),
 * {@code GET /api/3d-player/models} (what's there). A scene about to be rendered gets the runtime, three.js and its models put
 * inside it ({@link AddOns.SceneHtml}), because the renderer takes one HTML page and nothing else.
 */
public final class Player3dAddOn implements AddOns.Server, AddOns.SceneHtml {
    /** page/runtime/'s scripts, in the order they load: a rendered scene gets them joined. */
    private static final java.util.List<String> RUNTIME = java.util.List.of("three-loader", "skeleton-names", "face-and-keys", "wearables", "model", "orbit", "scene-driver");

    public Player3dAddOn() {}

    static final long MAX_MODEL = 60_000_000;
    /** (code review 2026-12-08 #35) What the scene renderer takes in one request (hyperframes-render/serve.js). */
    static final long RENDER_MAX = 20_000_000;
    public static Path modelsDir() { return CatalogDao.picturesDir().resolve("models"); }

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.equals(List.of("3d-player", "upload"));
    }

    /** (2026-12-03) Posters the studio had cut to their drawing go back whole: the model is drawn in the poster's full view. */
    @Override public void start() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : Store.IMAGES.values()) {
                if (!U.truthy(e, Keys.MODEL) || !(e.get(Keys.CROPPED) instanceof Map<?, ?> c)) continue;
                Path was = Config.UD.resolve(U.str(U.map(c), Keys.ORIGINAL)).normalize(), now = Config.UD.resolve(U.str(e, Keys.FILE)).normalize();
                try {
                    if (!Files.isRegularFile(was) || !now.startsWith(CatalogDao.picturesDir().normalize())) continue;
                    Files.copy(was, now, StandardCopyOption.REPLACE_EXISTING);
                    e.remove(Keys.CROPPED); e.remove(Keys.FIT);
                    MediaStore.saveImage(e);
                } catch (IOException x) { System.err.println("3D player: a poster couldn't be put back whole: " + x.getMessage()); }
            }
        }
    }

    @Override public List<Map<String, Object>> movements() { return Player3dMovements.all(); }
    @Override public List<Map<String, Object>> poses() { return Player3dPoses.poses(); }

    @Override public List<Map<String, Object>> aspects() { return Player3dPoses.aspects(); }

    @Override public Map<String, Path> served() { return Map.of(".glb", modelsDir(), ".gltf", modelsDir()); }

    @Override public Resp route(Req q) throws IOException {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("3d-player")) return null;
        if (q.is("POST", "3d-player", "upload")) {
            if (q.upload() == null) return Resp.err(400, "Send the model's bytes.");
            String ext = FileTypes.ext(Path.of(q.filename().isEmpty() ? "x" : q.filename()));
            try {
                if (!ext.equals(".glb") && !ext.equals(".gltf")) return Resp.err(400, "Choose a 3D model file: .glb (one file) or a self-contained .gltf.");
                if (Files.size(q.upload()) > MAX_MODEL) return Resp.err(400, "That model is over 60 MB.");
                byte[] head = new byte[4];
                try (var in = Files.newInputStream(q.upload())) { in.read(head); }
                if (ext.equals(".glb") && !new String(head, StandardCharsets.ISO_8859_1).equals("glTF")) return Resp.err(400, "That isn't a .glb file (it should start with “glTF”).");
                if (ext.equals(".gltf")) {
                    String text = Files.readString(q.upload());
                    if (!text.contains("\"asset\"")) return Resp.err(400, "That isn't a glTF file.");
                    java.util.regex.Matcher m = Pattern.compile("\"uri\"\\s*:\\s*\"(?!data:)").matcher(text);
                    if (m.find()) return Resp.err(400, "That .gltf points at other files (textures or a .bin). Save it as one .glb file instead.");
                }
                String name = q.query().getOrDefault(Keys.NAME, "").strip();
                if (name.isEmpty()) name = U.stem(Path.of(q.filename()).getFileName().toString());
                Files.createDirectories(modelsDir());
                Path dst = modelsDir().resolve(U.slug(name, "model") + "-" + U.hex(3) + ext);
                Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
                Map<String, Object> ok = U.obj(Keys.FILE, UserData.relative(dst), Keys.BYTES, Files.size(dst));
                long packed = b64(dst).length();   // (code review 2026-12-08 #35) as it goes inside a scene to render
                if (packed > RENDER_MAX * 3 / 4)
                    ok.put(Keys.WARNING, "This model is " + mb(packed) + " MB packed for rendering, and a scene's renderer takes " + mb(RENDER_MAX)
                            + " MB in all: it previews, but a scene with it " + (packed > RENDER_MAX ? "can't" : "may not") + " be made. A smaller model (fewer polygons, smaller textures) renders.");
                return Resp.ok(ok);
            } finally { if (q.upload() != null) Files.deleteIfExists(q.upload()); }
        }
        if (q.is("POST", "3d-player", "models")) {
            Map<String, Object> b = q.body();
            String title = U.str(b, Keys.NAME).strip(), file = U.str(b, Keys.FILE), poster = U.str(b, Keys.POSTER);
            Path glb = Config.UD.resolve(file).normalize();
            if (!glb.startsWith(modelsDir().normalize()) || !Files.isRegularFile(glb)) return Resp.err(400, "Upload the model first (POST /api/3d-player/upload).");
            if (glb.startsWith(modelsDir().resolve("previews").normalize())) {   // (code review 2026-12-08 #48) a builder's preview is removed after a day: the model gets its own copy
                Path own = modelsDir().resolve(U.slug(title, "model") + "-" + U.hex(3) + ".glb");
                Files.copy(glb, own);
                glb = own; file = UserData.relative(own);
            }
            if (title.isEmpty() || title.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
            String pre = "data:image/png;base64,";
            if (!poster.startsWith(pre) || poster.length() > 14_000_000) return Resp.err(400, "The poster must be a PNG (a data: address).");
            byte[] png;
            try { png = Base64.getDecoder().decode(poster.substring(pre.length())); } catch (IllegalArgumentException e) { return Resp.err(400, "The poster isn't a PNG."); }
            if (png.length < 8 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return Resp.err(400, "The poster isn't a PNG.");
            List<Object> tags = new ArrayList<>(List.of("3d"));
            for (Object t : U.list(b.get(Keys.TAGS))) if (t instanceof String s && !s.isBlank() && !tags.contains(s.strip()) && tags.size() < 12) tags.add(s.strip());
            Path lib = CatalogDao.libraryPictures();
            Files.createDirectories(lib);
            Path out = lib.resolve(U.slug(title, "model") + "-" + U.hex(3) + ".png");
            Files.write(out, png);
            Map<String, Object> e;
            synchronized (Store.LOCK) {
                Map<String, Object> old = U.truthy(b, Keys.ID) ? Store.IMAGES.get(U.str(b, Keys.ID)) : null;   // a model made again (the 3D characters builder's Edit): same picture, new files
                if (U.truthy(b, Keys.ID) && (old == null || !U.truthy(old, Keys.MODEL))) { Files.deleteIfExists(out); return refused(glb, file, 404, "No such 3D model."); }
                String variant = U.str(b, Keys.VARIANT);   // "new", or a variant's id: that version of the picture; empty (or the default's id): the picture itself
                if (old != null && !variant.isEmpty() && !variant.equals("default") && !variant.equals(U.str(old, Keys.VARIANT_ID))) {
                    Map<String, Object> v;
                    if (variant.equals("new")) {
                        String bad = Variants.nameError(old, title, "");
                        if (bad == null && Variants.list(old).size() >= Variants.MAX) bad = "At most " + Variants.MAX + " variants a picture.";
                        // (code review 2026-12-08 #7) the request's .glb only when nothing uses it (an API call can name another picture's model)
                        if (bad != null) { Files.deleteIfExists(out); if (!modelInUse(file)) Files.deleteIfExists(glb); return Resp.err(400, bad); }
                        v = Variants.add(old, title, UserData.relative(out), "3d model");
                    } else {
                        v = Variants.byId(old, variant);
                        if (v == null) { Files.deleteIfExists(out); return refused(glb, file, 404, "No such variant of that model."); }
                        Path oldPoster = Config.UD.resolve(U.str(v, Keys.FILE)).normalize(), oldGlb = Config.UD.resolve(U.str(v, Keys.MODEL)).normalize();
                        v.put(Keys.FILE, UserData.relative(out));
                        v.put(Keys.MODEL, file);
                        if (b.get(Keys.META) instanceof Map<?, ?> m) v.put(Player3dKeys.MODEL_META, U.map(m));
                        Variants.save(old);
                        dropReplaced(oldPoster, oldGlb, glb, title);   // (code review 2026-12-08 #7) after the new record is saved
                        return Resp.ok(Library.imageOut(old));
                    }
                    v.put(Keys.MODEL, file);
                    if (b.get(Keys.META) instanceof Map<?, ?> m) v.put(Player3dKeys.MODEL_META, U.map(m));
                    Variants.save(old);
                    return Resp.ok(Library.imageOut(old));
                }
                if (old != null) {
                    Path oldPoster = Config.UD.resolve(U.str(old, Keys.FILE)).normalize(), oldGlb = Config.UD.resolve(U.str(old, Keys.MODEL)).normalize();
                    old.put(Keys.FILE, UserData.relative(out)); old.put(Keys.MODEL, file); old.remove(Keys.FIT); old.remove(Keys.TRANSPARENT);
                    Transparency.note(old, out);
                    if (Boolean.TRUE.equals(b.get(Player3dKeys.RENAME))) old.put(Keys.NAME, title);
                    if (b.get(Keys.META) instanceof Map<?, ?> m) old.put(Player3dKeys.MODEL_META, U.map(m));
                    MediaStore.saveImageAndIndex(old);
                    dropReplaced(oldPoster, oldGlb, glb, U.str(old, Keys.NAME));   // (code review 2026-12-08 #7) after the new record is saved
                    return Resp.ok(Library.imageOut(old));
                }
                e = MediaStore.addImage(title, UserData.relative(out), "3d model", tags);
                e.put(Keys.MODEL, file);
                if (b.get(Keys.META) instanceof Map<?, ?> m) e.put(Player3dKeys.MODEL_META, U.map(m));
                MediaStore.saveImageAndIndex(e);
            }
            return Resp.ok(Library.imageOut(e));
        }
        if (q.is("GET", "3d-player", "models")) {
            List<Object> out = new ArrayList<>();
            synchronized (Store.LOCK) { for (Map<String, Object> e : Store.IMAGES.values()) if (U.truthy(e, Keys.MODEL)) out.add(Library.imageOut(e)); }
            return Resp.ok(U.obj(Keys.MODELS, out));
        }
        return null;
    }

    /** A model made again: the poster and the .glb it replaces go to Recently deleted (code review 2026-12-08 #7; only files
     *  in their own folders, never the new .glb, nor one another picture or variant still uses). */
    private static void dropReplaced(Path oldPoster, Path oldGlb, Path glb, String name) {
        List<Path> out = new ArrayList<>();
        if (oldPoster.startsWith(CatalogDao.libraryPictures().normalize()) && !modelInUse(UserData.relative(oldPoster))) out.add(oldPoster);
        if (oldGlb.startsWith(modelsDir().normalize()) && !oldGlb.equals(glb) && !modelInUse(UserData.relative(oldGlb))) out.add(oldGlb);
        if (!out.isEmpty()) Bin.put(Keys.FILE, "Earlier 3D model of “" + name + "”", out, U.obj());
    }

    /** (code review 2026-12-08 #48) A refused add: the uploaded .glb goes (only one in the models folder itself, and only
     *  when no picture or variant uses it: an API call can name another picture's model). */
    private static Resp refused(Path glb, String file, int status, String why) throws IOException {
        if (glb.getParent() != null && glb.getParent().equals(modelsDir().normalize()) && !modelInUse(file)) Files.deleteIfExists(glb);
        return Resp.err(status, why);
    }

    /** A picture's or variant's file or model is this path (inside user-data). */
    private static boolean modelInUse(String rel) {
        for (Map<String, Object> e : Store.IMAGES.values()) {
            if (rel.equals(U.str(e, Keys.MODEL)) || rel.equals(U.str(e, Keys.FILE))) return true;
            for (Map<String, Object> v : U.maps(e.get(Keys.VARIANTS))) if (rel.equals(U.str(v, Keys.MODEL)) || rel.equals(U.str(v, Keys.FILE))) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------- inside a scene
    private static final Pattern MODEL_REF = Pattern.compile("data-ps3d=\"([^\"]+\\.(?:glb|gltf))\"");

    /** The scene's 3D characters: each model's file goes inside the page (base64), with the runtime and three.js, and one script
     *  starts them (they draw themselves from the renderer's time). A scene with no 3D character is returned as it is. */
    @Override public String expand(String html) throws IOException {
        Matcher m = MODEL_REF.matcher(html);
        Map<String, String> keys = new LinkedHashMap<>();   // address → key
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String url = m.group(1);
            String rel = java.net.URLDecoder.decode(url.replaceFirst("^/?user-data/", "").replace("+", "%2B"), StandardCharsets.UTF_8);
            Path f = Config.UD.resolve(rel).normalize();
            if (!f.startsWith(modelsDir().normalize()) || !Files.isRegularFile(f)) { m.appendReplacement(out, Matcher.quoteReplacement(m.group())); continue; }
            String key = keys.computeIfAbsent(f.toString(), k -> "m" + keys.size());
            m.appendReplacement(out, Matcher.quoteReplacement("data-ps3d=\"" + key + "\""));
        }
        m.appendTail(out);
        if (keys.isEmpty()) return html;
        Path page = AddOns.folder("3d-player").resolve("page");
        StringBuilder models = new StringBuilder("{");
        for (Map.Entry<String, String> e : keys.entrySet())
            models.append(models.length() > 1 ? "," : "").append('"').append(e.getValue()).append("\":\"").append(b64(Path.of(e.getKey()))).append('"');
        models.append('}');
        String b64 = "{\"three\":\"" + b64(page.resolve("vendor/three.module.js")) + "\",\"gltf\":\"" + b64(page.resolve("vendor/GLTFLoader.js")) + "\",\"bgu\":\"" + b64(page.resolve("vendor/BufferGeometryUtils.js")) + "\"}";
        StringBuilder code = new StringBuilder();
        for (String part : RUNTIME) code.append(Files.readString(page.resolve("runtime/" + part + ".js"))).append('\n');
        String runtime = code.toString().replace("</script", "<\\/script");
        long total = (long) models.length() + b64.length() + runtime.length() + out.length();   // (code review 2026-12-08 #35)
        if (total > RENDER_MAX)
            throw new IOException("the scene's 3D characters are too big to render together (" + mb(total) + " MB packed; the renderer takes " + mb(RENDER_MAX)
                    + " MB). Use a smaller model (fewer polygons, smaller textures) or fewer 3D characters in this scene.");
        return out + "\n<script>" + runtime + "</script>\n<script>PS3D.boot(" + b64 + "," + models + ");</script>";
    }

    private static String mb(long bytes) { return String.format(java.util.Locale.ROOT, "%.1f", bytes / 1e6); }

    /** A file squeezed (gzip) and written as base64: the renderer takes at most 20 MB, and a dressed character is 4 to 6 MB. */
    private static String b64(Path f) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(bytes)) { Files.copy(f, z); }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
