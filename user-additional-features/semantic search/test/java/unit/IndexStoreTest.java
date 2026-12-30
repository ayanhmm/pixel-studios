package addontests.semanticsearch.unit;

import pixelstudios.addons.semantic.dao.IndexFiles;
import pixelstudios.addons.semantic.service.IndexStore;
import pixelstudios.addons.semantic.service.Vectors;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-29, owner): the semantic index in split files. One edit writes one file; the files double as the
 * index grows and are joined when the owner lowers the most; a stop at any step of a switch leaves an index that reads;
 * a damaged file loses only its own items; the old single file is converted with no model, bit for bit, and searches
 * give the same scores after. Made-up items in a folder of their own.
 */
public final class IndexStoreTest {
    private IndexStoreTest() {}

    private static final String P = "stand-in";
    private static final int DIMS = 8;

    public static void run() {
        try {
            oneEditOneFile();
            doublingAndJoining();
            stopAtEachStep();
            damagedFile();
            conversion();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static Path dir() throws IOException { return Files.createTempDirectory(Config.ud(), "semantic-index-"); }

    private static float[] vec(Random r) { float[] v = new float[DIMS]; for (int k = 0; k < DIMS; k++) v[k] = (float) r.nextGaussian(); return Vectors.unit(v); }

    private static IndexStore.Entry entry(Random r) { return new IndexStore.Entry("images", "picture", Long.toHexString(r.nextLong()), vec(r)); }

    private static IndexStore filled(Path dir, int n, long seed) throws IOException {
        IndexStore s = new IndexStore(dir, P);
        eq(s.load(16), "new");
        s.dims(DIMS);
        Random r = new Random(seed);
        for (int k = 0; k < n; k++) s.put("images/i" + k, entry(r));
        s.save(1024, 256 * 1024, Util.obj());
        return s;
    }

    private static List<Path> parts(Path dir) throws IOException {
        Path set = IndexFiles.folder(dir, P).resolve(Util.str(IndexFiles.info(IndexFiles.folder(dir, P)), "set"));
        try (Stream<Path> fs = Files.list(set)) { return fs.sorted().toList(); }
    }

    private static List<byte[]> bytes(List<Path> ps) throws IOException { List<byte[]> out = new ArrayList<>(); for (Path p : ps) out.add(Files.readAllBytes(p)); return out; }

    private static IndexStore reopen(Path dir) throws IOException { IndexStore s = new IndexStore(dir, P); s.load(16); return s; }

    /** One changed item: one file written, the others byte for byte as they were; it reads back after a restart. */
    private static void oneEditOneFile() throws IOException {
        Path dir = dir();
        IndexStore s = filled(dir, 200, 1);
        eq((long) s.files(), 16L);
        List<byte[]> before = bytes(parts(dir));
        s.put("images/i7", entry(new Random(99)));
        eq((long) s.save(1024, 256 * 1024, Util.obj()), 1L);
        List<byte[]> after = bytes(parts(dir));
        int changed = 0;
        for (int k = 0; k < before.size(); k++) if (!java.util.Arrays.equals(before.get(k), after.get(k))) changed++;
        eq((long) changed, 1L);
        IndexStore back = reopen(dir);
        check(back.same(s) && back.entries().size() == 200, back);
        s.remove("images/i8");
        eq((long) s.save(1024, 256 * 1024, Util.obj()), 1L);
        check(reopen(dir).get("images/i8") == null, "a removed item stays removed");
        Map<String, Object> info = IndexFiles.info(IndexFiles.folder(dir, P));
        check(Util.num(info, "items") == 199 && Util.num(info, "files") == 16 && Util.num(info, "dims") == DIMS, info);
    }

    /** Past the average size the files double (up to the most); lowering the most joins them at the next save. */
    private static void doublingAndJoining() throws IOException {
        Path dir = dir();
        IndexStore s = filled(dir, 2000, 2);
        long per = s.diskBytes() / 2000;
        int files = s.save(1024, per * 2000 / 16 / 3, Util.obj());   // average file now three times the limit: 16 → 64
        check(files == 64 && s.files() == 64 && parts(dir).size() == 64, s);
        check(reopen(dir).same(s), "doubled, every item still there");
        eq((long) s.save(64, 1, Util.obj()), 0L);   // at the most it only grows
        eq((long) s.files(), 64L);
        eq((long) s.save(16, 1, Util.obj()), 16L);   // the owner lowered the most
        check(s.files() == 16 && parts(dir).size() == 16 && reopen(dir).same(s), s);
        try (Stream<Path> sets = Files.list(IndexFiles.folder(dir, P))) { eq(sets.filter(Files::isDirectory).count(), 1L); }   // the old set is gone
        s.remove("images/i1");
        s.save(1024, Long.MAX_VALUE, Util.obj());
        eq((long) s.files(), 16L);   // never fewer by itself
    }

    /** A stop after each step of a switch to a new set: the next start reads an index with every item, and leaves one set. */
    private static void stopAtEachStep() throws IOException {
        for (String at : List.of("set-written", "switched", "old-deleted")) {
            Path dir = dir();
            IndexStore s = filled(dir, 500, 3);
            int want = s.wanted(1024, 1);
            s.step = st -> { if (st.equals(at)) throw new IllegalStateException("stopped at " + at); };
            boolean stopped = false;
            try { s.save(1024, 1, Util.obj()); } catch (IllegalStateException e) { stopped = true; }
            check(stopped, at);
            IndexStore back = reopen(dir);
            check(back.entries().size() == 500 && back.same(s) && back.damagedParts().isEmpty(), at + ": " + back);
            check(want > 16 && back.files() == (at.equals("set-written") ? 16 : want), at + ": " + back.files());
            try (Stream<Path> sets = Files.list(IndexFiles.folder(dir, P))) { eq(sets.filter(Files::isDirectory).count(), 1L); }
        }
        // a part written half: the old file stays (writes go to a .tmp first, moved in place)
        Path dir = dir();
        IndexStore s = filled(dir, 50, 4);
        Path half = parts(dir).get(3).resolveSibling("0003.bin.tmp");
        Files.writeString(half, "half");
        check(reopen(dir).same(s), "a half-written part is ignored");
    }

    /** A damaged file: its own items are lost and marked to read again, the rest read. */
    private static void damagedFile() throws IOException {
        Path dir = dir();
        IndexStore s = filled(dir, 300, 5);
        Path bad = parts(dir).get(5);
        byte[] raw = Files.readAllBytes(bad);
        raw[raw.length / 2] ^= 0x5a;
        Files.write(bad, raw);
        IndexStore back = reopen(dir);
        long lost = s.entries().keySet().stream().filter(k -> IndexFiles.part(k, 16) == 5).count();
        check(lost > 0 && back.damagedParts().equals(List.of(5)) && back.entries().size() == 300 - lost, back);
        check(s.entries().keySet().stream().filter(k -> IndexFiles.part(k, 16) == 5).allMatch(back::inDamaged), "its keys are the ones to read again");
        check(s.entries().keySet().stream().filter(k -> IndexFiles.part(k, 16) != 5).noneMatch(back::inDamaged), "the others aren't");
        Files.writeString(bad, "");
        check(reopen(dir).damagedParts().equals(List.of(5)), "an empty file is damaged too");
    }

    /** The old index-<embedder>.json: converted with no model, bit for bit; the old file deleted only once read back. */
    private static void conversion() throws IOException {
        Path dir = dir();
        Random r = new Random(6);
        Map<String, Object> entries = Util.obj();
        List<float[]> vs = new ArrayList<>();
        for (int k = 0; k < 120; k++) {
            float[] v = vec(r);
            vs.add(v);
            entries.put("audio/a" + k, Util.obj("kind", "audio", "type", "sound effect", "fp", "f" + k, "vec", Vectors.text(v)));
        }
        Path legacy = IndexFiles.legacy(dir, P);
        Files.writeString(legacy, Json.write(Util.obj("dims", (long) DIMS, "entries", entries, "last_sync", Util.obj("added", 120L))));
        float[] query = vec(r);
        IndexStore s = new IndexStore(dir, P);
        eq(s.load(16), "converted");
        check(!Files.exists(legacy) && s.hasFiles() && s.entries().size() == 120, s);
        for (int k = 0; k < 120; k++) {
            float[] got = s.get("audio/a" + k).vec();
            for (int d = 0; d < DIMS; d++) eq((long) Float.floatToRawIntBits(got[d]), (long) Float.floatToRawIntBits(vs.get(k)[d]));
            eq(Vectors.alike(query, got), Vectors.alike(query, vs.get(k)));   // the same score for a search
        }
        check(s.get("audio/a3").fp().equals("f3") && s.get("audio/a3").type().equals("sound effect"), s.get("audio/a3"));
        IndexStore back = reopen(dir);
        check(back.same(s), "read back after a restart");
        // an old item whose numbers do not read is left out (no model is asked for it)
        Path dir2 = dir();
        Files.writeString(IndexFiles.legacy(dir2, P), "{\"dims\": 8, \"entries\": {\"x/y\": {\"vec\": \"not numbers\"}}}");
        IndexStore t = new IndexStore(dir2, P);
        eq(t.load(16), "converted");
        check(t.entries().isEmpty(), t);
    }
}
