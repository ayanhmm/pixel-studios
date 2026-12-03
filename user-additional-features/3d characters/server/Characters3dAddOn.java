package pixelstudios;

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
 * was made from, so ✎ Edit can open the builder on it).
 */
public final class Characters3dAddOn implements AddOns.Server {
    public Characters3dAddOn() {}

    static final String SOURCE = "3d characters";   // where a built character came from
    private static String python;
    private static String catalog;

    private static Path tools() { return AddOns.folder("3d-characters").resolve("tools"); }

    /** The first Python 3 that has numpy: PIXEL_STUDIOS_PYTHON, then the usual places. */
    private static synchronized String python() {
        if (python != null) return python;
        List<String> tries = new ArrayList<>();
        String env = System.getenv("PIXEL_STUDIOS_PYTHON");
        if (env != null && !env.isBlank()) tries.add(env);
        tries.add("python3");
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Path.of("/Library/Frameworks/Python.framework/Versions"))) { for (Path p : ds) tries.add(p.resolve("bin/python3").toString()); }
        catch (IOException ignored) { /* not there */ }
        tries.addAll(List.of("/opt/homebrew/bin/python3", "/usr/local/bin/python3", "/usr/bin/python3"));
        for (String t : tries) if (U.run(List.of(t, "-I", "-c", "import numpy, PIL"), null).code() == 0) return python = t;
        return null;
    }

    private static final String NEEDS = "The 3D characters builder needs Python 3 with numpy and Pillow (in Terminal: pip3 install numpy pillow), and MakeHuman's data in its user-data/makehuman-source/ folder.";

    @Override public void start() {   // yesterday's previews go
        synchronized (Store.LOCK) {   // (2026-12-03) characters saved before they said where they came from
            for (Map<String, Object> e : Store.IMAGES.values()) {
                boolean changed = U.truthy(e, "character_spec") && U.str(e, "source").equals("3d model");
                if (changed) e.put("source", SOURCE);
                for (Map<String, Object> v : Variants.list(e)) if (U.truthy(v, "character_spec") && U.str(v, "source").equals("3d model")) { v.put("source", SOURCE); changed = true; }
                if (changed) Store.writeJson(Library.imageDir().resolve(U.str(e, "id") + ".json"), e);
            }
        }
        try {
            Path pv = Player3dAddOn.modelsDir().resolve("previews");
            if (!Files.isDirectory(pv)) return;
            FileTime old = FileTime.from(Instant.now().minusSeconds(86400));
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(pv)) { for (Path f : ds) if (Files.getLastModifiedTime(f).compareTo(old) < 0) Files.deleteIfExists(f); }
        } catch (IOException | RuntimeException ignored) { /* only previews */ }
    }

    @Override public Api.Resp route(Api.Req q) throws IOException {
        if (q.parts().size() != 2 || !q.parts().get(0).equals("3d-characters")) return null;
        String path = q.parts().get(1);
        if (q.method().equals("GET") && path.equals("catalog")) {
            synchronized (Characters3dAddOn.class) {
                if (catalog == null) {
                    String py = python();
                    if (py == null) return Api.Resp.err(503, NEEDS);
                    U.Run r = U.run(List.of(py, "-I", tools().resolve("make-body.py").toString(), "--catalog"), null);
                    if (r.code() != 0) return Api.Resp.err(500, NEEDS + " (" + r.err().lines().reduce((a, b) -> b).orElse("") + ")");
                    catalog = r.outText();
                }
                return Api.Resp.ok(Json.parse(catalog));
            }
        }
        if (q.method().equals("POST") && path.equals("build")) {
            Object sp = q.body().get("spec");
            if (!(sp instanceof Map<?, ?>)) return Api.Resp.err(400, "Send {spec}.");
            String text = Json.write(sp);
            if (text.length() > 200_000) return Api.Resp.err(400, "That spec is too big.");
            String hash;
            long made = 0;   // a changed converter makes bodies afresh
            for (String f : List.of("make-body.py", "wear.py")) if (Files.isRegularFile(tools().resolve(f))) made = Math.max(made, Files.getLastModifiedTime(tools().resolve(f)).toMillis());
            try { hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((made + text).getBytes(StandardCharsets.UTF_8))).substring(0, 20); }
            catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
            Path dir = Player3dAddOn.modelsDir().resolve("previews"), out = dir.resolve(hash + ".glb");
            Files.createDirectories(dir);
            if (!Files.isRegularFile(out)) {
                String py = python();
                if (py == null) return Api.Resp.err(503, NEEDS);
                Path spec = Files.createTempFile("c3-spec-", ".json"), tmp = dir.resolve(hash + ".part");
                try {
                    Files.writeString(spec, text);
                    U.Run r = U.run(List.of(py, "-I", tools().resolve("make-body.py").toString(), spec.toString(), tmp.toString()), null);
                    if (r.code() != 0 || !Files.isRegularFile(tmp)) return Api.Resp.err(500, "The body couldn't be made: " + r.err().lines().reduce((a, b) -> b).orElse("") + " " + (r.code() == 1 ? "" : NEEDS));
                    Files.move(tmp, out, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } finally { Files.deleteIfExists(spec); Files.deleteIfExists(tmp); }
            }
            Files.setLastModifiedTime(out, FileTime.from(Instant.now()));
            return Api.Resp.ok(U.obj("file", Store.udRel(out), "bytes", Files.size(out)));
        }
        if (q.method().equals("POST") && path.equals("spec")) {
            synchronized (Store.LOCK) {
                Map<String, Object> e = Store.IMAGES.get(U.str(q.body(), "id"));
                if (e == null || !U.truthy(e, "model")) return Api.Resp.err(404, "No such 3D model.");
                if (!(q.body().get("spec") instanceof Map<?, ?> m)) return Api.Resp.err(400, "Send {id, spec}.");
                String vid = U.str(q.body(), "variant");
                Map<String, Object> target = vid.isEmpty() || vid.equals(U.str(e, "variant_id")) ? e : Variants.list(e).stream().filter(v -> U.str(v, "id").equals(vid)).findFirst().orElse(null);
                if (target == null) return Api.Resp.err(404, "No such variant of that character.");
                target.put("character_spec", U.map(m));
                target.put("source", SOURCE);
                List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
                if (!tags.contains("3d character") && tags.size() < 12) { tags.add("3d character"); e.put("tags", tags); }
                Store.writeJson(Library.imageDir().resolve(U.str(e, "id") + ".json"), e);
                Library.writeIndex();
                return Api.Resp.ok(Library.imageOut(e));
            }
        }
        return null;
    }
}
