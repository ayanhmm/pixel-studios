package pixelstudios.catalog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-17, the owner): one accuracy value from an item's scores (the average by default, or a formula), the
 * minimum a search asks for, and source tags in general names (several per item; an older single source still counts).
 * The page's static/js/catalog/accuracy.js has the same sums; its checks are in src/test/frontend/selftest/platform-fixes.js.
 */
public final class AccuracyTest {
    private AccuracyTest() {}

    private static Map<String, Object> score(Object value, String by, Object... more) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("score", value);
        e.put("by", by);
        for (int i = 0; i + 1 < more.length; i += 2) e.put(String.valueOf(more[i]), more[i + 1]);
        return e;
    }

    private static Map<String, Object> item(Object... entries) {
        Map<String, Object> x = new LinkedHashMap<>();
        x.put("accuracy", List.of(entries));
        return x;
    }

    public static void run() {
        // every score on 0 to 100: by its own scale, else by its size; one left out, or past 100, counts for nothing
        eq(Accuracy.percent(score(0.8, "a")), 80.0);
        eq(Accuracy.percent(score(7, "a")), 70.0);
        eq(Accuracy.percent(score(64, "a")), 64.0);
        eq(Accuracy.percent(score(3, "a", "scale", "1-5")), 50.0);
        eq(Accuracy.percent(score(4, "a", "scale", "5")), 80.0);
        check(Accuracy.percent(score(9, "a", "invalid", true)) == null && Accuracy.percent(score(500, "a")) == null && Accuracy.percent(score("x", "a")) == null, "left out");

        Map<String, Object> x = item(score(0.9, Accuracy.USER), score(6, "vision"), score(0.3, "clip", "invalid", true));
        eq(Accuracy.value(x, ""), 75.0);
        eq(Accuracy.value(x, "min"), 60.0);
        eq(Accuracy.value(x, "max"), 90.0);
        eq(Accuracy.value(x, "count"), 2.0);
        eq(Accuracy.value(x, "user"), 90.0);
        eq(Accuracy.value(x, "scorers"), 60.0);
        eq(Accuracy.value(x, "(user * 2 + scorers) / 3"), 80.0);
        eq(Accuracy.value(x, "by(\"vision\")"), 60.0);
        eq(Accuracy.value(x, "either(by(\"nobody\"), 42)"), 42.0);
        check(Accuracy.value(item(), "") == null && Accuracy.value(x, "by(\"nobody\") + 1") == null, "unscored");

        // a formula is a small sum, never code: anything else is refused in plain words
        check(Accuracy.check("(avg + user) / 2") == null && Accuracy.check("") == null, "good formulas");
        for (String bad : List.of("avg +", "(avg", "avg; rm", "java.lang.System", "x".repeat(301)))
            check(Accuracy.check(bad) != null, "refused", bad);

        // the minimum: 0 to 100, a percent sign is fine; unscored items stay unless dropped
        eq(Accuracy.min("80%"), 80.0);
        eq(Accuracy.min(140), 100.0);
        check(Accuracy.min("") == null, "no minimum");
        boolean threw = false;
        try { Accuracy.min("lots"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "a minimum that isn't a number");
        check(Accuracy.passes(x, 70.0, "", false) && !Accuracy.passes(x, 80.0, "", false) && Accuracy.passes(x, 80.0, "user", false), "minimum");
        check(Accuracy.passes(item(), 50.0, "", false) && !Accuracy.passes(item(), 50.0, "", true) && !Accuracy.passes(item(), null, "", true), "unscored");

        // source tags: general names, no repeats, several per item; an old single source is still one
        eq(Sources.canonical("  Commons:  File:Cat.jpg "), "wikimedia commons");
        eq(Sources.canonical("Lottie"), "lottiefiles");
        eq(Sources.canonical("My  Camera"), "my camera");
        Map<String, Object> old = new LinkedHashMap<>(Map.of("source", "upload"));
        eq(Sources.of(old), List.of("uploaded"));
        Map<String, Object> many = new LinkedHashMap<>(Map.of("sources", List.of("commons", "Wikimedia Commons", "openverse")));
        eq(Sources.of(many), List.of("wikimedia commons", "openverse"));
        eq(Sources.parse("lottie, upload ,lottie"), List.of("lottiefiles", "uploaded"));
        check(Sources.parse(List.of("y".repeat(Sources.MAX_LEN + 1))) == null, "too long");
        check(Sources.parse(java.util.stream.IntStream.range(0, Sources.MAX + 1).mapToObj(i -> (Object) ("s" + i)).toList()) == null, "too many");
        check(Sources.hasAll(many, List.of("Commons", "openverse")) && !Sources.hasAll(many, List.of("uploaded")) && Sources.hasAll(old, List.of()), "filter by sources");
    }
}
