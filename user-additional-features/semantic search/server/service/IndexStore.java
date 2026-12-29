package pixelstudios.addons.semantic.service;

import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.dao.IndexDao;
import pixelstudios.addons.semantic.dao.IndexFiles;
import pixelstudios.addons.semantic.dao.IndexFiles.Stored;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * One embedder's index, in memory and in its files (2026-12-29, the owner): every item's numbers, split over a number of
 * files that is a power of two ({@link IndexFiles}). Saving writes only the files whose items changed, each at once. When
 * the average file grows past the limit the files double (up to the owner's maximum; at the maximum they just grow);
 * they never get fewer by themselves, only when the owner lowers the maximum below their number (then at the next save).
 * Doubling or joining writes the new set beside the old, switches info.json in one move, then deletes the old set: a stop
 * at any step leaves an index that reads. Not thread-safe: {@link Indexer} holds its lock around every call.
 */
public final class IndexStore {
    /** One item as read (see {@link Stored}). */
    public record Entry(String kind, String type, String fp, float[] vec) {}

    private final Path folder;
    private final String provider;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final TreeSet<Integer> dirty = new TreeSet<>();
    private int files, dims;
    private String set = "";
    private long bytes;   // the items' size in the files, all together
    private Map<String, Object> info = Util.obj();
    /** Keys of parts that couldn't be read at start: read again ({@link #damagedParts}). */
    private final TreeSet<Integer> damaged = new TreeSet<>();
    /** Tests only: called after each step of a save ("part", "set-written", "switched", "old-deleted"); throwing there is a stop. */
    public Consumer<String> step = s -> { };

    public IndexStore(Path dir, String provider) {
        this.folder = IndexFiles.folder(dir, provider);
        this.provider = provider;
    }

    /** What start-up found: "new" (no index yet), "read", or "converted" (from the old single file). Damaged parts are
     *  listed in {@link #damagedParts}. Half-written sets are removed. */
    public String load(int startFiles) throws IOException {
        entries.clear();
        dirty.clear();
        damaged.clear();
        bytes = 0;
        Map<String, Object> in = IndexFiles.info(folder);
        if (in != null && Util.num(in, "format") == IndexFiles.FORMAT && Files.isDirectory(folder.resolve(Util.str(in, "set")))) {
            info = in;
            set = Util.str(in, "set");
            files = (int) Util.num(in, "files");
            dims = (int) Util.num(in, SemanticKeys.DIMS);
            IndexFiles.cleanUp(folder, set);
            if (files < 1 || Integer.bitCount(files) != 1) throw new IOException("the index's info.json names " + files + " files");
            for (int n = 0; n < files; n++) {
                Path f = IndexFiles.partFile(folder.resolve(set), n);
                List<Stored> got = Files.isRegularFile(f) ? IndexFiles.decode(Files.readAllBytes(f), dims) : null;
                if (got == null) { damaged.add(n); Log.warn("Semantic index: part " + f.getFileName() + " couldn't be read; its items are read again."); continue; }
                for (Stored s : got) if (IndexFiles.part(s.key(), files) == n) put(s.key(), new Entry(s.kind(), s.type(), s.fp(), s.vec()));
            }
            dirty.clear();   // the parts that read are as on disk
            dirty.addAll(damaged);   // written again (empty) at the next save, then filled as their items are read again
            return "read";
        }
        IndexFiles.cleanUp(folder, "");
        info = Util.obj();
        set = "";
        files = startFiles;
        dims = 0;
        Map<String, Object> old = IndexDao.legacyIndex(folder.getParent(), provider);
        if (old == null) return "new";
        convert(old);
        return "converted";
    }

    /** The old single file into split files: no model is asked. Its file is deleted only once the new set was written and
     *  read back the same. */
    private void convert(Map<String, Object> old) throws IOException {
        dims = (int) Util.num(old, SemanticKeys.DIMS);
        Map<String, Object> es = Util.map(old.get(SemanticKeys.ENTRIES));
        for (Map.Entry<String, Object> e : es.entrySet()) {
            Map<String, Object> m = Util.map(e.getValue());
            float[] v = Vectors.of(Util.str(m, SemanticKeys.VEC), dims);
            if (v != null) put(e.getKey(), new Entry(Util.str(m, Keys.KIND), Util.str(m, Keys.TYPE), Util.str(m, SemanticKeys.FP), v));
        }
        info = Util.obj(SemanticKeys.LAST_SYNC, Util.map(old.get(SemanticKeys.LAST_SYNC)));
        writeSet(files);
        IndexStore back = new IndexStore(folder.getParent(), provider);
        back.readOnly();
        if (!back.same(this)) throw new IOException("the index's new files didn't read back the same; the old file is kept");
        IndexDao.dropLegacy(folder.getParent(), provider);
    }

    private void readOnly() throws IOException {
        Map<String, Object> in = IndexFiles.info(folder);
        if (in == null) throw new IOException("no info.json");
        set = Util.str(in, "set");
        files = (int) Util.num(in, "files");
        dims = (int) Util.num(in, SemanticKeys.DIMS);
        for (int n = 0; n < files; n++) {
            List<Stored> got = IndexFiles.decode(Files.readAllBytes(IndexFiles.partFile(folder.resolve(set), n)), dims);
            if (got == null) throw new IOException("part " + n + " doesn't read");
            for (Stored s : got) entries.put(s.key(), new Entry(s.kind(), s.type(), s.fp(), s.vec()));
        }
    }

    /** Whether both hold the same items, bit for bit. */
    public boolean same(IndexStore o) {
        if (o.entries.size() != entries.size() || o.dims != dims) return false;
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            Entry b = o.entries.get(e.getKey()), a = e.getValue();
            if (b == null || !a.kind().equals(b.kind()) || !a.type().equals(b.type()) || !a.fp().equals(b.fp())) return false;
            if (a.vec().length != b.vec().length) return false;
            for (int k = 0; k < a.vec().length; k++) if (Float.floatToRawIntBits(a.vec()[k]) != Float.floatToRawIntBits(b.vec()[k])) return false;
        }
        return true;
    }

    public Map<String, Entry> entries() { return entries; }
    public Entry get(String key) { return entries.get(key); }
    public int files() { return files; }
    public int dims() { return dims; }
    public String set() { return set; }
    public Map<String, Object> info() { return info; }
    public boolean hasFiles() { return !set.isEmpty(); }
    /** The parts that couldn't be read at start (their items are gone and are read again). */
    public List<Integer> damagedParts() { return List.copyOf(damaged); }
    /** Whether a key belongs to one of the damaged parts. */
    public boolean inDamaged(String key) { return damaged.contains(IndexFiles.part(key, files)); }
    /** The damaged parts were read again. */
    public void repaired() { damaged.clear(); }

    /** Sets the length of the numbers when the first item comes (or, after an embedder answered another length, forgets
     *  every item). */
    public void dims(int d) {
        if (d == dims) return;
        entries.clear();
        bytes = 0;
        dims = d;
        for (int n = 0; n < files; n++) dirty.add(n);
    }

    public void put(String key, Entry e) {
        Entry had = entries.put(key, e);
        if (had != null) bytes -= size(key, had);
        bytes += size(key, e);
        if (files > 0) dirty.add(IndexFiles.part(key, files));
    }

    public void remove(String key) {
        Entry had = entries.remove(key);
        if (had == null) return;
        bytes -= size(key, had);
        dirty.add(IndexFiles.part(key, files));
    }

    /** Forgets every item (Rebuild): the next save writes empty files. */
    public void clear() { entries.clear(); bytes = 0; for (int n = 0; n < files; n++) dirty.add(n); }

    private long size(String key, Entry e) { return IndexFiles.size(new Stored(key, e.kind(), e.type(), e.fp(), e.vec()), dims); }

    /** How many files there should be now: the maximum when there are more, doubled while the average file is past the
     *  limit (but never above the maximum), else as many as there are. */
    public int wanted(int maxFiles, long splitAboveBytes) {
        int f = Math.max(1, files);
        if (f > maxFiles) return Integer.highestOneBit(maxFiles);
        while (f * 2 <= maxFiles && bytes / f > splitAboveBytes) f *= 2;
        return f;
    }

    /** Saves what changed: only the files of changed items, or (when the number of files should change, or there are no
     *  files yet) a whole new set. info.json is written last. Answers how many part files were written. */
    public int save(int maxFiles, long splitAboveBytes, Map<String, Object> more) throws IOException {
        info.putAll(more);
        int want = wanted(maxFiles, splitAboveBytes);
        if (!hasFiles() || want != files) return writeSet(want);
        if (dirty.isEmpty()) { writeInfo(); return 0; }
        Path dir = folder.resolve(set);
        int n = 0;
        Map<Integer, List<Stored>> byPart = byPart(files, dirty);
        for (Integer part : new ArrayList<>(dirty)) {
            IndexFiles.write(IndexFiles.partFile(dir, part), IndexFiles.encode(dims, byPart.getOrDefault(part, List.of())));
            dirty.remove(part);
            n++;
            step.accept("part");
        }
        writeInfo();
        return n;
    }

    private int writeSet(int want) throws IOException {
        Path dir = IndexFiles.newSet(folder, want);
        Map<Integer, List<Stored>> byPart = byPart(want, null);
        for (int n = 0; n < want; n++) IndexFiles.write(IndexFiles.partFile(dir, n), IndexFiles.encode(dims, byPart.getOrDefault(n, List.of())));
        step.accept("set-written");
        String old = set;
        files = want;
        set = dir.getFileName().toString();
        writeInfo();
        step.accept("switched");
        if (!old.isEmpty()) pixelstudios.store.StoreFiles.deleteTree(folder.resolve(old));
        step.accept("old-deleted");
        dirty.clear();
        return want;
    }

    private Map<Integer, List<Stored>> byPart(int count, java.util.Set<Integer> only) {
        Map<Integer, List<Stored>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            int p = IndexFiles.part(e.getKey(), count);
            if (only != null && !only.contains(p)) continue;
            Entry v = e.getValue();
            out.computeIfAbsent(p, k -> new ArrayList<>()).add(new Stored(e.getKey(), v.kind(), v.type(), v.fp(), v.vec()));
        }
        return out;
    }

    private void writeInfo() throws IOException {
        info.put("format", (long) IndexFiles.FORMAT);
        info.put(SemanticKeys.PROVIDER, provider);
        info.put("set", set);
        info.put("files", (long) files);
        info.put(SemanticKeys.DIMS, (long) dims);
        info.put("items", (long) entries.size());
        IndexFiles.writeInfo(folder, info);
    }

    /** Deletes this embedder's files (Rebuild starts again from nothing). */
    public void dropFiles() {
        pixelstudios.store.StoreFiles.deleteTree(folder);
        set = "";
        dirty.clear();
        damaged.clear();
    }

    /** The bytes of every file (for the tab and the timings). */
    public long diskBytes() {
        if (set.isEmpty()) return 0;
        long n = 0;
        for (int k = 0; k < files; k++) try { n += Files.size(IndexFiles.partFile(folder.resolve(set), k)); } catch (IOException ignored) { /* missing */ }
        return n;
    }

    @Override public String toString() { return provider + ": " + entries.size() + " items in " + files + " files of " + dims + " numbers each"; }
}
