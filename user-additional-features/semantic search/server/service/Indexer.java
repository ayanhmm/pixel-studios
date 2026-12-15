package pixelstudios.addons.semantic.service;

import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.dao.IndexDao;
import pixelstudios.ai.Embedders;
import pixelstudios.catalog.CatalogSearch;
import pixelstudios.store.StoreChanges;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The semantic index (2026-12-13, owner): for each picture, sound and video in the Catalog, the numbers its embedder gave
 * for what it reads as (CatalogSearch.text), with a fingerprint of that text. Keeping it current reads again only what
 * differs: a new item, one whose name, description, other names or tags changed, one whose kind of thing changed. A deleted
 * or hidden item is dropped. That check runs at start, a few seconds after the Catalog changes, before each search and on
 * Rebuild (which reads everything again); one that failed (the embedder didn't answer) is tried again 30 s later.
 */
public final class Indexer {
    /** One item as read: its list, its kind of thing, the fingerprint of the text read, its numbers (one long). */
    record Entry(String kind, String type, String fp, float[] vec) {}

    private final Object lock = new Object();   // guards everything below
    private final Object one = new Object();    // one check at a time
    private String provider = "";
    private double minScore = 0.3, closeScore = 0.75;
    private Map<String, Entry> entries = new LinkedHashMap<>();   // "images/<id>" → entry
    private int dims;
    private Map<String, Object> lastSync = U.obj();
    private String problem = "";
    private volatile boolean syncing;
    private volatile long seen = Long.MIN_VALUE;   // the studio's change number the index was last checked at
    private volatile long retryAt;   // after a check that failed (the embedder didn't answer): when to try again
    /** How long to wait before trying again after a check failed. */
    static final long RETRY_MS = 30_000;

    /** Reads the settings and that embedder's index, then keeps it current in the background. */
    public void start() {
        Map<String, Object> s = IndexDao.settings();
        synchronized (lock) {
            provider = U.str(s, SemanticKeys.PROVIDER);
            if (s.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (s.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            load();
        }
        U.daemon(() -> {
            while (true) {
                if (ready() && due()) sync();
                U.sleep(3);
            }
        });
    }

    /** Whether the Catalog changed since the last check, and no failed check is still waiting to be tried again. */
    private boolean due() { return StoreChanges.globalRev() != seen && System.currentTimeMillis() >= retryAt; }

    /** Whether an embedder is chosen and still there. */
    public boolean ready() { String p; synchronized (lock) { p = provider; } return !p.isEmpty() && Embedders.name(p) != null; }

    public double close() { synchronized (lock) { return closeScore; } }

    private void load() {   // under lock
        entries = new LinkedHashMap<>();
        dims = 0;
        lastSync = U.obj();
        if (provider.isEmpty()) return;
        Map<String, Object> ix = IndexDao.index(provider);
        if (ix == null) return;
        dims = (int) U.num(ix, SemanticKeys.DIMS);
        lastSync = U.map(ix.get(SemanticKeys.LAST_SYNC));
        Map<String, Object> es = U.map(ix.get(SemanticKeys.ENTRIES));
        for (Map.Entry<String, Object> e : es.entrySet()) {
            Map<String, Object> m = U.map(e.getValue());
            float[] v = Vectors.of(U.str(m, SemanticKeys.VEC), dims);
            if (v != null) entries.put(e.getKey(), new Entry(U.str(m, Keys.KIND), U.str(m, Keys.TYPE), U.str(m, SemanticKeys.FP), v));
        }
    }

    /** Settings from Connections → AI agents → Semantic index: {provider?, min_score?, close_score?}. Answers the status;
     *  IllegalArgumentException (nothing changed) when the lowest score would end up above the close one. */
    public Map<String, Object> set(Map<String, Object> body) throws IOException {
        synchronized (lock) {
            double lo = body.get(SemanticKeys.MIN_SCORE) instanceof Number n ? n.doubleValue() : minScore;
            double hi = body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n ? n.doubleValue() : closeScore;
            if (lo > hi) throw new IllegalArgumentException("min_score can't be above close_score.");   // one sent alone is held against the other as saved
            if (body.containsKey(SemanticKeys.PROVIDER) && !U.str(body, SemanticKeys.PROVIDER).equals(provider)) {
                provider = U.str(body, SemanticKeys.PROVIDER);
                problem = "";
                load();
                seen = Long.MIN_VALUE;   // check it soon (the background loop)
                retryAt = 0;
            }
            if (body.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            IndexDao.saveSettings(U.obj(SemanticKeys.PROVIDER, provider, SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore));
        }
        return status();
    }

    /** Rebuild: forgets this embedder's index and reads everything again (in the background). */
    public Map<String, Object> rebuild() throws IOException {
        synchronized (lock) {
            entries = new LinkedHashMap<>();
            dims = 0;
            if (!provider.isEmpty()) IndexDao.dropIndex(provider);
            problem = "";
            seen = Long.MIN_VALUE;
            retryAt = 0;
        }
        return status();
    }

    /** What the Semantic index tab shows. */
    public Map<String, Object> status() {
        List<CatalogSearch.Item> items = CatalogSearch.items(List.of());
        Map<String, Object> byKind = U.obj();
        for (String k : CatalogSearch.KINDS) byKind.put(k, U.obj(SemanticKeys.TOTAL, 0L, SemanticKeys.INDEXED, 0L));
        String p;
        synchronized (lock) { p = provider; }
        String name = p.isEmpty() ? null : Embedders.name(p);   // outside our lock: it takes the studio's
        synchronized (lock) {
            long indexed = 0;
            for (CatalogSearch.Item it : items) {
                Map<String, Object> k = U.map(byKind.get(it.kind()));
                k.put(SemanticKeys.TOTAL, (long) U.num(k, SemanticKeys.TOTAL) + 1);
                Entry e = entries.get(it.kind() + "/" + it.id());
                if (e != null && e.fp().equals(fingerprint(it.text()))) { indexed++; k.put(SemanticKeys.INDEXED, (long) U.num(k, SemanticKeys.INDEXED) + 1); }
            }
            return U.obj(SemanticKeys.PROVIDER, p, SemanticKeys.PROVIDER_NAME, p.isEmpty() ? "" : String.valueOf(name),   // p: as read above (changed meanwhile: the tab's next look shows it)
                    SemanticKeys.READY, !p.isEmpty() && name != null, SemanticKeys.EMBEDDERS, Embedders.list(),
                    SemanticKeys.INDEXED, indexed, SemanticKeys.TOTAL, (long) items.size(), SemanticKeys.BY_KIND, byKind, SemanticKeys.DIMS, (long) dims,
                    SemanticKeys.LAST_SYNC, lastSync, SemanticKeys.SYNCING, syncing, SemanticKeys.PROBLEM, problem,
                    SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore,
                    SemanticKeys.READS, "The name, description, other names and tags of each picture, sound and video in the Catalog, with what kind of thing it is (hidden ones are left out). Nothing else, and never the files themselves.");
        }
    }

    /** Brings the index up to date with the Catalog: reads what's new or changed, drops what's gone. Problems are kept for
     *  the tab to show (the index stays as it was). */
    public void sync() {
        synchronized (one) {
            long rev = StoreChanges.globalRev();
            String p;
            synchronized (lock) { p = provider; }
            if (p.isEmpty() || Embedders.name(p) == null) return;
            syncing = true;
            try {
                Map<String, CatalogSearch.Item> now = new LinkedHashMap<>();
                for (CatalogSearch.Item it : CatalogSearch.items(List.of())) now.put(it.kind() + "/" + it.id(), it);
                List<String> read = new ArrayList<>(), gone = new ArrayList<>();
                int added = 0;
                synchronized (lock) {
                    for (String k : entries.keySet()) if (!now.containsKey(k)) gone.add(k);
                    for (Map.Entry<String, CatalogSearch.Item> e : now.entrySet()) {
                        Entry had = entries.get(e.getKey());
                        if (had == null) added++;
                        if (had == null || !had.fp().equals(fingerprint(e.getValue().text()))) read.add(e.getKey());
                    }
                }
                List<float[]> vs = List.of();
                if (!read.isEmpty()) {
                    List<String> texts = new ArrayList<>();
                    for (String k : read) texts.add(now.get(k).text());
                    vs = Embedders.embed(p, texts);
                }
                synchronized (lock) {
                    if (!p.equals(provider)) return;   // changed meanwhile: its own check comes next
                    if (!vs.isEmpty() && dims != 0 && vs.get(0).length != dims) {   // the embedder now answers another length: read everything again
                        entries = new LinkedHashMap<>();
                        dims = 0;
                        seen = Long.MIN_VALUE;
                        return;
                    }
                    for (String k : gone) entries.remove(k);
                    for (int i = 0; i < read.size(); i++) {
                        CatalogSearch.Item it = now.get(read.get(i));
                        entries.put(read.get(i), new Entry(it.kind(), it.type(), fingerprint(it.text()), Vectors.unit(vs.get(i))));
                    }
                    if (!vs.isEmpty()) dims = vs.get(0).length;
                    if (!read.isEmpty() || !gone.isEmpty() || lastSync.isEmpty()) {
                        lastSync = U.obj(SemanticKeys.ADDED, (long) added, SemanticKeys.CHANGED, (long) (read.size() - added), SemanticKeys.REMOVED, (long) gone.size(), Keys.AT, U.stamp());
                        save();
                    }
                    problem = "";
                    seen = rev;
                    retryAt = 0;
                }
            } catch (IOException | RuntimeException e) {
                synchronized (lock) { problem = e.getMessage() == null ? e.toString() : e.getMessage(); retryAt = System.currentTimeMillis() + RETRY_MS; }   // tried again later, not only after the Catalog changes
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                syncing = false;
            }
        }
    }

    private void save() throws IOException {   // under lock
        Map<String, Object> es = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : entries.entrySet())
            es.put(e.getKey(), U.obj(Keys.KIND, e.getValue().kind(), Keys.TYPE, e.getValue().type(), SemanticKeys.FP, e.getValue().fp(), SemanticKeys.VEC, Vectors.text(e.getValue().vec())));
        IndexDao.saveIndex(provider, U.obj(SemanticKeys.PROVIDER, provider, SemanticKeys.DIMS, (long) dims, SemanticKeys.LAST_SYNC, lastSync, SemanticKeys.ENTRIES, es));
    }

    /** The items closest in meaning to the words, best first, those under the lowest score left out. What changed since the
     *  last check is read first, unless a check is already running (then the index as it is answers). */
    public List<Map<String, Object>> nearest(String words, List<String> kinds, int most) throws IOException {
        String p;
        synchronized (lock) { p = provider; }
        if (p.isEmpty() || Embedders.name(p) == null) throw new IOException("no embedder is chosen in Connections → AI agents → Semantic index");
        if (!syncing && due()) sync();
        float[] q;
        try { q = Vectors.unit(Embedders.embed(p, List.of(words.strip())).get(0)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("stopped"); }
        List<Map<String, Object>> out = new ArrayList<>();
        synchronized (lock) {
            for (Map.Entry<String, Entry> e : entries.entrySet()) {
                if (!kinds.isEmpty() && !kinds.contains(e.getValue().kind())) continue;
                double s = Vectors.alike(q, e.getValue().vec());
                if (s >= minScore) out.add(U.obj(Keys.ID, e.getKey().substring(e.getKey().indexOf('/') + 1), Keys.KIND, e.getValue().kind(), Keys.SCORE, s));
            }
        }
        out.sort(Comparator.comparingDouble((Map<String, Object> m) -> -U.num(m, Keys.SCORE)));
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }

    static String fingerprint(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 16); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
