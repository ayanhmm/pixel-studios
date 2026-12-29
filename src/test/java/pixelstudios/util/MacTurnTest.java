package pixelstudios.util;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-29): the one turn on this Mac. A queue's step lets voices, scenes and builds, and background
 *  removal go first; a build waits for a queue's running step (a picture being painted isn't cut off); work that isn't a
 *  queue's never waits for a queue. */
public final class MacTurnTest {
    private MacTurnTest() {}

    public static void run() throws Exception {
        eq(MacTurn.ahead(MacTurn.PAINTING), null);
        try (MacTurn.Hold v = MacTurn.waiting(MacTurn.VOICES)) {
            eq(MacTurn.ahead(MacTurn.PAINTING), "voices");
            eq(MacTurn.ahead(MacTurn.VOICES), null);   // nothing is more urgent than voices
        }
        try (MacTurn.Hold c = MacTurn.working(MacTurn.CUTOUT)) {
            eq(MacTurn.ahead(MacTurn.PAINTING), "a background removal");
            eq(MacTurn.ahead(MacTurn.SCENES), null);
        }
        eq(MacTurn.ahead(MacTurn.PAINTING), null);
        // not a queue: no wait at all, even with voices working
        try (MacTurn.Hold v = MacTurn.working(MacTurn.VOICES); MacTurn.Hold s = MacTurn.queueStep(MacTurn.PAINTING, () -> false)) {
            check(!MacTurn.isQueue());
        }
        lettingVoicesFirst();
        buildWaitsForPainting();
        stopEndsTheWait();
    }

    /** A queue's painting starts only once the voice working now is done. */
    static void lettingVoicesFirst() throws Exception {
        MacTurn.Hold voice = MacTurn.working(MacTurn.VOICES);
        AtomicLong started = new AtomicLong();
        CountDownLatch done = new CountDownLatch(1);
        Thread q = new Thread(() -> {
            MacTurn.asQueue();
            try (MacTurn.Hold step = MacTurn.queueStep(MacTurn.PAINTING, () -> false)) {
                started.set(System.nanoTime());
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            done.countDown();
        });
        q.start();
        Thread.sleep(400);
        check(started.get() == 0, "the painting started while a voice worked");
        long freed = System.nanoTime();
        voice.close();
        check(done.await(5, TimeUnit.SECONDS), "the painting never started");
        check(started.get() >= freed);
    }

    /** A build asks for its turn while a queue's picture is being painted: it waits for that one, and no more. */
    static void buildWaitsForPainting() throws Exception {
        CountDownLatch painting = new CountDownLatch(1), release = new CountDownLatch(1);
        Thread q = new Thread(() -> {
            MacTurn.asQueue();
            try (MacTurn.Hold step = MacTurn.queueStep(MacTurn.PAINTING, () -> false)) {
                painting.countDown();
                release.await();
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        q.start();
        check(painting.await(5, TimeUnit.SECONDS));
        AtomicLong got = new AtomicLong();
        Thread b = new Thread(() -> {
            try (MacTurn.Hold turn = MacTurn.take(MacTurn.SCENES)) {
                got.set(System.nanoTime());
                check(MacTurn.ahead(MacTurn.PAINTING) != null);   // a build working: a queue's next step waits
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        b.start();
        Thread.sleep(300);
        eq(MacTurn.ahead(MacTurn.PAINTING), "a scene or a video build");   // it waits, and says so to the queue
        check(got.get() == 0, "the build cut in on the painting");
        long freed = System.nanoTime();
        release.countDown();
        b.join(5000);
        check(got.get() >= freed, "the build never got its turn");
        eq(MacTurn.ahead(MacTurn.PAINTING), null);
    }

    /** A step that's skipped while it waits stops waiting. */
    static void stopEndsTheWait() throws Exception {
        try (MacTurn.Hold voice = MacTurn.working(MacTurn.VOICES)) {
            boolean[] stop = {false};
            CountDownLatch done = new CountDownLatch(1);
            Thread q = new Thread(() -> {
                MacTurn.asQueue();
                try (MacTurn.Hold step = MacTurn.queueStep(MacTurn.CUTOUT, () -> stop[0])) {
                    done.countDown();
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            q.start();
            Thread.sleep(200);
            stop[0] = true;
            MacTurn.nudge();
            check(done.await(3, TimeUnit.SECONDS), "a stopped step kept waiting");
        }
    }
}
