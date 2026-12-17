package pixelstudios.addons.semantic.service;

import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.dao.IndexDao;
import pixelstudios.addons.IndexSource;
import pixelstudios.ai.Embedders;
import pixelstudios.search.SearchSources;
import pixelstudios.store.StoreChanges;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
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
 * The semantic index (2026-12-13, owner): for each item of each source the owner chose ({@link IndexChoices}; by default
 * the Catalog's pictures, sounds and videos), the numbers its embedder gave for what it reads as (the chosen fields,
 * {@link IndexSource#text}), with a fingerprint of that text. Keeping it current reads again only what differs: a new item,
 * one whose chosen fields changed, one whose kind of thing changed. A deleted or hidden item, or one of a source turned
 * off, is dropped. That check runs at start, a few seconds after the studio changes, once a minute (some edits, such as a
 * guide's, don't count as a change), before each search and on Rebuild (which reads everything again); one that failed
 * (the embedder didn't answer) is tried again 30 s later. Entries are keyed "source/id", as the Catalog's were before.
 */
public final class Indexer {
    /** One item as read: its source, its kind of thing, the fingerprint of the text read, its numbers (one long). */
    record Entry(String kind, String type, String fp, float[] vec) {}

    /** One item as it reads now. */
    private record Piece(String source, String type, String text) {}

    private final Object lock = new Object();   // guards everything below
    private final Object one = new Object();    // one check at a time
    private String provider = "";
    private double minScore = 0.3, closeScore = 0.75;
    private IndexChoices choices = IndexChoices.read(null);
    private Map<String, Entry> entries = new LinkedHashMap<>();   // "<source>/<id>" → entry
    private int dims;
    private Map<String, Object> lastSync = Util.obj();
    private String problem = "";
    private volatile boolean syncing;
    private volatile long seen = Long.MIN_VALUE;   // the studio's change number the index was last checked at
    private volatile long retryAt;   // after a check that failed (the embedder didn't answer): when to try again
    private volatile long checkedAt;   // when the last check finished
    /** How long to wait before trying again after a check failed. */
    static final long RETRY_MS = 30_000;
    /** How often to check even when the studio says nothing changed (a guide's or a card's edit may not say so). */
    static final long RECHECK_MS = 60_000;

    /** Reads the settings and that embedder's index, then keeps it current in the background. */
    public void start() {
        Map<String, Object> s = IndexDao.settings();
        synchronized (lock) {
            provider = Util.str(s, SemanticKeys.PROVIDER);
            if (s.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (s.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            choices = IndexChoices.read(s.get(SemanticKeys.SOURCES));
            load();
        }
        Util.daemon(() -> {
            while (true) {
                if (ready() && due()) sync();
                Util.sleep(3);
            }
        });
    }

    /** Whether the studio changed since the last check (or a minute passed), and no failed check is still waiting to be tried again. */
    private boolean due() {
        long now = System.currentTimeMillis();
        return (StoreChanges.globalRev() != seen || now - checkedAt >= RECHECK_MS) && now >= retryAt;
    }

    /** The sources the index reads (ids). */
    public List<String> indexed() {
        IndexChoices c;
        synchronized (lock) { c = choices; }
        return SearchSources.all().stream().map(IndexSource::id).filter(c::on).toList();
    }

    /** Whether an embedder is chosen and still there. */
    public boolean ready() { String p; synchronized (lock) { p = provider; } return !p.isEmpty() && Embedders.name(p) != null; }

    public double close() { synchronized (lock) { return closeScore; } }

    private void load() {   // under lock
        entries = new LinkedHashMap<>();
        dims = 0;
        lastSync = Util.obj();
        if (provider.isEmpty()) return;
        Map<String, Object> ix = IndexDao.index(provider);
        if (ix == null) return;
        dims = (int) Util.num(ix, SemanticKeys.DIMS);
        lastSync = Util.map(ix.get(SemanticKeys.LAST_SYNC));
        Map<String, Object> es = Util.map(ix.get(SemanticKeys.ENTRIES));
        for (Map.Entry<String, Object> e : es.entrySet()) {
            Map<String, Object> m = Util.map(e.getValue());
            float[] v = Vectors.of(Util.str(m, SemanticKeys.VEC), dims);
            if (v != null) entries.put(e.getKey(), new Entry(Util.str(m, Keys.KIND), Util.str(m, Keys.TYPE), Util.str(m, SemanticKeys.FP), v));
        }
    }

    /** Settings from Connections → AI agents → Semantic index: {provider?, min_score?, close_score?, sources?} (sources
     *  checked with {@link IndexChoices#error} first). Answers the status;
     *  IllegalArgumentException (nothing changed) when the lowest score would end up above the close one. */
    public Map<String, Object> set(Map<String, Object> body) throws IOException {
        synchronized (lock) {
            double lo = body.get(SemanticKeys.MIN_SCORE) instanceof Number n ? n.doubleValue() : minScore;
            double hi = body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n ? n.doubleValue() : closeScore;
            if (lo > hi) throw new IllegalArgumentException("min_score can't be above close_score.");   // one sent alone is held against the other as saved
            if (body.containsKey(SemanticKeys.PROVIDER) && !Util.str(body, SemanticKeys.PROVIDER).equals(provider)) {
                provider = Util.str(body, SemanticKeys.PROVIDER);
                problem = "";
                load();
                seen = Long.MIN_VALUE;   // check it soon (the background loop)
                retryAt = 0;
            }
            if (body.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            if (body.containsKey(SemanticKeys.SOURCES)) {
                choices = choices.with(body.get(SemanticKeys.SOURCES));
                seen = Long.MIN_VALUE;   // read what was turned on, drop what was turned off (the background loop)
                retryAt = 0;
            }
            IndexDao.saveSettings(Util.obj(SemanticKeys.PROVIDER, provider, SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore,
                    SemanticKeys.SOURCES, choices.saved()));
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

    /** What the Semantic index tab shows: in all, and for each source (on or off, the fields it reads, how many of its
     *  items are read). by_kind (the Catalog's three lists) is kept for pages from before sources could be chosen. */
    public Map<String, Object> status() {
        IndexChoices c;
        String p;
        synchronized (lock) { p = provider; c = choices; }
        String name = p.isEmpty() ? null : Embedders.name(p);   // outside our lock: it takes the studio's
        List<Map<String, Object>> sources = new ArrayList<>();
        Map<String, Map<String, String>> fps = new LinkedHashMap<>();   // source → key → fingerprint now (sources that are on)
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (IndexSource src : SearchSources.all()) {
            List<IndexSource.Item> items = src.items().get();   // outside our lock: it may take the studio's
            totals.put(src.id(), items.size());
            if (!c.on(src.id())) continue;
            Map<String, String> f = new LinkedHashMap<>();
            List<String> fields = c.fields(src);
            for (IndexSource.Item it : items) f.put(src.id() + "/" + it.id(), fingerprint(src.text(it, fields)));
            fps.put(src.id(), f);
        }
        synchronized (lock) {
            long indexed = 0, total = 0;
            Map<String, Object> byKind = Util.obj();
            for (IndexSource src : SearchSources.all()) {
                boolean on = fps.containsKey(src.id());
                long read = 0;
                if (on) for (Map.Entry<String, String> e : fps.get(src.id()).entrySet()) { Entry had = entries.get(e.getKey()); if (had != null && had.fp().equals(e.getValue())) read++; }
                long n = totals.getOrDefault(src.id(), 0);
                if (on) { indexed += read; total += n; }
                List<Object> all = new ArrayList<>();
                for (IndexSource.Field f : src.fields()) all.add(Util.obj(Keys.ID, f.id(), SemanticKeys.LABEL, f.label()));
                sources.add(Util.obj(Keys.ID, src.id(), SemanticKeys.LABEL, src.label(), SemanticKeys.ABOUT, src.about(), SemanticKeys.ON, on,
                        SemanticKeys.FIELDS, c.fields(src), SemanticKeys.ALL_FIELDS, all, SemanticKeys.TOTAL, n, SemanticKeys.INDEXED, on ? read : 0L));
                if (IndexChoices.DEFAULT_ON.contains(src.id())) byKind.put(src.id(), Util.obj(SemanticKeys.TOTAL, on ? n : 0L, SemanticKeys.INDEXED, on ? read : 0L));
            }
            return Util.obj(SemanticKeys.PROVIDER, p, SemanticKeys.PROVIDER_NAME, p.isEmpty() ? "" : String.valueOf(name),   // p: as read above (changed meanwhile: the tab's next look shows it)
                    SemanticKeys.READY, !p.isEmpty() && name != null, SemanticKeys.EMBEDDERS, Embedders.list(),
                    SemanticKeys.INDEXED, indexed, SemanticKeys.TOTAL, total, SemanticKeys.SOURCES, sources, SemanticKeys.BY_KIND, byKind, SemanticKeys.DIMS, (long) dims,
                    SemanticKeys.LAST_SYNC, lastSync, SemanticKeys.SYNCING, syncing, SemanticKeys.PROBLEM, problem,
                    SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore,
                    SemanticKeys.READS, "Only the sources turned on below, and in each only the fields ticked: each item's kind of thing, then those fields (hidden Catalog items are left out). Never the files themselves. Turning a source off drops what was read of it.");
        }
    }

    /** Brings the index up to date with the sources that are on: reads what's new or changed, drops what's gone (or turned
     *  off). Problems are kept for the tab to show (the index stays as it was). */
    public void sync() {
        synchronized (one) {
            long rev = StoreChanges.globalRev();
            String p;
            IndexChoices c;
            synchronized (lock) { p = provider; c = choices; }
            if (p.isEmpty() || Embedders.name(p) == null) return;
            syncing = true;
            try {
                Map<String, Piece> now = new LinkedHashMap<>();
                for (IndexSource src : SearchSources.all()) {
                    if (!c.on(src.id())) continue;
                    List<String> fields = c.fields(src);
                    for (IndexSource.Item it : src.items().get()) now.put(src.id() + "/" + it.id(), new Piece(src.id(), it.type(), src.text(it, fields)));
                }
                List<String> read = new ArrayList<>(), gone = new ArrayList<>();
                int added = 0;
                synchronized (lock) {
                    for (String k : entries.keySet()) if (!now.containsKey(k)) gone.add(k);
                    for (Map.Entry<String, Piece> e : now.entrySet()) {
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
                    if (!p.equals(provider) || c != choices) return;   // changed meanwhile: its own check comes next
                    if (!vs.isEmpty() && dims != 0 && vs.get(0).length != dims) {   // the embedder now answers another length: read everything again
                        entries = new LinkedHashMap<>();
                        dims = 0;
                        seen = Long.MIN_VALUE;
                        return;
                    }
                    for (String k : gone) entries.remove(k);
                    for (int i = 0; i < read.size(); i++) {
                        Piece it = now.get(read.get(i));
                        entries.put(read.get(i), new Entry(it.source(), it.type(), fingerprint(it.text()), Vectors.unit(vs.get(i))));
                    }
                    if (!vs.isEmpty()) dims = vs.get(0).length;
                    if (!read.isEmpty() || !gone.isEmpty() || lastSync.isEmpty()) {
                        lastSync = Util.obj(SemanticKeys.ADDED, (long) added, SemanticKeys.CHANGED, (long) (read.size() - added), SemanticKeys.REMOVED, (long) gone.size(), Keys.AT, Util.stamp());
                        save();
                    }
                    problem = "";
                    seen = rev;
                    retryAt = 0;
                    checkedAt = System.currentTimeMillis();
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
            es.put(e.getKey(), Util.obj(Keys.KIND, e.getValue().kind(), Keys.TYPE, e.getValue().type(), SemanticKeys.FP, e.getValue().fp(), SemanticKeys.VEC, Vectors.text(e.getValue().vec())));
        IndexDao.saveIndex(provider, Util.obj(SemanticKeys.PROVIDER, provider, SemanticKeys.DIMS, (long) dims, SemanticKeys.LAST_SYNC, lastSync, SemanticKeys.ENTRIES, es));
    }

    /** The items closest in meaning to the words, of these sources ([] = all that are read), best first, those under the
     *  lowest score left out: [{id, kind (its source), score}]. What changed since the last check is read first, unless a
     *  check is already running (then the index as it is answers). */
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
                if (s >= minScore) out.add(Util.obj(Keys.ID, e.getKey().substring(e.getKey().indexOf('/') + 1), Keys.KIND, e.getValue().kind(), Keys.SCORE, s));
            }
        }
        out.sort(Comparator.comparingDouble((Map<String, Object> m) -> -Util.num(m, Keys.SCORE)));
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }

    static String fingerprint(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 16); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
