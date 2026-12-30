package addontests.semanticsearch.unit;

import pixelstudios.addons.semantic.service.IndexStore;
import pixelstudios.addons.semantic.service.Vectors;
import pixelstudios.config.Config;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Random;

/**
 * Timings of the split index (2026-12-29, owner), not part of any test group: made-up items with a stand-in embedder (random
 * numbers). Run by hand with the studio's classes and the tests' on the class path:
 * {@code java -Xmx256m -cp <classes> addontests.semanticsearch.unit.IndexTimings 100000 384}. Prints how long a first save,
 * a full check (every fingerprint compared, nothing different), one edit, a start-up and one search take, and the memory used.
 */
public final class IndexTimings {
    private IndexTimings() {}

    public static void main(String[] a) throws Exception {
        int n = a.length > 0 ? Integer.parseInt(a[0]) : 100_000, dims = a.length > 1 ? Integer.parseInt(a[1]) : 384;
        Path data = Files.createTempDirectory("index-timings-");
        Config.useData(data.toRealPath());
        Path dir = Files.createDirectories(data.resolve("semantic-index"));
        Random r = new Random(1);
        IndexStore s = new IndexStore(dir, "stand-in");
        s.load(16);
        s.dims(dims);
        String[] texts = new String[n], fps = new String[n];
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        for (int k = 0; k < n; k++) {
            texts[k] = "picture: item " + k + " with a few words about it, tags and other names";
            fps[k] = HexFormat.of().formatHex(sha.digest(texts[k].getBytes(StandardCharsets.UTF_8))).substring(0, 16);
            float[] v = new float[dims];
            for (int d = 0; d < dims; d++) v[d] = (float) r.nextGaussian();
            s.put("images/i" + k, new IndexStore.Entry("images", "picture", fps[k], Vectors.unit(v)));
        }
        long t = System.nanoTime();
        int files = s.save(1024, 256 * 1024, Map.of());
        say("first save", t, files + " files, " + s.diskBytes() / (1024 * 1024) + " MB on disk");
        t = System.nanoTime();
        int differ = 0;
        for (int k = 0; k < n; k++) {
            String fp = HexFormat.of().formatHex(sha.digest(texts[k].getBytes(StandardCharsets.UTF_8))).substring(0, 16);
            if (!fp.equals(s.get("images/i" + k).fp())) differ++;
        }
        say("full check (no model call: nothing differs)", t, differ + " differ");
        float[] v = new float[dims];
        for (int d = 0; d < dims; d++) v[d] = (float) r.nextGaussian();
        s.put("images/i7", new IndexStore.Entry("images", "picture", "changed", Vectors.unit(v)));
        t = System.nanoTime();
        int wrote = s.save(1024, 256 * 1024, Map.of());
        say("one edit", t, wrote + " file written");
        s = null;
        System.gc();
        t = System.nanoTime();
        IndexStore back = new IndexStore(dir, "stand-in");
        back.load(16);
        say("start-up (read every file)", t, back.entries().size() + " items, " + back.damagedParts().size() + " damaged");
        float[] q = Vectors.unit(v);
        t = System.nanoTime();
        int over = 0;
        for (IndexStore.Entry e : back.entries().values()) if (Vectors.alike(q, e.vec()) >= 0.3) over++;
        say("one search (every item scored)", t, over + " over 0.3");
        System.gc();
        Runtime rt = Runtime.getRuntime();
        System.out.println("memory used with the index loaded: " + (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024) + " MB of " + rt.maxMemory() / (1024 * 1024) + " MB (" + back.entries().size() + " items)");
    }

    private static void say(String what, long t, String more) { System.out.printf("%-45s %8.1f ms  (%s)%n", what, (System.nanoTime() - t) / 1e6, more); }
}
