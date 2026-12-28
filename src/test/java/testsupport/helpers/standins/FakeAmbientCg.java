package testsupport.helpers.standins;

import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A stand-in for ambientCG's API (2026-12-27): four materials, one good and three a safe download must refuse, and their zips. */
public final class FakeAmbientCg extends StandIn {
    /** A small JPEG every map is made of (set by the test studio). */
    public static volatile byte[] JPG = new byte[0];
    public static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());
    /** Good: colour, height and shine maps, a preview and a 2K map that must be left out. Escape: an entry pointing outside its folder.
     *  Huge: its listed download is over the limit. Bomb: a tiny zip whose colour map unpacks to 26 MB. */
    public static final String GOOD = "Wood049", ESCAPE = "Escape001", HUGE = "Huge001", BOMB = "Bomb001";

    private static String site() { return "http://127.0.0.1:" + TestEnvironment.AC_PORT; }

    private static JsonValue asset(String id) {
        long size = id.equals(HUGE) ? 99_000_000L : 4_200_000L;
        JsonValue dl = JsonValue.obj("attribute", "1K-JPG", "fileName", id + "_1K-JPG.zip", "downloadLink", site() + "/get?file=" + id + "_1K-JPG.zip", "size", size);
        return JsonValue.obj("assetId", id, "displayName", id.equals(GOOD) ? "Wood 049" : id, "displayCategory", "Wood", "dataType", "Material", "tags", JsonValue.arr("wood", "planks"),
                "previewImage", JsonValue.obj("128-PNG", site() + "/prev/" + id + "_128.png", "256-PNG", site() + "/prev/" + id + "_256.png"),
                "downloadFolders", JsonValue.obj("default", JsonValue.obj("downloadFiletypeCategories", JsonValue.obj("zip", JsonValue.obj("downloads",
                        JsonValue.arr(JsonValue.obj("attribute", "2K-JPG", "downloadLink", site() + "/get?file=" + id + "_2K-JPG.zip", "size", 9_000_000L), dl))))));
    }

    private static byte[] zip(String id) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            Map<String, byte[]> files = new java.util.LinkedHashMap<>();
            switch (id) {
                case GOOD -> {
                    for (String m : List.of("Color", "Displacement", "Roughness")) files.put(id + "_1K-JPG_" + m + ".jpg", JPG);
                    files.put(id + "_1K-JPG_NormalGL.jpg", JPG);   // a map the 3D player doesn't use: left out
                    files.put(id + ".png", JPG);                   // its preview: left out
                    files.put(id + "_2K-JPG_Color.jpg", JPG);      // another size: left out
                    files.put(id + "_1K-JPG.usdc", new byte[] {1, 2, 3});
                }
                case ESCAPE -> { files.put(id + "_1K-JPG_Color.jpg", JPG); files.put("../" + id + "_1K-JPG_Roughness.jpg", JPG); }
                case BOMB -> files.put(id + "_1K-JPG_Color.jpg", new byte[26 * 1024 * 1024]);
                default -> files.put(id + "_1K-JPG_Color.jpg", JPG);
            }
            for (Map.Entry<String, byte[]> f : files.entrySet()) { z.putNextEntry(new ZipEntry(f.getKey())); z.write(f.getValue()); z.closeEntry(); }
        }
        return b.toByteArray();
    }

    @Override public void handle(Request r) throws Exception {
        String p = r.full();
        SEEN.add(p);
        if (r.path().equals("/api/v2/full_json")) {
            String id = r.query().getOrDefault("id", "");
            List<JsonValue> found = new ArrayList<>();
            for (String x : List.of(GOOD, ESCAPE, HUGE, BOMB)) if (id.isEmpty() ? r.query().getOrDefault("q", "").contains("wood") : x.equals(id)) found.add(asset(x));
            r.send(JsonValue.obj("foundAssets", found, "numberOfResults", found.size()));
            return;
        }
        if (r.path().equals("/get")) {
            String f = r.query().getOrDefault("file", "");
            for (String x : List.of(GOOD, ESCAPE, HUGE, BOMB)) if (f.equals(x + "_1K-JPG.zip")) { r.bytes(zip(x), "application/zip"); return; }
        }
        r.error("not found", 404);
    }
}
