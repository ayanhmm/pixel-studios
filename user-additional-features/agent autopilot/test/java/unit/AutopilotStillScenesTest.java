package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.tools.AutopilotStillScenes;
import pixelstudios.addons.autopilot.tools.AutopilotStoryFaults;
import pixelstudios.addons.autopilot.tools.AutopilotWarnings;
import pixelstudios.catalog.Movements;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** (2026-12-24, the owner's "add a warning sort of check") Which scenes are called still, which gesture is used again and again, and that neither holds anything back. */
final class AutopilotStillScenesTest {
    private AutopilotStillScenesTest() {}

    private static final String KNEEL = "mv-test-kneel", BREATH = "mv-test-breath";

    static void run() {
        Movements.putMine(KNEEL, Util.obj("id", KNEEL, "name", "Test kneel", "steps", List.of(Util.obj("part", "leg-l", "kind", "keys", "keys", List.of(Util.obj("at", 0, "deg", 0), Util.obj("at", 1, "deg", 60))))));
        Movements.putMine(BREATH, Util.obj("id", BREATH, "name", "Test breath", "steps", List.of(Util.obj("part", "whole", "kind", "keys", "keys", List.of(Util.obj("at", 0, "y", 0), Util.obj("at", 1, "y", -1.1))))));
        try { still(); again(); onlyWarns(); }
        finally { Movements.removeMine(KNEEL); Movements.removeMine(BREATH); }
    }

    private static Map<String, Object> scene(Map<String, Object> person) {
        return Util.obj("id", "c-1", "images", Util.obj("characters", List.of("Karna")), "cast", Util.obj("characters", List.of(person)), "overrides", Util.obj("character", "still-character"));
    }

    private static boolean called(Map<String, Object> scene) { return !AutopilotStillScenes.of(List.of(scene)).isEmpty(); }

    private static void still() {
        Map<String, Object> way = Util.obj("points", List.of(Util.obj("x", 0, "y", 0), Util.obj("x", 40, "y", 0)));
        check(called(scene(Util.obj("talks", true))), "only talking is still");
        for (String small : List.of("m-face-smile", "m-excited", "m-head-bob", BREATH)) check(called(scene(Util.obj("moves", List.of(small)))), small + " is too small to see");
        check(!called(scene(Util.obj("moves", List.of(KNEEL)))), "a kneel is seen");
        check(!called(scene(Util.obj("moves", List.of("Test Kneel")))), "a document names it in words");
        check(!called(scene(Util.obj("actions", List.of(Util.obj("move", KNEEL, "when", "word:2"))))), "at a word too");
        check(!called(scene(Util.obj("moves", List.of("mv-not-there")))), "one that isn't known isn't complained about");
        check(!called(scene(Util.obj("path", way))), "a walk across");
        check(!called(scene(Util.obj("block", "walk-in"))) && called(scene(Util.obj("block", "slide-in-left"))) && called(scene(Util.obj("block", "talking"))), "someone walks in, not a stiff slide");
        Map<String, Object> arrow = scene(Util.obj("talks", true));
        arrow.put("cast", Util.obj("things", Util.obj("items", List.of(Util.obj("path", way)))));
        check(!called(arrow), "an arrow flies");
        check(!called(Util.obj("images", Util.obj("place", "Shrine"))), "a scene with nobody has nobody to move");
        Map<String, Object> site = scene(Util.obj("talks", true));
        site.put("template_effective", "");
        check(!called(site), "a scene made on a video site isn't judged");
    }

    private static void again() {
        List<Map<String, Object>> two = List.of(scene(Util.obj("moves", List.of(KNEEL))), scene(Util.obj("moves", List.of(KNEEL)))), three = new ArrayList<>(two);
        three.add(two.get(0));
        eq(AutopilotStillScenes.of(two), List.of());
        String said = AutopilotWarnings.all(AutopilotStillScenes.of(three));
        check(said.contains("Whole video") && said.contains("Test kneel (3 scenes)"), said);
    }

    /** In a draft it is one of the faults told; on a video it holds no build. */
    private static void onlyWarns() {
        List<Object> scenes = List.of(scene(Util.obj("talks", true)), scene(Util.obj("moves", List.of(KNEEL))));
        String said = String.join(" | ", AutopilotStoryFaults.in(Util.obj("scenes", scenes), "Karna", true));
        check(said.contains("nothing happens in scene(s) 1,"), said);
        List<Map<String, Object>> ws = AutopilotStillScenes.of(Util.maps(scenes));
        eq(ws.size(), 1);
        eq(Util.str(ws.get(0), "scene"), "Clip 1");
        eq(AutopilotWarnings.holdsBuild(ws), 0L);
        check(!AutopilotWarnings.all(ws).contains("MUST FIX"), "a warning only");
    }
}
