package pixelstudios;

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
    public Player3dAddOn() {}

    static final long MAX_MODEL = 60_000_000;
    static Path modelsDir() { return Layout.dir("images").resolve("models"); }

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.equals(List.of("3d-player", "upload"));
    }

    /** (2026-12-03) Posters the studio had cut to their drawing go back whole: the model is drawn in the poster's full view. */
    @Override public void start() {
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : Store.IMAGES.values()) {
                if (!U.truthy(e, "model") || !(e.get("cropped") instanceof Map<?, ?> c)) continue;
                Path was = Config.UD.resolve(U.str(U.map(c), "original")).normalize(), now = Config.UD.resolve(U.str(e, "file")).normalize();
                try {
                    if (!Files.isRegularFile(was) || !now.startsWith(Layout.dir("images").normalize())) continue;
                    Files.copy(was, now, StandardCopyOption.REPLACE_EXISTING);
                    e.remove("cropped"); e.remove("fit");
                    Store.writeJson(Library.imageDir().resolve(U.str(e, "id") + ".json"), e);
                } catch (IOException x) { System.err.println("3D player: a poster couldn't be put back whole: " + x.getMessage()); }
            }
        }
    }

    @Override public List<Map<String, Object>> movements() { return Player3dMovements.all(); }

    @Override public Map<String, Path> served() { return Map.of(".glb", modelsDir(), ".gltf", modelsDir()); }

    @Override public Api.Resp route(Api.Req q) throws IOException {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("3d-player")) return null;
        if (q.is("POST", "3d-player", "upload")) {
            if (q.upload() == null) return Api.Resp.err(400, "Send the model's bytes.");
            String ext = Main.ext(Path.of(q.filename().isEmpty() ? "x" : q.filename()));
            try {
                if (!ext.equals(".glb") && !ext.equals(".gltf")) return Api.Resp.err(400, "Choose a 3D model file: .glb (one file) or a self-contained .gltf.");
                if (Files.size(q.upload()) > MAX_MODEL) return Api.Resp.err(400, "That model is over 60 MB.");
                byte[] head = new byte[4];
                try (var in = Files.newInputStream(q.upload())) { in.read(head); }
                if (ext.equals(".glb") && !new String(head, StandardCharsets.ISO_8859_1).equals("glTF")) return Api.Resp.err(400, "That isn't a .glb file (it should start with “glTF”).");
                if (ext.equals(".gltf")) {
                    String text = Files.readString(q.upload());
                    if (!text.contains("\"asset\"")) return Api.Resp.err(400, "That isn't a glTF file.");
                    java.util.regex.Matcher m = Pattern.compile("\"uri\"\\s*:\\s*\"(?!data:)").matcher(text);
                    if (m.find()) return Api.Resp.err(400, "That .gltf points at other files (textures or a .bin). Save it as one .glb file instead.");
                }
                String name = q.query().getOrDefault("name", "").strip();
                if (name.isEmpty()) name = Path.of(q.filename()).getFileName().toString().replaceFirst("\\.[^.]*$", "");
                Files.createDirectories(modelsDir());
                Path dst = modelsDir().resolve(U.slug(name, "model") + "-" + U.hex(3) + ext);
                Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
                return Api.Resp.ok(U.obj("file", Store.udRel(dst), "bytes", Files.size(dst)));
            } finally { if (q.upload() != null) Files.deleteIfExists(q.upload()); }
        }
        if (q.is("POST", "3d-player", "models")) {
            Map<String, Object> b = q.body();
            String title = U.str(b, "name").strip(), file = U.str(b, "file"), poster = U.str(b, "poster");
            if (title.isEmpty() || title.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
            Path glb = Config.UD.resolve(file).normalize();
            if (!glb.startsWith(modelsDir().normalize()) || !Files.isRegularFile(glb)) return Api.Resp.err(400, "Upload the model first (POST /api/3d-player/upload).");
            String pre = "data:image/png;base64,";
            if (!poster.startsWith(pre) || poster.length() > 14_000_000) return Api.Resp.err(400, "The poster must be a PNG (a data: address).");
            byte[] png;
            try { png = Base64.getDecoder().decode(poster.substring(pre.length())); } catch (IllegalArgumentException e) { return Api.Resp.err(400, "The poster isn't a PNG."); }
            if (png.length < 8 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return Api.Resp.err(400, "The poster isn't a PNG.");
            List<Object> tags = new ArrayList<>(List.of("3d"));
            for (Object t : U.list(b.get("tags"))) if (t instanceof String s && !s.isBlank() && !tags.contains(s.strip()) && tags.size() < 12) tags.add(s.strip());
            Path lib = Layout.dir("images").resolve("library");
            Files.createDirectories(lib);
            Path out = lib.resolve(U.slug(title, "model") + "-" + U.hex(3) + ".png");
            Files.write(out, png);
            Map<String, Object> e;
            synchronized (Store.LOCK) {
                Map<String, Object> old = U.truthy(b, "id") ? Store.IMAGES.get(U.str(b, "id")) : null;   // a model made again (the 3D characters builder's Edit): same picture, new files
                if (U.truthy(b, "id") && (old == null || !U.truthy(old, "model"))) { Files.deleteIfExists(out); return Api.Resp.err(404, "No such 3D model."); }
                String variant = U.str(b, "variant");   // "new", or a variant's id: that version of the picture; empty (or the default's id): the picture itself
                if (old != null && !variant.isEmpty() && !variant.equals("default") && !variant.equals(U.str(old, "variant_id"))) {
                    Map<String, Object> v;
                    if (variant.equals("new")) {
                        String bad = Variants.nameError(old, title, "");
                        if (bad == null && Variants.list(old).size() >= Variants.MAX) bad = "At most " + Variants.MAX + " variants a picture.";
                        if (bad != null) { Files.deleteIfExists(out); Files.deleteIfExists(glb); return Api.Resp.err(400, bad); }
                        v = Variants.add(old, title, Store.udRel(out), "3d model");
                    } else {
                        v = Variants.list(old).stream().filter(x -> U.str(x, "id").equals(variant)).findFirst().orElse(null);
                        if (v == null) { Files.deleteIfExists(out); return Api.Resp.err(404, "No such variant of that model."); }
                        Path oldPoster = Config.UD.resolve(U.str(v, "file")).normalize(), oldGlb = Config.UD.resolve(U.str(v, "model")).normalize();
                        v.put("file", Store.udRel(out));
                        if (oldPoster.startsWith(Layout.dir("images").resolve("library").normalize())) Files.deleteIfExists(oldPoster);
                        if (U.truthy(v, "model") && oldGlb.startsWith(modelsDir().normalize()) && !oldGlb.equals(glb)) Files.deleteIfExists(oldGlb);
                    }
                    v.put("model", file);
                    if (b.get("meta") instanceof Map<?, ?> m) v.put("model_meta", U.map(m));
                    Variants.save(old);
                    return Api.Resp.ok(Library.imageOut(old));
                }
                if (old != null) {
                    Path oldPoster = Config.UD.resolve(U.str(old, "file")).normalize(), oldGlb = Config.UD.resolve(U.str(old, "model")).normalize();
                    old.put("file", Store.udRel(out)); old.put("model", file); old.remove("fit"); old.remove("transparent");
                    Boolean bare = Transparency.ofFile(out);
                    if (bare != null) old.put("transparent", bare);
                    if (Boolean.TRUE.equals(b.get("rename"))) old.put("name", title);
                    if (b.get("meta") instanceof Map<?, ?> m) old.put("model_meta", U.map(m));
                    if (oldPoster.startsWith(Layout.dir("images").resolve("library").normalize())) Files.deleteIfExists(oldPoster);
                    if (oldGlb.startsWith(modelsDir().normalize()) && !oldGlb.equals(glb)) Files.deleteIfExists(oldGlb);
                    Store.writeJson(Library.imageDir().resolve(U.str(old, "id") + ".json"), old);
                    Library.writeIndex();
                    return Api.Resp.ok(Library.imageOut(old));
                }
                e = Library.addImage(title, Store.udRel(out), "3d model", tags);
                e.put("model", file);
                if (b.get("meta") instanceof Map<?, ?> m) e.put("model_meta", U.map(m));
                Store.writeJson(Library.imageDir().resolve(U.str(e, "id") + ".json"), e);
                Library.writeIndex();
            }
            return Api.Resp.ok(Library.imageOut(e));
        }
        if (q.is("GET", "3d-player", "models")) {
            List<Object> out = new ArrayList<>();
            synchronized (Store.LOCK) { for (Map<String, Object> e : Store.IMAGES.values()) if (U.truthy(e, "model")) out.add(Library.imageOut(e)); }
            return Api.Resp.ok(U.obj("models", out));
        }
        return null;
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
        String runtime = Files.readString(page.resolve("ps3d.js")).replace("</script", "<\\/script");
        return out + "\n<script>" + runtime + "</script>\n<script>PS3D.boot(" + b64 + "," + models + ");</script>";
    }

    /** A file squeezed (gzip) and written as base64: the renderer takes at most 20 MB, and a dressed character is 4 to 6 MB. */
    private static String b64(Path f) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(bytes)) { Files.copy(f, z); }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
