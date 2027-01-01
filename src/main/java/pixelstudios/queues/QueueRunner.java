package pixelstudios.queues;

import pixelstudios.queues.api.QueueKeys;
import pixelstudios.queues.api.QueueWork;
import pixelstudios.util.Clock;
import pixelstudios.util.Log;
import pixelstudios.util.MacTurn;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Works the lines (2026-12-29). Everything done on this Mac shares one worker, one job at a time across all its lines,
 * and takes its turn with the rest of the work here ({@link MacTurn}: voices, then scenes and builds, then background
 * removal, then painting). Each online line has a worker of its own, so they run at the same time; one line still asks
 * its site one job after another, so a site's limit on searches is kept. A paused line starts nothing new; the job it
 * was doing finishes. A job that fails is kept, with why, and the line goes on with the next.
 */
final class QueueRunner {
    private QueueRunner() {}

    private static final Map<String, QueueWork> WORK = new ConcurrentHashMap<>();
    /** The line (or "mac") each worker works now: one at a time on this Mac, one per online line. */
    private static final Set<String> WORKING = ConcurrentHashMap.newKeySet();
    /** Jobs taken out of their line while they worked: nothing of them is kept. */
    private static final Set<String> SKIPPED = ConcurrentHashMap.newKeySet();
    private static final Object WAKE = new Object();
    private static volatile Thread scheduler;

    static void register(QueueWork w) { WORK.put(w.kind(), w); }

    static void wake() { synchronized (WAKE) { WAKE.notifyAll(); } MacTurn.nudge(); }

    static void skipped(String id) { SKIPPED.add(id); MacTurn.nudge(); }

    /** Started once the data is in: a job stopped by the last quit goes first in its line again. */
    static synchronized void start() {
        if (scheduler != null) return;
        Queues.recover();
        Clock.onMove(QueueRunner::wake);   // (2027-01-01) the tests' made-up clock: a line waiting for a time looks again
        Thread t = new Thread(QueueRunner::loop, "queues");
        t.setDaemon(true);
        scheduler = t;
        t.start();
    }

    private static void loop() {
        while (true) {
            try { next(); } catch (RuntimeException e) { Log.warn("The queues: " + e); }
            synchronized (WAKE) { try { WAKE.wait(1000); } catch (InterruptedException e) { return; } }
        }
    }

    /** Starts what can start: the next job on this Mac when none works, and the next of each online line that is free. */
    private static void next() {
        Map<String, Object> mac = null;
        double macOrder = Double.MAX_VALUE;
        synchronized (Queues.FILES) {
            for (String q : Queues.lines()) {
                Map<String, Object> s = Queues.state(q);
                if (Util.truthy(s, QueueKeys.PAUSED)) continue;
                if (waitsForReset(q, s)) continue;   // (2027-01-01) a daily limit: until its reset
                boolean online = Util.str(s, QueueKeys.WHERE).equals(QueueKeys.ONLINE);
                if (WORKING.contains(online ? "line:" + q : "mac")) continue;
                List<Map<String, Object>> js = Queues.jobs(q);
                Map<String, Object> j = firstWaiting(js);
                if (j == null) continue;
                QueueWork w = workOf(js);
                if (w != null && w.startAt(q) > Clock.now()) continue;   // (2027-01-01) its connection's limit: not yet (a Pause meanwhile holds it)
                if (online) begin("line:" + q, j);
                else if (Util.num(j, QueueKeys.ORDER) < macOrder || mac == null) { mac = j; macOrder = Util.num(j, QueueKeys.ORDER); }
            }
            if (mac != null) begin("mac", mac);   // (lines on this Mac: their jobs by when they were asked for, a moved one first)
        }
    }

    private static Map<String, Object> firstWaiting(List<Map<String, Object>> js) {
        for (Map<String, Object> j : js)
            if (Util.str(j, QueueKeys.STATE).equals(QueueKeys.QUEUED) && !Util.truthy(j, QueueKeys.HELD) && Util.num(j, QueueKeys.NOT_BEFORE_MS) <= Clock.now()) return j;
        return null;
    }

    /** The kind of work a line does (its first job's), or null. */
    private static QueueWork workOf(List<Map<String, Object>> js) {
        for (Map<String, Object> j : js) { QueueWork w = WORK.get(Util.str(j, QueueKeys.KIND)); if (w != null) return w; }
        return null;
    }

    /** When a line stopped by a daily limit goes on (ms), or 0 when it isn't stopped (asked of its kind each time). */
    private static long resume(String q, Map<String, Object> s, List<Map<String, Object>> js) {
        if (!s.containsKey(QueueKeys.DAILY_SINCE_MS)) return 0;
        QueueWork w = workOf(js);
        long since = (long) Util.num(s, QueueKeys.DAILY_SINCE_MS);
        return w == null ? since + 3_600_000L : w.resumeAt(q, since);
    }

    /** Whether the line still waits for its daily reset; once it has passed, the stop is over (holding Queues.FILES). */
    private static boolean waitsForReset(String q, Map<String, Object> s) {
        long at = resume(q, s, Queues.jobs(q));
        if (at == 0) return false;
        if (at > Clock.now()) return true;
        s.remove(QueueKeys.DAILY_SINCE_MS);
        s.remove(QueueKeys.REASON);
        Queues.writeState(q, s);
        return false;
    }

