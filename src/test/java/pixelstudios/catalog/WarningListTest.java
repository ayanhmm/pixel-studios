package pixelstudios.catalog;

import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-01, the owner: "warnings in config files … an unknown fact or a wrong value kind fails a test"): the list
 * configs/lists/warnings.json is whole, its rules work as written, its words fill as the page's do, and every entry that is worked out
 * by code has that code, and the other way round (a warning in code that the list hasn't got fails).
 */
public final class WarningListTest {
    private WarningListTest() {}

    @SuppressWarnings("unchecked")
    private static Map<String, Object> made(String json) { return (Map<String, Object>) Json.parse(json); }

    public static void run() {
        // the list as it ships is whole
        eq(WarningList.problems(), List.of());
        check(WarningList.warnings().size() >= 30, "the warnings list wasn't read", WarningList.warnings().size());

        // a made-up list: each kind of mistake is named
        String facts = "\"facts\": [{\"name\": \"n\", \"kind\": \"number\", \"unit\": \"s\", \"about\": \"a number\"}, {\"name\": \"y\", \"kind\": \"yes_no\", \"unit\": \"yes or no\", \"about\": \"a yes\"}], \"groups\": [{\"id\": \"g\"}], ";
        String base = "{\"id\": \"w\", \"name\": \"W\", \"group\": \"g\", \"must_fix\": false, \"on\": true, \"text\": \"hi\", ";
        check(WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"rule\": {\"fact\": \"nope\", \"is\": true}}]}")).get(0).contains("isn't one of the facts"), "an unknown fact");
        check(WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"rule\": {\"fact\": \"n\", \"more_than\": \"three\"}}]}")).get(0).contains("wrong kind"), "a wrong value kind");
        check(WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"rule\": {\"fact\": \"y\", \"is\": 1}}]}")).get(0).contains("wrong kind"), "a number for a yes");
        check(WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"rule\": {\"fact\": \"n\", \"looks_like\": 3}}]}")).get(0).contains("one of more_than"), "an unknown way to compare");
        check(!WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"rule\": {\"fact\": \"n\", \"more_than\": {\"limit\": \"x\"}}}]}")).isEmpty(), "a limit it hasn't got");
        check(!WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"check\": \"code\", \"rule\": {\"fact\": \"y\", \"is\": true}}]}")).isEmpty(), "code and a rule");
        check(!WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"check\": \"code\"}, " + base + "\"check\": \"code\"}]}")).isEmpty(), "an id twice");
        check(!WarningList.problems(made("{" + facts + "\"warnings\": [" + base + "\"where\": \"page\", \"rule\": {\"fact\": \"y\", \"is\": true}}]}")).isEmpty(), "a rule on the page");
        eq(WarningList.problems(made("{" + facts + "\"warnings\": [" + base.replace("\"hi\"", "\"{n} s\"")
                + "\"limits\": {\"most\": {\"value\": 2, \"unit\": \"s\", \"about\": \"x\"}}, \"rule\": {\"any\": [{\"fact\": \"n\", \"more_than\": {\"limit\": \"most\"}}, {\"fact\": \"y\", \"is_missing\": true}]}}]}")), List.of());

        // rules: compared as written; a fact not given is missing; and/or
        Map<String, Object> lim = Util.obj("most", Util.obj("value", 2));
        Object more = made("{\"fact\": \"n\", \"more_than\": {\"limit\": \"most\"}}");
        check(WarningList.holds(more, Map.of("n", 2.5), lim) && !WarningList.holds(more, Map.of("n", 2), lim) && !WarningList.holds(more, Map.of(), lim), "more_than a limit");
        check(WarningList.holds(made("{\"fact\": \"n\", \"less_than\": 1}"), Map.of("n", 0.5), lim), "less_than");
        check(WarningList.holds(made("{\"fact\": \"y\", \"is_missing\": true}"), Map.of(), lim) && !WarningList.holds(made("{\"fact\": \"y\", \"is_missing\": true}"), Map.of("y", false), lim), "is_missing");
        check(!WarningList.holds(made("{\"fact\": \"y\", \"is_not\": true}"), Map.of(), lim), "is_not on a missing fact is false");
        Object both = made("{\"all\": [{\"fact\": \"y\", \"is\": true}, {\"fact\": \"n\", \"more_than\": 1}]}"), either = made("{\"any\": [{\"fact\": \"y\", \"is\": true}, {\"fact\": \"n\", \"more_than\": 1}]}");
        check(!WarningList.holds(both, Map.of("y", true, "n", 0), lim) && WarningList.holds(either, Map.of("y", true, "n", 0), lim), "all and any");

        // the scene rules give today's warnings, in today's order
        Map<String, Object> f = new LinkedHashMap<>(Map.of("scenes_silent", false, "voice_missing", true, "has_voice", true, "voice_stale", true, "voice_remake", false, "file_missing", true, "rendered", false));
        f.put("camera_note", "The camera moment is gone.");
        eq(WarningList.holding("scene", f), List.of("camera", "voice-missing", "left-out-file-missing", "voice-stale"));
        f.put("scenes_silent", true); f.put("rendered", true); f.remove("camera_note");
        eq(WarningList.holding("scene", f), List.of("left-out-made-missing"));
        eq(WarningList.text("camera", Map.of("camera_note", "The camera moment is gone.")), "The camera moment is gone.");

        // words: forms, placeholders from the values and then from the limits, numbers as the page shows them
        eq(WarningList.text("missing-pictures", "many", Map.of("list", "A, B")), "A, B are missing, so it's made without them.");
        eq(WarningList.text("not-own-pictures", "one", Map.of("count", 1)), "1 of its pictures isn't this video's or project's, so it isn't shown. Add it to the video's Images.");
        eq(WarningList.show(2.0), "2"); eq(WarningList.show(2.5), "2.5"); eq(WarningList.show(0.1 + 0.2), "0.3"); eq(WarningList.show(-9), "-9");
        eq(WarningList.limit("dead-air", "seconds", 0), 1.0);
        eq(WarningList.limit("nope", "x", 7), 7.0);
        Map<String, Object> w = WarningList.warn("left-out-site", "", "site", "Kling");
        eq(w.get("kind"), "Left out"); eq(w.get("must_fix"), true); eq(w.get("alert"), "left-out-site");
        eq(w.get("text"), "It's made on Kling and isn't downloaded yet, so Compile leaves it out.");

        codeAndList();
    }

    private static final Pattern USED = Pattern.compile("(?:WarningList\\.(?:warn|text|name|limit|mustFix|on)|warnText|warnName|warnLimit|warnDef|warn\\(label, id,|finding\\([^,]+,|stretch\\(plan,)\\s*\\(?\"([a-z0-9-]+)\"");

    /** Every warning that code works out has its code, and every id code names is in the list. */
    private static void codeAndList() {
        Set<String> used = new LinkedHashSet<>(), listed = new LinkedHashSet<>(), code = new LinkedHashSet<>();
        for (Map<String, Object> w : WarningList.warnings()) {
            listed.add(Util.str(w, "id"));
            if (WarningList.CHECK_CODE.equals(Util.str(w, "check"))) code.add(Util.str(w, "id"));
        }
        for (String dir : List.of("src/main/java", "static/js", "user-additional-features")) {
            try (Stream<Path> s = Files.walk(TestEnvironment.ROOT.resolve(dir))) {
                s.filter(p -> p.toString().endsWith(".java") || p.toString().endsWith(".js")).filter(p -> !p.toString().contains("/user-data/")).forEach(p -> {
                    Matcher m = USED.matcher(Text.read(p));
                    while (m.find()) used.add(m.group(1));
                });
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        // a few are named through a small helper or a list of ids in the code (VideoWarnings' and ImageWarnings' warn, overlaps.js
        // SERVER_*, VideoWarningServiceImpl): those names count too
        for (String p : List.of("static/js/builds/overlaps.js", "src/main/java/pixelstudios/videos/service/VideoWarningServiceImpl.java",
                "src/main/java/pixelstudios/videos/VideoWarnings.java", "src/main/java/pixelstudios/catalog/ImageWarnings.java")) {
            Matcher m = Pattern.compile("\"([a-z0-9]+(?:-[a-z0-9]+)+)\"").matcher(Text.read(TestEnvironment.ROOT.resolve(p)));
            while (m.find()) if (listed.contains(m.group(1))) used.add(m.group(1));
        }
        Set<String> notListed = new LinkedHashSet<>(used); notListed.removeAll(listed);
        eq(notListed, Set.of());   // code naming a warning the list hasn't got
        Set<String> noCode = new LinkedHashSet<>(code); noCode.removeAll(used);
        eq(noCode, Set.of());      // a warning the list says code works out, with no code that does
    }
}
