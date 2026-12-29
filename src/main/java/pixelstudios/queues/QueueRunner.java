package pixelstudios.queues;

import pixelstudios.queues.api.QueueKeys;
import pixelstudios.queues.api.QueueWork;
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
                boolean online = Util.str(s, QueueKeys.WHERE).equals(QueueKeys.ONLINE);
                if (WORKING.contains(online ? "line:" + q : "mac")) continue;
                Map<String, Object> j = firstWaiting(Queues.jobs(q));
                if (j == null) continue;
                if (online) begin("line:" + q, j);
                else if (Util.num(j, QueueKeys.ORDER) < macOrder || mac == null) { mac = j; macOrder = Util.num(j, QueueKeys.ORDER); }
            }
            if (mac != null) begin("mac", mac);   // (lines on this Mac: their jobs by when they were asked for, a moved one first)
        }
    }

    private static Map<String, Object> firstWaiting(List<Map<String, Object>> js) {
        for (Map<String, Object> j : js) if (Util.str(j, QueueKeys.STATE).equals(QueueKeys.QUEUED)) return j;
        return null;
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
            if (worker.equals("mac")) waitTurn(j);   // the one turn on this Mac: more urgent work goes first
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
            if (!gone && out.result().equals("failed")) {
                now.put(QueueKeys.STATE, QueueKeys.FAILED);
                now.put(QueueKeys.REASON, out.reason().isEmpty() ? "No reason was given." : out.reason());
                now.remove(QueueKeys.STARTED_MS);
                Queues.writeJob(now);
            } else if (!gone) Queues.deleteJob(now);
            if (out.result().equals("done")) {   // how long a job takes, for "about … left"
                Map<String, Object> s = Queues.state(queue);
                s.put(QueueKeys.RUNS, (long) Util.num(s, QueueKeys.RUNS) + 1);
                s.put(QueueKeys.TOOK_MS, (long) Util.num(s, QueueKeys.TOOK_MS) + took);
                Queues.writeState(queue, s);
            }
        }
        wake();
    }

    /** Waits while more urgent work on this Mac waits or works, saying for what; then the job is marked as working. */
    private static void waitTurn(Map<String, Object> j) throws InterruptedException {
        String id = Util.str(j, QueueKeys.ID), said = "";
        while (!SKIPPED.contains(id)) {
            String ahead = MacTurn.ahead(MacTurn.PAINTING);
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
