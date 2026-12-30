package pixelstudios.addons.semantic.service;

import pixelstudios.addons.IndexSource;
import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.ai.Embedders;
import pixelstudios.search.SearchSources;
import pixelstudios.store.ChangedItems;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The index's reading (2026-12-29, the owner): the to-do list ({@link ChangedItems}) read before a search, or in the
 * background once it is as long as the owner's maximum, in groups of that size; and the full checks, one source at a
 * time, that compare every fingerprint and send the model only what differs. A line leaves the list only once its items'
 * files are saved, and only if the item didn't change again meanwhile. When the model fails the lines stay, and the work
 * is tried again {@link Indexer#RETRY_MS} later. One job runs at a time.
 */
final class IndexWork {
    private final Indexer ix;
    private final Object one = new Object(), signal = new Object();
    private boolean woken;
    // what needs checking (under ix.lock)
    private String allWhy;                                       // every source, and why (null: not needed)
    private final Set<String> sources = new LinkedHashSet<>();   // these sources whole
    private boolean damaged, anyway, saveSoon;
    private String shippedWas;                                   // the stamp the index was made at (null: no look needed)
    private volatile boolean running, checking, backlog;

    /** One item to read: its key, source, kind of thing, text and that text's fingerprint. */
    private record Need(String key, String kind, String type, String text, String fp) {}

    IndexWork(Indexer ix) { this.ix = ix; }

    void start() { Util.daemon(this::loop); wake(); }

    /** The studio added a line to the to-do list. */
    void changed() { wake(); }

    void wake() { synchronized (signal) { woken = true; signal.notifyAll(); } }

    /** Whether something is being read, or waits to be (a search then says so). */
    boolean busy() {
        if (running || backlog) return true;
        return ix.ready() && checksPending();   // ready() outside ix.lock: it takes the studio's (never call this under ix.lock)
    }

    /** A check asked for that will run (not one turned off, nor one waiting to be tried again after a failure). */
    private boolean checksPending() {
        synchronized (ix.lock) { return checksWaiting() && (ix.autoCheck || anyway) && System.currentTimeMillis() >= ix.retryAt; }
    }
    boolean checking() { return checking; }

    // ---- what needs checking (called under ix.lock)
    void forgetChecks() { allWhy = null; sources.clear(); damaged = false; shippedWas = null; anyway = false; }
    void needAll(String why) { if (allWhy == null) allWhy = why; }
    void needSource(String id) { sources.add(id); }
    void needDamaged() { damaged = true; }
    void needShipped(String was) { shippedWas = was; }
    void runChecksAnyway() { anyway = true; }
    void saveSoon() { saveSoon = true; }
    private boolean checksWaiting() { return allWhy != null || !sources.isEmpty() || damaged; }

    /** Why a full check is needed and hasn't run (the owner turned them off), or "". */
    String checkWhy() { synchronized (ix.lock) { return checksWaiting() && !ix.autoCheck && !anyway ? (allWhy != null ? allWhy : "Some lists changed in a way the list of changes can't tell (" + String.join(", ", sources) + ").") : ""; } }

    /** A source turned off: what was read of it goes (under ix.lock). */
    void dropSource(String id) {
        if (ix.store == null) return;
        for (String k : new ArrayList<>(ix.store.entries().keySet())) if (k.startsWith(id + "/")) ix.store.remove(k);
        sources.remove(id);
        saveSoon = true;
    }

    /** How long a search waits for a job already running before it answers from what is read. */
    static final long SEARCH_WAIT_MS = 10_000;

    private void loop() {
        while (true) {
            synchronized (signal) {
                if (!woken) try { signal.wait(5_000); } catch (InterruptedException e) { return; }
                woken = false;
            }
            try { tick(); } catch (RuntimeException e) { Log.warn("Semantic index: " + e); }
        }
    }

    private void tick() {
        if (!ix.ready() || System.currentTimeMillis() < ix.retryAt) return;
        synchronized (one) {
            running = true;
            try {
                lookAtShipped();
                boolean checks;
                synchronized (ix.lock) { checks = checksWaiting() && (ix.autoCheck || anyway); }
                if (checks) runChecks();
                if (backlog || ChangedItems.size() >= todoMax()) { if (clearTodo(Integer.MAX_VALUE)) backlog = false; }
                boolean save;
                synchronized (ix.lock) { save = saveSoon && ix.store != null; saveSoon = false; }
                if (save) save();
                synchronized (ix.lock) { ix.problem = ""; }
            } catch (IOException | RuntimeException e) {
                synchronized (ix.lock) { ix.problem = e.getMessage() == null ? e.toString() : e.getMessage(); ix.retryAt = System.currentTimeMillis() + Indexer.RETRY_MS; }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally { running = false; checking = false; }
        }
    }

    /** Before a search: the to-do list is read now, unless it holds more than a few groups (then in the background, and
     *  the search answers from what is ready). A job already running, or a check asked for, is waited for ten seconds at most. */
    void beforeSearch() {
        if (!ix.ready() || System.currentTimeMillis() < ix.retryAt) return;   // after a failure: tried again later, not by every search
        if (checksPending()) wake();   // a source turned on or its fields changed: read before answering, as before the to-do list
        for (long until = System.currentTimeMillis() + SEARCH_WAIT_MS; (running || checksPending()) && System.currentTimeMillis() < until; )
            try { Thread.sleep(25); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        if (running || checksPending()) return;   // a long job (a Rebuild, a big check): the search answers from what is read, and says so
        synchronized (one) {
            running = true;
            try { if (!clearTodo(4 * todoMax())) { backlog = true; wake(); } }
            catch (IOException | RuntimeException e) {   // the search still answers from what was read
                synchronized (ix.lock) { ix.problem = e.getMessage() == null ? e.toString() : e.getMessage(); ix.retryAt = System.currentTimeMillis() + Indexer.RETRY_MS; }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { running = false; }
        }
    }

    private int todoMax() { synchronized (ix.lock) { return ix.todoMax; } }

    /** Reads the to-do list: at most {@code budget} items are sent to the model; answers whether the list was read whole. */
    private boolean clearTodo(int budget) throws IOException, InterruptedException {
        Map<String, Long> snap = ChangedItems.take();
        IndexChoices c;
        synchronized (ix.lock) {
            c = ix.choices;
            if (snap.containsKey(ChangedItems.EVERYTHING)) needAll("A backup was brought back.");
        }
        Batch b = new Batch(c);
        Map<String, Long> finished = new LinkedHashMap<>();
        for (Map.Entry<String, Long> line : snap.entrySet()) {
            String l = line.getKey();
            if (l.equals(ChangedItems.EVERYTHING)) continue;   // left for the full check, which removes it
            String src = l.substring(0, l.indexOf('/')), id = l.substring(l.indexOf('/') + 1);
            IndexSource s = SearchSources.get(src);
            if (s != null && c.on(src)) {
                for (String key : id.equals("*") ? b.keysOf(s) : List.of(l)) {
                    b.plan(s, key);
                    if (b.full()) { budget -= b.flush(); if (budget <= 0) { b.flush(); ChangedItems.done(finished); ix.readBy(b.provider); return false; } }
                }
            }
            finished.put(l, line.getValue());   // (a source that is off, or gone: its line is dropped)
        }
        b.flush();
        ChangedItems.done(finished);
        if (!finished.isEmpty()) ix.readBy(b.provider);
        return true;
    }

    /** The full checks that are needed, one source at a time. */
    private void runChecks() throws IOException, InterruptedException {
        boolean all, dmg;
        Set<String> some;
        synchronized (ix.lock) { all = allWhy != null; dmg = damaged; some = new LinkedHashSet<>(sources); }
        checking = true;
        Map<String, Long> snap = all ? ChangedItems.take() : Map.of();
        IndexChoices c;
        synchronized (ix.lock) { c = ix.choices; }
        Batch b = new Batch(c);
        for (IndexSource s : SearchSources.all()) {
            if (!c.on(s.id())) continue;
            boolean whole = all || some.contains(s.id());
            if (!whole && !dmg) continue;
            for (String key : b.keysOf(s)) {
                if (!whole) { boolean in; synchronized (ix.lock) { in = ix.store != null && ix.store.inDamaged(key); } if (!in) continue; }
                b.plan(s, key);
                if (b.full()) b.flush();
            }
            b.flush();   // one source at a time: saved before the next is read
        }
        if (all) synchronized (ix.lock) {   // what belongs to no source that is on any more
            if (ix.store != null) for (String k : new ArrayList<>(ix.store.entries().keySet())) { String src = k.substring(0, k.indexOf('/')); if (SearchSources.get(src) == null || !c.on(src)) ix.store.remove(k); }
        }
        String stamp = IndexLimits.shippedStamp();
        synchronized (ix.lock) {
            if (b.rebuilds != ix.rebuilds) return;   // Rebuild came meanwhile: its own check runs next, from empty
            if (ix.store != null) { if (dmg || all) ix.store.repaired(); ix.store.info().put(SemanticKeys.SHIPPED, stamp); }
            if (all) allWhy = null;
            sources.removeAll(some);
            if (dmg) damaged = false;
            anyway = false;
        }
        save();
        if (all) { ChangedItems.trusted(); ChangedItems.done(snap); ix.readBy(b.provider); }
    }

    /** After an update of the studio (its shipped files changed since the index was made): only the lists it ships are compared. */
    private void lookAtShipped() {
        String was;
        synchronized (ix.lock) { was = shippedWas; shippedWas = null; }
        if (was == null) return;
        String now = IndexLimits.shippedStamp();
        synchronized (ix.lock) {
            if (!was.isEmpty() && !now.equals(was)) for (String s : IndexLimits.shippedSources()) if (SearchSources.get(s) != null) sources.add(s);
            if (ix.store != null && was.isEmpty() && !now.isEmpty()) { ix.store.info().put(SemanticKeys.SHIPPED, now); saveSoon = true; }   // an index from before: from now on
        }
    }

    private void save() throws IOException {
        synchronized (ix.lock) { if (ix.store != null && ix.store.dims() > 0) ix.store.save(ix.maxFiles, IndexLimits.splitAboveBytes(), Util.obj()); }
    }

    /** What is to be read, gathered and sent to the model in groups of the to-do list's maximum. */
    private final class Batch {
        private final IndexChoices c;
        private final String provider;
        private final IndexStore store;
        private final List<Need> needs = new ArrayList<>();
        private final Map<String, Map<String, IndexSource.Item>> items = new LinkedHashMap<>();
        private int added, changed, removed, removedSaved, size;   // counts for the whole run (one last_sync)
        private long rebuilds;                                    // ix.rebuilds when this run began

        Batch(IndexChoices c) {
            this.c = c;
            synchronized (ix.lock) { provider = ix.provider; store = ix.store; size = ix.todoMax; rebuilds = ix.rebuilds; }
        }

        private Map<String, IndexSource.Item> items(IndexSource s) {
            return items.computeIfAbsent(s.id(), k -> { Map<String, IndexSource.Item> m = new LinkedHashMap<>(); for (IndexSource.Item it : s.items().get()) m.put(it.id(), it); return m; });
        }

        /** Every key of a source: its items now, and those read before (they may be gone). */
        List<String> keysOf(IndexSource s) {
            Set<String> out = new LinkedHashSet<>();
            for (String id : items(s).keySet()) out.add(s.id() + "/" + id);
            synchronized (ix.lock) { if (store != null) for (String k : store.entries().keySet()) if (k.startsWith(s.id() + "/")) out.add(k); }
            return new ArrayList<>(out);
        }

        /** Compares one item with what was read of it: a gone one is dropped, a changed or new one waits to be read. */
        void plan(IndexSource s, String key) {
            IndexSource.Item it = items(s).get(key.substring(key.indexOf('/') + 1));
            synchronized (ix.lock) {
                if (store == null || store != ix.store || rebuilds != ix.rebuilds) return;
                IndexStore.Entry had = store.get(key);
                if (it == null) { if (had != null) { store.remove(key); removed++; } return; }
                String text = s.text(it, c.fields(s)), fp = Indexer.fingerprint(text);
                if (had != null && had.fp().equals(fp) && had.kind().equals(s.id()) && had.type().equals(it.type())) return;
                if (had == null) added++; else changed++;
                needs.add(new Need(key, s.id(), it.type(), text, fp));
            }
        }

        boolean full() { return needs.size() >= size; }


        /** Sends what waits to the model, keeps the answers and saves the files that changed. Answers how many were sent. */
        int flush() throws IOException, InterruptedException {
            List<Need> go = new ArrayList<>(needs);
            needs.clear();
            List<float[]> vs = List.of();
            if (!go.isEmpty()) vs = Embedders.embed(provider, go.stream().map(Need::text).toList());   // outside every lock
            synchronized (ix.lock) {
                if (store != ix.store || !provider.equals(ix.provider)) throw new IOException("the embedder changed meanwhile");
                if (rebuilds != ix.rebuilds) return 0;   // Rebuild emptied the index meanwhile: its own run reads everything again
                if (!vs.isEmpty()) {
                    if (vs.size() != go.size()) throw new IOException("the embedder answered " + vs.size() + " of " + go.size());
                    int len = vs.get(0).length;
                    if (store.dims() != 0 && store.dims() != len) { store.dims(len); needAll("The embedder now answers with another length."); }
                    else if (store.dims() == 0) store.dims(len);
                    for (int i = 0; i < go.size(); i++) {
                        if (vs.get(i).length != len) throw new IOException("the embedder answered numbers of two lengths");
                        Need n = go.get(i);
                        store.put(n.key(), new IndexStore.Entry(n.kind(), n.type(), n.fp(), Vectors.unit(vs.get(i))));
                    }
                }
                if (go.isEmpty() && removed == removedSaved) return 0;
                removedSaved = removed;
                if (store.dims() > 0) store.save(ix.maxFiles, IndexLimits.splitAboveBytes(),
                        Util.obj(SemanticKeys.LAST_SYNC, Util.obj(SemanticKeys.ADDED, (long) added, SemanticKeys.CHANGED, (long) changed, SemanticKeys.REMOVED, (long) removed, Keys.AT, Util.stamp())));
            }
            return go.size();
        }
    }
}
