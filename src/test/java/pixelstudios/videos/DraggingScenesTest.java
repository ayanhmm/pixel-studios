package pixelstudios.videos;

import pixelstudios.catalog.WarningList;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-02): a scene's beats count only while it is as it was measured (SceneBeats), and the Dragging
 *  scene alert's sums (DraggingScenes): where the words end, what keeps a scene busy, and the length a trim gives. */
public final class DraggingScenesTest {
    private DraggingScenesTest() {}

    private static Map<String, Object> reel() { return Util.obj("id", "r1", "clips", new java.util.ArrayList<>()); }

    private static Map<String, Object> scene(double voice) {
        return Util.obj("id", "c1", "length", 9.0, "text", "Hello there friend",
                "voice", Util.obj("audio", "a.mp3", "duration", voice, "words", List.of(Util.obj("w", "Hello", "start", 0.2, "end", 0.6), Util.obj("w", "friend", "start", 1.5, "end", voice - 0.1))));
    }

    private static Map<String, Object> measured(Map<String, Object> reel, Map<String, Object> c, double last, double hold) {
        SceneBeats.put(reel, c, Util.obj("length", Util.num(c, "length"), "last", last, "hold", hold, "text_at", 0, "text_words", 0));
        return c;
    }

    public static void run() {
        // beats: checked, and only counted while the scene is as it was measured
        eq(SceneBeats.error(Util.obj("length", 5, "last", 1, "hold", 4, "text_at", 0, "text_words", 0)), null);
        check(SceneBeats.error(Util.obj("length", 5, "last", 1, "hold", 4, "text_at", 0)) != null, "a missing field is refused");
        check(SceneBeats.error(Util.obj("length", 5, "last", -1, "hold", 4, "text_at", 0, "text_words", 0)) != null, "a negative time is refused");
        check(SceneBeats.error(Util.obj("length", 5, "last", 1, "hold", 4, "text_at", 0, "text_words", 0, "x", 1)) != null, "an unknown field is refused");
        Map<String, Object> r = reel(), c = measured(r, scene(2.0), 1.0, 8.5);
        check(SceneBeats.fresh(r, c) != null, "fresh right after it was measured");
        c.put("status", "done");
        check(SceneBeats.fresh(r, c) != null, "what the studio keeps about a scene doesn't change its drawing");
        c.put("text", "Hello there my friend");
        check(SceneBeats.fresh(r, c) == null, "a changed scene's beats no longer count");
        c.put("text", "Hello there friend");
        check(SceneBeats.fresh(r, c) != null, "put back as it was, they count again (an undo, then a redo)");
        r.put("voice_volume", 150.0);
        check(SceneBeats.fresh(r, c) == null, "a changed video setting counts too");

        // where the words end: the last timed word, then the voice's later pieces where the page placed them, else chained
        Map<String, Object> w = scene(2.0);
        eq(DraggingScenes.wordsEnd(w), 1.9);
        w.put("voice_more", List.of(Util.obj("audio", "b.mp3", "duration", 1.0)));
        eq(Math.round(DraggingScenes.wordsEnd(w) * 100) / 100.0, 3.15);
        w.put("voice_times", List.of(Util.obj("audio", "b.mp3", "at", 4.0)));
        eq(DraggingScenes.wordsEnd(w), 5.0);
        eq(DraggingScenes.wordsEnd(Util.obj("id", "x")), 0.0);

        // the alert: 9 s scene, words end at 1.9, last event at 1.0, ending from 8.5 → still for 6.6 s → trimmed to 1.9 + 0.5 + 0.5 = 2.9
        Map<String, Object> r2 = reel(), d = measured(r2, scene(2.0), 1.0, 8.5);
        DraggingScenes.Drag drag = DraggingScenes.of(r2, d, Map.of());
        check(drag != null && drag.trims(), "a long still end drags and can be trimmed: " + drag);
        eq(drag.gap(), 6.6);
        eq(drag.from(), 9.0);
        eq(drag.to(), 2.9);
        Map<String, Object> warn = DraggingScenes.warning(drag);
        eq(Util.str(warn, "alert"), DraggingScenes.ALERT);
        eq(Util.str(Util.map(warn.get("fix")), "id"), DraggingScenes.FIX);
        check(Util.str(warn, "text").contains("2.9"), "its words name the new length: " + warn.get("text"));
        // something happening until near the end, or the title still being read: not dragging
        check(DraggingScenes.of(r2, measured(r2, scene(2.0), 7.5, 8.5), Map.of()) == null, "an event near the end: busy");
        Map<String, Object> t = scene(2.0);
        SceneBeats.put(r2, t, Util.obj("length", 9.0, "last", 1.0, "hold", 8.5, "text_at", 1.0, "text_words", 18));
        check(DraggingScenes.of(r2, t, Map.of()) == null, "18 words of title read at 3 a second keep it busy until 7 s");
        // a gap under the limit
        Map<String, Object> s = scene(2.0);
        s.put("length", 3.5);
        check(DraggingScenes.of(r2, measured(r2, s, 1.0, 3.2), Map.of()) == null, "1.3 s of stillness is under the 1.5 s limit");
        // skipped: no words, a scene left out, a voice out of date, not measured since it changed
        Map<String, Object> mute = measured(r2, Util.obj("id", "c2", "length", 9.0), 1.0, 8.5);
        check(DraggingScenes.of(r2, mute, Map.of()) == null, "no words: nothing to go on after");
        Map<String, Object> left = scene(2.0);
        left.put("edit", Util.obj("skip", true));
        check(DraggingScenes.of(r2, measured(r2, left, 1.0, 8.5), Map.of()) == null, "a scene left out");
        check(DraggingScenes.of(r2, measured(r2, scene(2.0), 1.0, 8.5), Map.of("voice_stale", true)) == null, "its voice is out of date");
        Map<String, Object> old = measured(r2, scene(2.0), 1.0, 8.5);
        old.put("length", 10.0);
        check(DraggingScenes.of(r2, old, Map.of()) == null, "changed since it was measured");
        // a long ending (someone walks out for 6 s) that already fills it: it drags but can't be trimmed
        Map<String, Object> e = scene(2.0);
        e.put("length", 4.0);
        DraggingScenes.Drag no = DraggingScenes.of(r2, measured(r2, e, 0.5, 3.95), Map.of());
        check(no == null || !no.trims() || no.to() < 4.0, "a trim never lengthens a scene: " + no);
        // the alert's limit comes from its list entry, and the owner's own value (Site Settings) wins when it's allowed
        eq(WarningList.limit(DraggingScenes.ALERT, "seconds", 0), 1.5);
        eq(WarningList.limit(DraggingScenes.ALERT, "pad", 0), 0.5);
        eq(WarningList.limitError(DraggingScenes.ALERT, "seconds", 3.0), null);
        check(WarningList.limitError(DraggingScenes.ALERT, "seconds", 30.0) != null, "over its most is refused");
        check(WarningList.limitError(DraggingScenes.ALERT, "nope", 1.0) != null, "a limit it hasn't is refused");
        owner(Util.obj(DraggingScenes.ALERT, Util.obj("seconds", 8.0)));
        eq(WarningList.limit(DraggingScenes.ALERT, "seconds", 0), 8.0);
        check(DraggingScenes.of(r2, measured(r2, scene(2.0), 1.0, 8.5), Map.of()) == null, "the owner's 8 s: 6.6 s of stillness is fine");
        owner(Util.obj(DraggingScenes.ALERT, Util.obj("seconds", 99.0)));
        eq(WarningList.limit(DraggingScenes.ALERT, "seconds", 0), 1.5);   // out of its range: the list's value
        owner(Map.of());
    }

    private static void owner(Map<String, Object> limits) {
        try {
            java.nio.file.Path f = pixelstudios.store.Store.settingsPath();
            java.nio.file.Files.createDirectories(f.getParent());
            Map<String, Object> s = new java.util.LinkedHashMap<>(Util.map(pixelstudios.store.StoreLoader.loadSettings()));
            s.put(pixelstudios.store.AlertLimits.KEY, limits);
            java.nio.file.Files.writeString(f, pixelstudios.util.Json.write(s));
            pixelstudios.store.AlertLimits.reset();
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
