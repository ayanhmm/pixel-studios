package pixelstudios.scenes;

import pixelstudios.catalog.AudioRhythm;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2026-12-30): a scene's named marks (TimeMarks), their moments (SoundMoments.SFX_WHEN) and a sound's rhythm (AudioRhythm). */
public final class TimeMarksTest {
    private TimeMarksTest() {}

    private static Map<String, Object> list(String label, Object... times) { return Util.obj("label", label, "times", List.of(times)); }

    public static void run() {
        // good marks, nothing, and {} are all fine
        check(TimeMarks.error(Util.obj("beats", list("Beats", 0.5, 1.0, 1.5), "strong-2", list("Strong beats", 0.5))) == null);
        check(TimeMarks.error(null) == null && TimeMarks.error(Util.obj()) == null);
        // bad ones: a name, a label, a time past 600 s, a time that isn't a number, too many lists or times
        check(TimeMarks.error("beats") != null && TimeMarks.error(Util.obj("Beats", list("x", 1))) != null && TimeMarks.error(Util.obj("1st", list("x", 1))) != null);
        check(TimeMarks.error(Util.obj("beats", list("x".repeat(61), 1))) != null);
        check(TimeMarks.error(Util.obj("beats", list("x", 601))) != null && TimeMarks.error(Util.obj("beats", list("x", -1))) != null && TimeMarks.error(Util.obj("beats", list("x", "1"))) != null);
        check(TimeMarks.error(Util.obj("beats", Util.obj("label", "x"))) != null);
        Map<String, Object> many = Util.obj();
        for (int i = 0; i < 9; i++) many.put("m" + i, list("x", 1));
        check(TimeMarks.error(many) != null);
        List<Object> ts = new ArrayList<>();
        for (int i = 0; i < 401; i++) ts.add(i * 0.5);
        check(TimeMarks.error(Util.obj("beats", Util.obj("times", ts))) != null);
        // saved in order, to the millisecond; empty lists left out; nothing left is null (taken away)
        eq(TimeMarks.clean(Util.obj("beats", list(" Beats ", 1.23456, 0.5), "none", list("x"))), Util.obj("beats", Util.obj("label", "Beats", "times", List.of(0.5, 1.235))));
        check(TimeMarks.clean(Util.obj("none", list("x"))) == null && TimeMarks.clean(null) == null);

        // a mark is a moment wherever a sound's is; the old moments are unchanged
        for (String w : List.of("mark:beats:0", "mark:beats:399", "mark:strong:first", "mark:my-beat:last", "start", "word:3", "action:characters.0.1"))
            check(SoundMoments.SFX_WHEN.matcher(w).matches(), w);
        for (String w : List.of("mark:Beats:1", "mark:beats:1000", "mark:beats", "mark::1", "marks:beats:1"))
            check(!SoundMoments.SFX_WHEN.matcher(w).matches(), w);

        // a sound's rhythm: tempo 20–300, first 0–600, bar 2–12; bar 4 when not given; null takes it away
        check(AudioRhythm.error(Util.obj("tempo", 120, "first", 0.42, "bar", 3)) == null && AudioRhythm.error(Util.obj("tempo", 90)) == null && AudioRhythm.error(null) == null);
        for (Object bad : List.of(Util.obj("tempo", 10), Util.obj("tempo", 301), Util.obj("tempo", 120, "bar", 1), Util.obj("tempo", 120, "bar", 4.5),
                Util.obj("tempo", 120, "first", -1), Util.obj("first", 1), Util.obj("tempo", 120, "swing", 1), "120"))
            check(AudioRhythm.error(bad) != null, bad);
        eq(AudioRhythm.clean(Util.obj("tempo", 119.996, "first", 0.12345)), Util.obj("tempo", 120.0, "first", 0.123, "bar", 4));
        Map<String, Object> a = Util.obj("id", "aud-1");
        AudioRhythm.apply(a, Util.obj("rhythm", Util.obj("tempo", 140, "bar", 4)));
        eq(a.get("rhythm"), Util.obj("tempo", 140.0, "first", 0.0, "bar", 4));
        AudioRhythm.apply(a, Util.obj("name", "x"));
        check(a.containsKey("rhythm"), "left alone when not sent");
        Map<String, Object> off = new java.util.HashMap<>();
        off.put("rhythm", null);
        AudioRhythm.apply(a, off);
        check(!a.containsKey("rhythm"), "null takes it away");
    }
}