    /** The listing's extras for a line (holding Queues.FILES): when it goes on after a daily limit, and its kind's notes. */
    static void notes(String q, Map<String, Object> s, List<Object> waiting) {
        List<Map<String, Object>> js = new java.util.ArrayList<>();
        for (Object o : waiting) js.add(Util.map(o));
        long at = resume(q, s, js);
        if (at > 0) s.put(QueueKeys.RESUME_MS, at);
        QueueWork w = workOf(js);
        if (w != null) try { s.putAll(w.notes(q)); } catch (RuntimeException e) { /* nothing to add */ }
    }

    /** Marks the job as working and starts its worker (holding Queues.FILES). */
    private static void begin(String worker, Map<String, Object> j) {
        QueueWork w = WORK.get(Util.str(j, QueueKeys.KIND));
        if (w == null) return;   // its kind isn't here (yet): it waits
        WORKING.add(worker);
        boolean mac = worker.equals("mac");
        j.put(QueueKeys.STATE, mac ? QueueKeys.WAITING : QueueKeys.RUNNING);
        j.put(QueueKeys.STARTED_MS, System.currentTimeMillis());
        Queues.writeJob(j);
        Thread t = new Thread(() -> work(worker, w, j), "queue " + worker.replaceFirst("^line:", ""));
        t.setDaemon(true);
        t.start();
    }

    private static void work(String worker, QueueWork w, Map<String, Object> j) {
        String id = Util.str(j, QueueKeys.ID), queue = Util.str(j, QueueKeys.QUEUE);
        QueueWork.Outcome out;
        long t0 = System.currentTimeMillis();
        try {
            MacTurn.asQueue();
            if (worker.equals("mac")) waitTurn(j, w.macLevel());   // the one turn on this Mac: more urgent work goes first
            t0 = System.currentTimeMillis();
            out = SKIPPED.contains(id) ? QueueWork.Outcome.dropped("skipped") : w.run(j, () -> SKIPPED.contains(id));
        } catch (InterruptedException e) {
            out = QueueWork.Outcome.failed("It was stopped.");
        } catch (RuntimeException e) {
            out = QueueWork.Outcome.failed(e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            WORKING.remove(worker);
        }
        long took = System.currentTimeMillis() - t0;
        synchronized (Queues.FILES) {
            boolean skipped = SKIPPED.remove(id);   // (always taken off, so the card can be asked for again)
            Map<String, Object> now = Queues.find(id);
            boolean gone = now == null || skipped;
            if (!gone && out.result().equals("daily")) {   // (2027-01-01) kept, first in its line; the line waits for its reset, or is paused
                now.put(QueueKeys.STATE, QueueKeys.QUEUED);
                now.remove(QueueKeys.STARTED_MS);
                now.remove(QueueKeys.REASON);
                now.put(QueueKeys.ORDER, Queues.jobs(queue).stream().mapToDouble(x -> Util.num(x, QueueKeys.ORDER)).min().orElse(0) - 1);
                Queues.writeJob(now);
                Map<String, Object> s = Queues.state(queue);
                if (out.pause()) s.put(QueueKeys.PAUSED, true); else s.put(QueueKeys.DAILY_SINCE_MS, Clock.now());
                s.put(QueueKeys.REASON, out.reason());
                Queues.writeState(queue, s);
            } else if (!gone && out.result().equals("failed")) {
                now.put(QueueKeys.STATE, QueueKeys.FAILED);
                now.put(QueueKeys.REASON, out.reason().isEmpty() ? "No reason was given." : out.reason());
                now.remove(QueueKeys.STARTED_MS);
                Queues.writeJob(now);
            } else if (!gone) Queues.deleteJob(now);
            if (out.result().equals("done")) {   // how long a job takes, for "about … left"
                Map<String, Object> s = Queues.state(queue);
                s.put(QueueKeys.RUNS, (long) Util.num(s, QueueKeys.RUNS) + 1);
                s.put(QueueKeys.DONE, (long) Util.num(s, QueueKeys.DONE) + 1);
                s.put(QueueKeys.TOOK_MS, (long) Util.num(s, QueueKeys.TOOK_MS) + took);
                Queues.writeState(queue, s);
            }
        }
        wake();
    }

    /** Waits while more urgent work on this Mac waits or works, saying for what; then the job is marked as working. */
    private static void waitTurn(Map<String, Object> j, int level) throws InterruptedException {
        String id = Util.str(j, QueueKeys.ID), said = "";
        while (!SKIPPED.contains(id)) {
            String ahead = MacTurn.ahead(level);
            if (ahead == null) break;
            String why = "Waiting for " + ahead;
            if (!why.equals(said)) { said = why; mark(id, QueueKeys.WAITING, why); }
            Thread.sleep(500);
        }
        mark(id, QueueKeys.RUNNING, "");
    }

    private static void mark(String id, String state, String reason) {
        synchronized (Queues.FILES) {
            Map<String, Object> now = Queues.find(id);
            if (now == null) return;
            now.put(QueueKeys.STATE, state);
            if (reason.isEmpty()) now.remove(QueueKeys.REASON); else now.put(QueueKeys.REASON, reason);
            Queues.writeJob(now);
        }
    }
}
