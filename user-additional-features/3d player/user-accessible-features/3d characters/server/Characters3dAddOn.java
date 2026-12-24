package pixelstudios.addons.player3d.characters;

import pixelstudios.util.Computer;
import pixelstudios.util.ProgramFinder;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * The 3D characters builder's server part (2026-12-03). A character is a spec (sliders, colours, outfit pieces); our converter
 * {@code tools/make-body.py} (Python 3 + numpy; MakeHuman's CC0 data in {@code user-data/makehuman-source/}) bakes it into one
 * skinned, rigged .glb that the 3D player plays on its own: a built character needs this add-on only to be edited.
 *
 * <p>Routes: {@code GET /api/3d-characters/catalog} (the detail sliders and outfit pieces),
 * {@code POST /api/3d-characters/build {spec}} → {file, bytes} (a preview .glb in the player's models/previews/, kept by the
 * spec's hash; old previews are removed at start), {@code POST /api/3d-characters/spec {id, spec}} (the spec a saved character
 * was made from, so ✎ Edit can open the builder on it), {@code GET /api/3d-characters/ornament-places} (where each prop
 * worn as an ornament last sat; see {@link Ornaments}).
 */
public final class Characters3dAddOn implements AddOns.Server {
    public Characters3dAddOn() {}

    static final String SOURCE = "3d characters";   // where a built character came from
    private static String python;
    private static String catalog;

    private static Path tools() { return AddOns.folder("3d-characters").resolve("tools"); }

    /** The 3D player's models folder: previews go inside it, so the player can show them. */
    private static Path modelsDir() { return CatalogFiles.get().picturesDir().resolve(Player3dKeys.MODELS_FOLDER); }

    /** The first Python 3 that has numpy: PIXEL_STUDIOS_PYTHON, then the usual places. */
    private static synchronized String python() {
        if (python != null) return python;
        List<String> tries = new ArrayList<>();
        String env = System.getenv("PIXEL_STUDIOS_PYTHON");
        if (env != null && !env.isBlank()) tries.add(env);
        tries.addAll(ProgramFinder.pythons());
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Path.of("/Library/Frameworks/Python.framework/Versions"))) { for (Path p : ds) tries.add(p.resolve("bin/python3").toString()); }
        catch (IOException ignored) { /* not there */ }
        tries.addAll(List.of("/opt/homebrew/bin/python3", "/usr/local/bin/python3", "/usr/bin/python3"));
        for (String t : tries) if (Util.run(List.of(t, "-I", "-c", "import numpy, PIL"), null).code() == 0) return python = t;
        return null;
    }

    private static final String NEEDS = "The Pixel Studios 3D character maker needs Python 3 with numpy and Pillow (" + (Computer.WINDOWS ? "in a Command Prompt: python -m pip install numpy pillow" : "in Terminal: pip3 install numpy pillow") + "), and MakeHuman's data in its user-data/makehuman-source/ folder.";

    @Override public void start() {   // yesterday's previews go
        synchronized (Store.LOCK) {   // (2026-12-03) characters saved before they said where they came from
            for (Map<String, Object> e : Store.IMAGES.values()) {
                boolean changed = Util.truthy(e, Player3dKeys.CHARACTER_SPEC) && Util.str(e, Keys.SOURCE).equals("3d model");
                if (changed) e.put(Keys.SOURCE, SOURCE);
                for (Map<String, Object> v : Variants.list(e)) if (Util.truthy(v, Player3dKeys.CHARACTER_SPEC) && Util.str(v, Keys.SOURCE).equals("3d model")) { v.put(Keys.SOURCE, SOURCE); changed = true; }
                if (changed) MediaStore.saveImage(e);
            }
        }
        dropOldPreviews();
    }

    /** Previews not asked for in a day go: at start and after each new one (code review 2026-12-08 #48: they piled up
     *  until the next start). A model saved from one has its own copy (made by the 3D player). */
    static void dropOldPreviews() {
        try {
            Path pv = modelsDir().resolve("previews");
            if (!Files.isDirectory(pv)) return;
            FileTime old = FileTime.from(Instant.now().minusSeconds(86400));
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(pv)) { for (Path f : ds) if (Files.getLastModifiedTime(f).compareTo(old) < 0) Files.deleteIfExists(f); }
        } catch (IOException | RuntimeException ignored) { /* only previews */ }
    }

    @Override public Response route(Request q) throws IOException {
        if (q.parts().size() != 2 || !q.parts().get(0).equals("3d-characters")) return null;
        String path = q.parts().get(1);
        if (q.method().equals("GET") && path.equals("catalog")) {
            synchronized (Characters3dAddOn.class) {
                if (catalog == null) {
                    String py = python();
                    if (py == null) return Response.err(503, NEEDS);
                    Util.Run r = Util.run(List.of(py, "-I", "-X", "utf8", tools().resolve("make-body.py").toString(), "--catalog"), null);
                    if (r.code() != 0) return Response.err(500, NEEDS + " (" + r.lastErr() + ")");
                    catalog = r.outText();
                }
                return Response.ok(Json.parse(catalog));
            }
        }
        if (q.method().equals("GET") && path.equals("ornament-places")) return Response.ok(Util.obj("places", Ornaments.places()));
        if (q.method().equals("POST") && path.equals("build")) {
            Object sp = q.body().get(Keys.SPEC);
            if (!(sp instanceof Map<?, ?>)) return Response.err(400, "Send {spec}.");
            String text = Json.write(sp);
            if (text.length() > 200_000) return Response.err(400, "That spec is too big.");
            Map<String, Object> spec3 = Util.map(sp);
            String badOrnament = Ornaments.error(spec3);
            if (badOrnament != null) return Response.err(400, "spec: " + badOrnament);
            Map<String, Object> props = Ornaments.files(spec3);
            String hash;
            long made = 0;   // a changed converter makes bodies afresh
            for (String f : List.of("make-body.py", "body_data.py", "body_sliders.py", "body_pieces.py", "body_ornaments.py", "glb_merge.py", "wear.py")) if (Files.isRegularFile(tools().resolve(f))) made = Math.max(made, Files.getLastModifiedTime(tools().resolve(f)).toMillis());
            try { hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((made + text + Ornaments.stamp(props)).getBytes(StandardCharsets.UTF_8))).substring(0, 20); }
            catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
            Path dir = modelsDir().resolve("previews"), out = dir.resolve(hash + ".glb");
            Files.createDirectories(dir);
            if (!Files.isRegularFile(out)) {
                String py = python();
                if (py == null) return Response.err(503, NEEDS);
                Path spec = Files.createTempFile("c3-spec-", ".json"), tmp = dir.resolve(hash + ".part"), worn = Files.createTempFile("c3-props-", ".json");
                try {
                    Files.writeString(spec, text);
                    Files.writeString(worn, Json.write(props));
                    Util.Run r = Util.run(List.of(py, "-I", "-X", "utf8", tools().resolve("make-body.py").toString(), spec.toString(), tmp.toString(), "--props=" + worn), null);
                    if (r.code() != 0 || !Files.isRegularFile(tmp)) return Response.err(500, "The body couldn't be made: " + r.lastErr() + " " + (r.code() == 1 ? "" : NEEDS));
                    Files.move(tmp, out, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } finally { Files.deleteIfExists(spec); Files.deleteIfExists(tmp); Files.deleteIfExists(worn); }
                dropOldPreviews();
            }
            Files.setLastModifiedTime(out, FileTime.from(Instant.now()));
            Map<String, Object> made3 = Util.obj(Keys.FILE, UserData.relative(out), Keys.BYTES, Files.size(out));
            List<Object> gone = Ornaments.missing(spec3, props);
            if (!gone.isEmpty()) made3.put("missing_ornaments", gone);   // their props were deleted: the body is made without them
            return Response.ok(made3);
        }
        if (q.method().equals("POST") && path.equals("spec")) {
            synchronized (Store.LOCK) {
                Map<String, Object> e = Store.IMAGES.get(Util.str(q.body(), Keys.ID));
                if (e == null || !Util.truthy(e, Keys.MODEL)) return Response.err(404, "No such 3D model.");
                if (!(q.body().get(Keys.SPEC) instanceof Map<?, ?> m)) return Response.err(400, "Send {id, spec}.");
                String badSpec = specError(Util.map(m));
                if (badSpec != null) return Response.err(400, "spec: " + badSpec);
                String vid = Util.str(q.body(), Keys.VARIANT);
                Map<String, Object> target = vid.isEmpty() || vid.equals(Util.str(e, Keys.VARIANT_ID)) ? e : Variants.byId(e, vid);
                if (target == null) return Response.err(404, "No such variant of that character.");
                target.put(Player3dKeys.CHARACTER_SPEC, Util.map(m));
                target.put(Keys.SOURCE, SOURCE);
                List<Object> tags = new ArrayList<>(Util.list(e.get(Keys.TAGS)));
                if (!tags.contains("3d character") && tags.size() < 12) { tags.add("3d character"); e.put(Keys.TAGS, tags); }
                MediaStore.saveImageAndIndex(e);
                Ornaments.remember(Util.map(m));
                return Response.ok(Library.imageOut(e));
            }
        }
        return null;
    }

    /** (code review 2026-12-08 #32) A character's spec is put back into the builder's page: its sliders are numbers, its
     *  colours and tints #rrggbb, and no text in it carries markup (&lt; &gt; " &amp; `). Older specs' own keys (outfit…) stay. */
    static String specError(Map<String, Object> spec) {
        for (String k : List.of("sliders")) for (var e : Util.map(spec.get(k)).entrySet())
            if (!(e.getValue() instanceof Number n) || !Double.isFinite(n.doubleValue())) return k + "." + e.getKey() + " is a number";
        for (String k : List.of("colors", "tints")) for (var e : Util.map(spec.get(k)).entrySet())
            if (!String.valueOf(e.getValue()).matches("#[0-9a-fA-F]{6}")) return k + "." + e.getKey() + " is a colour like #a1b2c3";
        for (Map<String, Object> p : Util.maps(spec.get(Keys.PIECES)))
            if (p.get(Keys.COLOR) != null && !Util.str(p, Keys.COLOR).matches("#[0-9a-fA-F]{6}")) return "a piece's color is a colour like #a1b2c3";
        String badOrnament = Ornaments.error(spec);
        if (badOrnament != null) return badOrnament;
        return plain(spec, 0);
    }

    private static String plain(Object v, int depth) {
        if (depth > 6) return "it's nested too deeply";
        if (v instanceof Map<?, ?> m) { for (var e : m.entrySet()) { String b = plain(String.valueOf(e.getKey()), depth + 1); if (b == null) b = plain(e.getValue(), depth + 1); if (b != null) return b; } return null; }
        if (v instanceof List<?> l) { for (Object o : l) { String b = plain(o, depth + 1); if (b != null) return b; } return null; }
        if (v instanceof String s && (s.length() > 200 || s.matches("(?s).*[<>\"&`].*"))) return "its text can't have < > \" & or ` (or be over 200 characters)";
        return null;
    }
}
