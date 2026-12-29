package pixelstudios.catalog;

import pixelstudios.catalog.api.MediaFind;
import pixelstudios.catalog.validation.MediaFindValidator;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import pixelstudios.util.WordSearch;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-28): the paged search of pictures and sounds reads a search as the page does. The cases are in
 * src/test/frontend/selftest/search-cases.json, which the page's check (selftest/media-find.js) runs too, so the
 * studio and the page answer every one of them the same way: words, "-word" and "not word", Hindi, other names, the
 * spaces between words. Then what the search's inputs may be.
 */
public final class MediaFindTest {
    private MediaFindTest() {}

    public static void run() throws IOException {
        Map<String, Object> cases = Util.map(Json.parse(Files.readString(testsupport.helpers.TestEnvironment.ROOT.resolve("src/test/frontend/selftest/search-cases.json"))));
        // ---- words against a text, as the page's wordsMatch answers them
        for (Map<String, Object> c : Util.maps(cases.get("words")))
            eq(WordSearch.of(Util.str(c, "q")).matches(Util.str(c, "text").toLowerCase(java.util.Locale.ROOT)), Util.truthy(c, "match"), c);
        // ---- what a search reads of a picture or a sound: the same things as the Library's pages
        Map<String, Object> items = Util.map(cases.get("items"));
        for (Map<String, Object> f : Util.maps(cases.get("finds"))) {
            String list = Util.str(f, "list");
            WordSearch w = WordSearch.of(Util.str(f, "q"));
            List<String> got = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(items.get(list))) if (w.matches(MediaFindText.of(list, x))) got.add(Util.str(x, "id"));
            eq(got, Util.list(f.get("ids")), f);
        }
        // ---- the inputs
        MediaFindValidator.Read ok = MediaFindValidator.read("images", Map.of());
        check(ok.error() == null, ok.error());
        MediaFind d = ok.find();
        eq(List.of(d.page(), d.per(), d.hidden(), d.idsOnly(), d.ids() == null), List.of(1, 40, false, false, true), "nothing asked: page 1 of 40, hidden ones left out, every id");
        MediaFind a = MediaFindValidator.read("audio", Map.of("q", " rain ", "tags", "Weather, ,night", "kind", "effect", "sort", "long", "page", "2", "per", "10", "ids", List.of("a", "b"), "hidden", "1", "first", "Rain")).find();
        eq(List.of(a.words(), a.tags(), a.kind(), a.sort(), a.page(), a.per(), a.ids(), a.hidden(), a.first()), List.of("rain", List.of("weather", "night"), "effect", "long", 2, 10, List.of("a", "b"), true, "rain"), "read as given, tags in lower case");
        eq(MediaFindValidator.read("images", Map.of("fields", "ids", "per", 2000)).find().per(), 2000, "ids only: bigger pages");
        Map<String, Object> bad = new LinkedHashMap<>();
        for (Object[] b : new Object[][] { {"kind", "effect"}, {"kind", "photo"}, {"sort", "short"}, {"sort", "random"}, {"page", "0"}, {"page", "x"}, {"per", "0"}, {"per", "101"},
                {"per", 2.5}, {"fields", "all"}, {"tags", List.of(1)}, {"ids", 7}, {"q", "x".repeat(301)}, {"first", "x".repeat(41)}, {"q", List.of("a")} }) {
            bad.clear();
            bad.put((String) b[0], b[1]);
            check(MediaFindValidator.read("images", bad).error() != null, "refused for pictures", bad);
        }
        check(MediaFindValidator.read("audio", Map.of("sort", "short")).error() == null, "short is a sort for sounds");
        check(MediaFindValidator.read("audio", Map.of("per", "100")).error() == null, "100 is the most on a page");
        check(MediaFindValidator.read("videos", Map.of()).error() != null, "only pictures and sounds");
        List<String> many = new ArrayList<>();
        for (int i = 0; i <= MediaFind.MOST_ONLY; i++) many.add("id" + i);
        check(MediaFindValidator.read("images", Map.of("ids", many)).error() != null, "at most " + MediaFind.MOST_ONLY + " ids");
    }
}
