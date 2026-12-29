package pixelstudios.addons.semantic.service;

import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.dao.IndexDao;
import pixelstudios.addons.IndexSource;
import pixelstudios.ai.Embedders;
import pixelstudios.search.SearchSources;
import pixelstudios.store.ChangedItems;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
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
 * The semantic index (2026-12-13, owner; split files and a to-do list 2026-12-29): for each item of each source the
 * owner chose ({@link IndexChoices}), the numbers its embedder gave for what it reads as, with a fingerprint of that text,
 * kept in split files ({@link IndexStore}). The studio notes which items change in its to-do list
 * ({@link ChangedItems}); a search by meaning reads those first, and when the list gets long ({@link IndexLimits#TODO_MAX})
 * it is read in the background, in groups of that size ({@link IndexWork}). Nothing is compared item by item on a timer.
 * A full check (every fingerprint compared, only what differs read) runs by itself only when it is needed: a new index,
 * a backup restored, another embedder, a to-do list that is missing or damaged, damaged files (only theirs), or a studio
 * update (only the lists it ships). The owner can turn that off, and start one from the tab.
 */
public final class Indexer {
    final Object lock = new Object();   // guards everything below; never held while a model or the studio's lock is waited for
    long rebuilds;                      // counts Rebuilds: a batch read before one is thrown away
    String provider = "";
    double minScore = 0.3, closeScore = 0.75;
    IndexChoices choices = IndexChoices.read(null);
    int maxFiles = (int) IndexLimits.MAX_FILES_DEFAULT, todoMax = (int) IndexLimits.TODO_MAX_DEFAULT;
    boolean autoCheck = true;
    /** The embedder that last read lines off the to-do list: another one chosen after it hasn't seen those changes. */
    String listReader = "";
    IndexStore store;   // null with no embedder
    String problem = "";
    long retryAt;
    final IndexWork work = new IndexWork(this);
    /** How long to wait before trying again after the embedder didn't answer. */
    static final long RETRY_MS = 30_000;

    /** Reads the settings and that embedder's index, then reads the to-do list in the background when it gets long. */
    public void start() {
        Map<String, Object> s = IndexDao.settings();
        synchronized (lock) {
            provider = Util.str(s, SemanticKeys.PROVIDER);
            if (s.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (s.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            choices = IndexChoices.read(s.get(SemanticKeys.SOURCES));
            maxFiles = (int) IndexLimits.pick(s.get(SemanticKeys.MAX_FILES), IndexLimits.MAX_FILES, IndexLimits.MAX_FILES_DEFAULT);
            todoMax = (int) IndexLimits.pick(s.get(SemanticKeys.TODO_MAX), IndexLimits.TODO_MAX, IndexLimits.TODO_MAX_DEFAULT);
            autoCheck = !(s.get(SemanticKeys.AUTO_CHECK) instanceof Boolean b) || b;
            listReader = s.containsKey(SemanticKeys.LIST_READ_BY) ? Util.str(s, SemanticKeys.LIST_READ_BY) : provider;   // settings from before: as if this one read it
            open(false);
        }
        ChangedItems.onChange(work::changed);
        work.start();
    }

    /** Opens the chosen embedder's index (under lock): reads its files, or converts its old file, and notes what needs checking. */
    void open(boolean newEmbedder) {
        store = null;
        work.forgetChecks();
        if (provider.isEmpty()) return;
        store = new IndexStore(IndexDao.dir(), provider);
        try {
            String how = store.load(IndexLimits.startFiles());
            if (how.equals("new")) work.needAll("This embedder hasn't read anything yet.");
            else if (newEmbedder && !listReader.isEmpty() && !listReader.equals(provider)) work.needAll("Another embedder was chosen, and changes made meanwhile weren't read by this one.");
            if (!store.damagedParts().isEmpty()) work.needDamaged();
            if (!how.equals("new")) work.needShipped(Util.str(store.info(), SemanticKeys.SHIPPED));
            if (how.equals("converted")) Log.info("Semantic index: " + store + " (from its old single file, nothing read again)");
        } catch (IOException | RuntimeException e) {
            problem = "Its files couldn't be read (" + e.getMessage() + ").";
            store = new IndexStore(IndexDao.dir(), provider);
            work.needAll("Its files couldn't be read.");
        }
        if (!ChangedItems.trustworthy()) work.needAll("The list of changed items was " + ChangedItems.distrust() + ".");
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

    /** A note for a search's answer while new items are still being read, else "". */
    public String reading() { return work.busy() ? "Still reading new items: what isn't read yet isn't found by meaning." : ""; }

    /** Settings from Site Settings → Semantic index: {provider?, min_score?, close_score?, sources?, max_files?, todo_max?,
     *  auto_check?} (checked by the route first). Answers the status; IllegalArgumentException (nothing changed) when the
     *  lowest score would end up above the close one. */
    public Map<String, Object> set(Map<String, Object> body) throws IOException {
        synchronized (lock) {
            double lo = body.get(SemanticKeys.MIN_SCORE) instanceof Number n ? n.doubleValue() : minScore;
            double hi = body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n ? n.doubleValue() : closeScore;
            if (lo > hi) throw new IllegalArgumentException("min_score can't be above close_score.");   // one sent alone is held against the other as saved
            if (body.containsKey(SemanticKeys.PROVIDER) && !Util.str(body, SemanticKeys.PROVIDER).equals(provider)) {
                provider = Util.str(body, SemanticKeys.PROVIDER);
                problem = "";
                retryAt = 0;
                open(true);
            }
            if (body.get(SemanticKeys.MIN_SCORE) instanceof Number n) minScore = n.doubleValue();
            if (body.get(SemanticKeys.CLOSE_SCORE) instanceof Number n) closeScore = n.doubleValue();
            if (body.containsKey(SemanticKeys.MAX_FILES)) maxFiles = (int) IndexLimits.pick(body.get(SemanticKeys.MAX_FILES), IndexLimits.MAX_FILES, maxFiles);
            if (body.containsKey(SemanticKeys.TODO_MAX)) todoMax = (int) IndexLimits.pick(body.get(SemanticKeys.TODO_MAX), IndexLimits.TODO_MAX, todoMax);
            if (body.get(SemanticKeys.AUTO_CHECK) instanceof Boolean b) autoCheck = b;
            if (body.containsKey(SemanticKeys.SOURCES)) {
                IndexChoices was = choices;
                choices = choices.with(body.get(SemanticKeys.SOURCES));
                for (IndexSource src : SearchSources.all()) {
                    if (was.on(src.id()) && !choices.on(src.id())) work.dropSource(src.id());   // turned off: what was read of it goes
                    else if (choices.on(src.id()) && (!was.on(src.id()) || !was.fields(src).equals(choices.fields(src)))) work.needSource(src.id());   // turned on, or other fields: read whole
                }
            }
            if (body.containsKey(SemanticKeys.MAX_FILES) || body.containsKey(SemanticKeys.SOURCES)) work.saveSoon();   // fewer files: joined at the next save
            saveSettings();
        }
        work.wake();
        return status();
    }

    private void saveSettings() throws IOException {   // under lock
        IndexDao.saveSettings(Util.obj(SemanticKeys.PROVIDER, provider, SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore,
                SemanticKeys.SOURCES, choices.saved(), SemanticKeys.MAX_FILES, (long) maxFiles, SemanticKeys.TODO_MAX, (long) todoMax, SemanticKeys.AUTO_CHECK, autoCheck,
                SemanticKeys.LIST_READ_BY, listReader));
    }

    /** This embedder read lines off the to-do list (kept, so that another one chosen later knows to check everything). */
    void readBy(String p) throws IOException {
        synchronized (lock) { if (!p.equals(listReader)) { listReader = p; saveSettings(); } }
    }

    /** Rebuild: forgets this embedder's index and reads everything again (in the background). */
    public Map<String, Object> rebuild() {
        synchronized (lock) {
            if (store != null) { store.clear(); store.dropFiles(); rebuilds++; work.needAll("Rebuild"); work.runChecksAnyway(); }
            problem = "";
            retryAt = 0;
        }
        Map<String, Object> emptied = status();   // the answer shows the index emptied, before the reading starts
        work.wake();
        return emptied;
    }

    /** Check everything now: compares every item's fingerprint and reads only what differs (in the background). */
    public Map<String, Object> checkNow() {
        synchronized (lock) {
            if (store != null) { work.needAll("You asked for a check."); work.runChecksAnyway(); }
            problem = "";
            retryAt = 0;
        }
        work.wake();
        return status();
    }

    /** What Site Settings → Semantic index shows: in all, and for each source (on or off, its fields, how many of its
     *  items are in the index, how many wait in the to-do list). Nothing is compared to make it. */
    public Map<String, Object> status() {
        IndexChoices c;
        String p;
        synchronized (lock) { p = provider; c = choices; }
        String name = p.isEmpty() ? null : Embedders.name(p);   // outside our lock: it takes the studio's
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (IndexSource src : SearchSources.all()) totals.put(src.id(), src.items().get().size());   // outside our lock: it may take the studio's
        Map<String, Integer> waiting = waiting();
        boolean busy = work.busy();   // outside our lock, like the names above
        synchronized (lock) {
            Map<String, Integer> have = new LinkedHashMap<>();
            if (store != null) for (IndexStore.Entry e : store.entries().values()) have.merge(e.kind(), 1, Integer::sum);
            long indexed = 0, total = 0, wait = 0;
            List<Map<String, Object>> sources = new ArrayList<>();
            Map<String, Object> byKind = Util.obj();
            for (IndexSource src : SearchSources.all()) {
                boolean on = c.on(src.id());
                long n = totals.getOrDefault(src.id(), 0), read = on ? Math.min(n, have.getOrDefault(src.id(), 0)) : 0, w = on ? waiting.getOrDefault(src.id(), 0) : 0;
                if (on) { indexed += read; total += n; wait += w; }
                List<Object> all = new ArrayList<>();
                for (IndexSource.Field f : src.fields()) all.add(Util.obj(Keys.ID, f.id(), SemanticKeys.LABEL, f.label()));
                sources.add(Util.obj(Keys.ID, src.id(), SemanticKeys.LABEL, src.label(), SemanticKeys.ABOUT, src.about(), SemanticKeys.ON, on,
                        SemanticKeys.FIELDS, c.fields(src), SemanticKeys.ALL_FIELDS, all, SemanticKeys.TOTAL, n, SemanticKeys.INDEXED, read, SemanticKeys.WAITING, w));
                if (IndexChoices.DEFAULT_ON.contains(src.id())) byKind.put(src.id(), Util.obj(SemanticKeys.TOTAL, on ? n : 0L, SemanticKeys.INDEXED, read));
            }
            Map<String, Object> info = store == null ? Util.obj() : store.info();
            return Util.obj(SemanticKeys.PROVIDER, p, SemanticKeys.PROVIDER_NAME, p.isEmpty() ? "" : String.valueOf(name),
                    SemanticKeys.READY, !p.isEmpty() && name != null, SemanticKeys.EMBEDDERS, Embedders.list(),
                    SemanticKeys.INDEXED, indexed, SemanticKeys.TOTAL, total, SemanticKeys.SOURCES, sources, SemanticKeys.BY_KIND, byKind,
                    SemanticKeys.DIMS, (long) (store == null ? 0 : store.dims()), SemanticKeys.FILES, (long) (store == null || !store.hasFiles() ? 0 : store.files()),
                    SemanticKeys.LAST_SYNC, Util.map(info.get(SemanticKeys.LAST_SYNC)), SemanticKeys.SYNCING, busy, SemanticKeys.PROBLEM, problem,
                    SemanticKeys.WAITING, wait, SemanticKeys.CHECK_NEEDED, work.checkWhy(), SemanticKeys.CHECKING, work.checking(),
                    SemanticKeys.MIN_SCORE, minScore, SemanticKeys.CLOSE_SCORE, closeScore,
                    SemanticKeys.MAX_FILES, (long) maxFiles, SemanticKeys.TODO_MAX, (long) todoMax, SemanticKeys.AUTO_CHECK, autoCheck,
                    SemanticKeys.READS, "Only the sources turned on below, and in each only the fields ticked: each item's kind of thing, then those fields (hidden Catalog items are left out). Never the files themselves. Turning a source off drops what was read of it.");
        }
    }

    /** How many lines of the to-do list name each source ("*", everything, counts for none). */
    private static Map<String, Integer> waiting() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String line : ChangedItems.take().keySet()) { int k = line.indexOf('/'); if (k > 0) out.merge(line.substring(0, k), 1, Integer::sum); }
        return out;
    }

    /** The items closest in meaning to the words, of these sources ([] = all that are read), best first, those under the
     *  lowest score left out: [{id, kind (its source), score}]. The to-do list is read first (in the background when it
     *  is long: then {@link #reading} says so, and what is ready answers). */
    public List<Map<String, Object>> nearest(String words, List<String> kinds, int most) throws IOException {
        String p;
        synchronized (lock) { p = provider; }
        if (p.isEmpty() || Embedders.name(p) == null) throw new IOException("no embedder is chosen in Site Settings → Semantic index");
        work.beforeSearch();
        float[] q;
        try { q = Vectors.unit(Embedders.embed(p, List.of(words.strip())).get(0)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("stopped"); }
        List<Map<String, Object>> out = new ArrayList<>();
        synchronized (lock) {
            if (store != null) for (Map.Entry<String, IndexStore.Entry> e : store.entries().entrySet()) {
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
