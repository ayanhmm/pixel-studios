package pixelstudios.util;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static testsupport.helpers.Check.check;

/**
 * Unit tests: a tool past its limit is not cut off but asked about (2026-12-24, owner): Util.finish and SlowTools.
 * Stop ends it, keep goes on waiting, no answer leaves it running.
 */
public final class SlowToolsTest {
    private SlowToolsTest() {}

    private static String waitForQuestion() throws Exception {
        for (int i = 0; i < 100; i++) {   // up to 10 s
            var now = SlowTools.pending();
            if (!now.isEmpty()) return String.valueOf(now.get(0).get("id"));
            Thread.sleep(100);
        }
        return null;
    }

    public static void run() throws Exception {
        // stop: a tool past its limit waits for the word, and "stop" ends it
        Process longOne = new ProcessBuilder("sleep", "60").start();
        CompletableFuture<Integer> stopped = CompletableFuture.supplyAsync(() -> { try { return Util.finish(longOne, 1, "sleep"); } catch (InterruptedException e) { return -9; } });
        String id = waitForQuestion();
        check(id != null, "a tool past its limit is listed for the page to ask about");
        check(SlowTools.pending().get(0).get("tool").equals("sleep"), "the question names the tool");
        check(!SlowTools.answer(id, "whatever"), "only keep and stop are answers");
        check(SlowTools.answer(id, "stop"), "stop is taken");
        check(stopped.get(10, TimeUnit.SECONDS) == -2, "a tool the person stopped answers -2");
        check(!longOne.isAlive(), "and is really gone");
        check(SlowTools.pending().isEmpty(), "its question is gone with it");
        check(!SlowTools.answer(id, "keep"), "answering a question that has ended is refused");

        // keep: it goes on, and finishes by itself
        Process shortOne = new ProcessBuilder("sleep", "3").start();
        CompletableFuture<Integer> kept = CompletableFuture.supplyAsync(() -> { try { return Util.finish(shortOne, 1, "sleep"); } catch (InterruptedException e) { return -9; } });
        String id2 = waitForQuestion();
        check(id2 != null && SlowTools.answer(id2, "keep"), "keep is taken");
        check(kept.get(10, TimeUnit.SECONDS) == 0, "a tool told to keep going is not cut off and ends in its own time");
        check(SlowTools.pending().isEmpty(), "nothing left to ask about");

        // no answer: not stopped on its own
        Process quiet = new ProcessBuilder("sleep", "3").start();
        check(Util.finish(quiet, 1, "sleep") == 0, "with nobody to answer it is never cut off");
        check(SlowTools.pending().isEmpty(), "and leaves no question behind");
    }
}
