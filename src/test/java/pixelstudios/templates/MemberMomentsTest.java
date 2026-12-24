package pixelstudios.templates;

import pixelstudios.util.Util;

import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a character or thing timed on a moment of the scene (2026-12-24). */
public final class MemberMomentsTest {
    private MemberMomentsTest() {}

    public static void run() {
        accepted();
        refused();
        nothingLeftPointing();
    }

    private static Map<String, Object> part(Object... more) { return Util.obj("part_times", List.of(Util.obj(more))); }

    static void accepted() {
        eq(MemberMoments.error(Util.obj("enter", Util.obj("style", "pop", "when", "word:4", "offset", -0.2), "exit", Util.obj("style", "fade", "when", "action:characters.0.0"))), null);
        eq(MemberMoments.error(part("part", "held", "show", false, "when", "word:last")), null);
        eq(MemberMoments.error(Util.obj("path", Util.obj("points", List.of(), "duration", 1))), null);
        eq(TemplateNeeds.motionError(Util.obj("path", Util.obj("points", List.of(Util.obj("x", 1, "y", 1), Util.obj("x", 9, "y", 9)), "duration", 0.1, "when", "word:2"))), null);
    }

    static void refused() {
        for (Map<String, Object> bad : List.of(Util.obj("enter", Util.obj("style", "pop", "when", "later")), Util.obj("exit", Util.obj("style", "fade", "offset", 1)),
                part("part", "held", "when", "start"), part("part", "Held!", "show", true, "when", "start"), part("part", "held", "show", true, "when", "word:x"),
                part("part", "held", "show", true, "when", "start", "at", 2), Util.obj("part_times", "held")))
            check(MemberMoments.error(bad) != null, bad);
    }

    /** A character taken away: what waited for it starts at the scene's start. */
    static void nothingLeftPointing() {
        Map<String, Object> enter = Util.obj("style", "pop", "when", "action:characters.3.0"), gone = Util.obj("part", "held", "show", false, "when", "in:characters.3");
        Map<String, Object> cast = Util.obj("characters", List.of(Util.obj("enter", enter, "part_times", List.of(gone))));
        eq(TemplateMembers.unpointAll(cast, cast, null, null), 2);
        check("start".equals(enter.get("when")) && "start".equals(gone.get("when")), cast);
    }
}
