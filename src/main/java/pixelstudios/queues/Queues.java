package pixelstudios.queues;

import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueKeys;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.QueueDao;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The waiting lines of work (2026-12-29), one per connection: a folder per line under {@code user-data/work/queues/},
 * a small file per job, and the line's {@code queue.json} (paused, how long its jobs took). Like the build line
 * ({@code videos.Builds}), a job's file stays until it has finished, so one the studio was stopped in the middle of is
 * found on the next start and put first in its line again.
 *
 * <p>Every change to the files is made holding {@link #FILES}, never while work runs; the work itself is done by
 * {@link QueueRunner}, outside any lock.
 */
final class Queues {
    private Queues() {}

    /** Guards the files (a moment each time; never held while a job works). */
    static final Object FILES = new Object();

    /** A safe name for a line's folder or a job's file. */
    static String safe(String id) { return id.replaceAll("[^A-Za-z0-9._-]", "_"); }

    // ------------------------------------------------------------ reading

    /** Every line's id (its folder). */
    static List<String> lines() {
        List<String> out = new ArrayList<>();
        Path d = QueueDao.dir();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) { for (Path f : ds) if (Files.isDirectory(f)) out.add(f.getFileName().toString()); }
        catch (IOException ignored) { /* none */ }
        out.sort(null);
        return out;
    }

    /** A line's own settings ({id, name, where, paused, runs, took_ms}). */
    static Map<String, Object> state(String queue) {
        Map<String, Object> s = StoreFiles.readJson(QueueDao.state(queue));
        return s == null ? Util.obj(QueueKeys.ID, queue) : s;
    }

    static void writeState(String queue, Map<String, Object> s) { write(QueueDao.state(queue), s); }

    /** A line's jobs, in their order (smaller order first). */
    static List<Map<String, Object>> jobs(String queue) {
        List<Map<String, Object>> out = new ArrayList<>();
        Path d = QueueDao.queue(queue);
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.json")) {
            for (Path f : ds) {
                if (f.getFileName().toString().equals("queue.json")) continue;
                Map<String, Object> j = StoreFiles.readJson(f);
                if (j != null) out.add(j);
            }
        } catch (IOException ignored) { /* none */ }
        out.sort(Comparator.comparingDouble((Map<String, Object> j) -> Util.num(j, QueueKeys.ORDER)).thenComparing(j -> Util.str(j, QueueKeys.ID)));
        return out;
    }

    /** The job with this id, in whichever line it waits, or null. */
    static Map<String, Object> find(String id) {
        String file = safe(id);
        for (String q : lines()) {
            Map<String, Object> j = StoreFiles.readJson(QueueDao.job(q, file));
            if (j != null) return j;
        }
        return null;
    }

    static void writeJob(Map<String, Object> j) { write(QueueDao.job(Util.str(j, QueueKeys.QUEUE), safe(Util.str(j, QueueKeys.ID))), j); }
    static void deleteJob(Map<String, Object> j) { Util.deleteQuietly(QueueDao.job(Util.str(j, QueueKeys.QUEUE), safe(Util.str(j, QueueKeys.ID)))); }

    private static void write(Path f, Map<String, Object> m) {
        try { StoreFiles.writeFileNow(f, Json.pretty(m)); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    // ------------------------------------------------------------ changing

    /** Puts a job at the end of its line (or leaves one already waiting). */
    static Response add(Map<String, Object> job, String queueName) {
        String id = Util.str(job, QueueKeys.ID), queue = safe(Util.str(job, QueueKeys.QUEUE));
        if (id.isEmpty() || queue.isEmpty() || Util.str(job, QueueKeys.KIND).isEmpty()) return Response.err(400, "A job needs an id, a line and a kind.");
        synchronized (FILES) {
            Map<String, Object> was = find(id);
            if (was != null && !Util.str(was, QueueKeys.STATE).equals(QueueKeys.FAILED))
                return Response.ok(Util.obj(QueueKeys.ALREADY, true, QueueKeys.QUEUE, Util.str(was, QueueKeys.QUEUE), QueueKeys.STATE, Util.str(was, QueueKeys.STATE)));
            if (was != null) deleteJob(was);   // a failed one is asked for again: back in line
            Map<String, Object> s = state(queue);
            if (!queueName.isEmpty()) s.put(QueueKeys.NAME, queueName);
            if (jobs(queue).stream().noneMatch(x -> !Util.str(x, QueueKeys.STATE).equals(QueueKeys.FAILED))) { s.put(QueueKeys.DONE, 0L); s.put(QueueKeys.ASKED, 0L); }   // empty: counted from here
            s.put(QueueKeys.ASKED, (long) Util.num(s, QueueKeys.ASKED) + 1);
            s.put(QueueKeys.WHERE, Util.str(job, QueueKeys.WHERE).equals(QueueKeys.ONLINE) ? QueueKeys.ONLINE : QueueKeys.MAC);
            writeState(queue, s);
            Map<String, Object> j = new java.util.LinkedHashMap<>(job);
            j.put(QueueKeys.QUEUE, queue);
            j.put(QueueKeys.WHERE, Util.str(s, QueueKeys.WHERE));
            j.put(QueueKeys.STATE, QueueKeys.QUEUED);
            j.remove(QueueKeys.REASON);
            j.put(QueueKeys.ASKED_MS, System.currentTimeMillis());
            j.put(QueueKeys.ORDER, last(queue) + 1);
            writeJob(j);
        }
        QueueRunner.wake();
        return Response.ok(Util.obj(QueueKeys.ALREADY, false, QueueKeys.QUEUE, queue, QueueKeys.STATE, QueueKeys.QUEUED));
    }

    private static double last(String queue) { return jobs(queue).stream().mapToDouble(j -> Util.num(j, QueueKeys.ORDER)).max().orElse(0); }
    private static double first(String queue) { return jobs(queue).stream().mapToDouble(j -> Util.num(j, QueueKeys.ORDER)).min().orElse(0); }

    static Response pause(String queue, boolean paused) {
        String q = safe(queue);
        synchronized (FILES) {
            if (!Files.isDirectory(QueueDao.queue(q))) return Response.err(404, "There is no such line.");
            Map<String, Object> s = state(q);
            s.put(QueueKeys.PAUSED, paused);
            if (!paused) { s.remove(QueueKeys.REASON); s.remove(QueueKeys.DAILY_SINCE_MS); }   // (2027-01-01) resumed by him: a daily limit's stop ends too
            writeState(q, s);
        }
        QueueRunner.wake();
        return Response.ok(Util.obj(QueueKeys.QUEUE, q, QueueKeys.PAUSED, paused));
    }

    /** Move to front, Skip, Try again. */
    static Response act(String id, String what) {
        synchronized (FILES) {
            Map<String, Object> j = find(id);
            if (j == null) return Response.err(404, "That job isn't in a line any more.");
            String queue = Util.str(j, QueueKeys.QUEUE), state = Util.str(j, QueueKeys.STATE);
            switch (what) {
                case "front" -> {
                    if (state.equals(QueueKeys.RUNNING)) return Response.ok(Util.obj(QueueKeys.STATE, state));   // already working
                    j.put(QueueKeys.ORDER, first(queue) - 1);
                    writeJob(j);
                }
                case "skip" -> { deleteJob(j); if (!state.equals(QueueKeys.QUEUED) && !state.equals(QueueKeys.FAILED)) QueueRunner.skipped(id); }   // one working is let finish, and nothing of it is kept
                case "retry" -> {
                    if (!state.equals(QueueKeys.FAILED)) return Response.err(409, "Only a job that failed can be tried again.");
                    j.put(QueueKeys.STATE, QueueKeys.QUEUED);
                    j.remove(QueueKeys.REASON);
                    j.put(QueueKeys.ORDER, last(queue) + 1);
                    writeJob(j);
                }
                default -> { return Response.err(400, "Move to front, skip or try again."); }
            }
        }
        QueueRunner.wake();
        return Response.ok(Util.obj(QueueKeys.ID, id, QueueKeys.STATE, what.equals("skip") ? "skipped" : QueueKeys.QUEUED));
    }

    /** At start: a job that was working when the studio stopped goes first in its line again. */
    static void recover() {
        synchronized (FILES) {
            for (String q : lines())
                for (Map<String, Object> j : jobs(q)) {
                    String st = Util.str(j, QueueKeys.STATE);
                    if (!st.equals(QueueKeys.RUNNING) && !st.equals(QueueKeys.WAITING)) continue;
                    j.put(QueueKeys.STATE, QueueKeys.QUEUED);
                    j.remove(QueueKeys.REASON);
                    j.remove(QueueKeys.STARTED_MS);
                    j.put(QueueKeys.ORDER, first(q) - 1);
                    writeJob(j);
                }
        }
    }

    /** The jobs, in every line, whose field has this value. */
    static List<Map<String, Object>> where(String field, String value) {
        List<Map<String, Object>> out = new ArrayList<>();
        synchronized (FILES) { for (String q : lines()) for (Map<String, Object> j : jobs(q)) if (Util.str(j, field).equals(value)) out.add(j); }
        return out;
    }

    /** A video's Pause and Resume: its waiting jobs are held (they start nothing) or let go. */
    static int holdWhere(String field, String value, boolean held) {
        int n = 0;
        synchronized (FILES) {
            for (String q : lines()) for (Map<String, Object> j : jobs(q)) {
                if (!Util.str(j, field).equals(value) || Util.str(j, QueueKeys.STATE).equals(QueueKeys.FAILED)) continue;
                if (held) j.put(QueueKeys.HELD, true); else j.remove(QueueKeys.HELD);
                writeJob(j);
                n++;
            }
        }
        QueueRunner.wake();
        return n;
    }

    /** A video's Cancel: its jobs leave their lines (one working finishes, and nothing of it is kept). */
    static int skipWhere(String field, String value) {
        int n = 0;
        for (Map<String, Object> j : where(field, value)) { act(Util.str(j, QueueKeys.ID), "skip"); n++; }
        return n;
    }

    // ------------------------------------------------------------ the listing

    /** {queues: [{id, name, where, paused, runs, took_ms, jobs: [...]}], failed: [...], busy} for the page. */
    static Map<String, Object> listing() {
        List<Object> lines = new ArrayList<>(), failed = new ArrayList<>();
        boolean busy = false;
        synchronized (FILES) {
            for (String q : lines()) {
                Map<String, Object> s = state(q);
                List<Object> waiting = new ArrayList<>();
                for (Map<String, Object> j : jobs(q)) (Util.str(j, QueueKeys.STATE).equals(QueueKeys.FAILED) ? failed : waiting).add(j);
                if (waiting.isEmpty()) continue;   // a line with nothing waiting isn't shown (its failed jobs are)
                s.put(QueueKeys.ID, q);
                s.put(QueueKeys.JOBS, waiting);
                QueueRunner.notes(q, s, waiting);
                lines.add(s);
                if (!Util.truthy(s, QueueKeys.PAUSED)) busy = true;
            }
        }
        return Util.obj(QueueKeys.QUEUES, lines, QueueKeys.FAILED, failed, QueueKeys.BUSY, busy);
    }
}
