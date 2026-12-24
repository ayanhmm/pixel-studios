package pixelstudios.catalog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2026-12-18, the owner: "a warnings system for creating images too, e.g. a warning for rigged images if eyes
 * are missing"): the warnings of one Catalog picture, and the Catalog search's Sort (az, za; newest and oldest keep items
 * with no date last). The page's badge and list are checked in src/test/frontend/selftest/platform-fixes-2.js.
 */
public final class ImageWarningsTest {
    private ImageWarningsTest() {}

    private static Map<String, Object> pic(Object... kv) {
        Map<String, Object> x = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) x.put(String.valueOf(kv[i]), kv[i + 1]);
        return x;
    }

    private static List<String> kinds(Map<String, Object> img) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> w : ImageWarnings.of(img)) out.add(String.valueOf(w.get("kind")));
        return out;
    }

    private static String svg(String inside) { return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 200 400\">" + inside + "</svg>"; }

    private static String problem(String inside) { return DrawingCheck.problem(DrawingCheck.of(svg(inside))); }

    /** (2026-12-24, the owner's Eklavya videos) a drawing whose colours are written where SVG doesn't read them comes out black: found; good drawings and plain icons aren't. */
    private static void drawnBlack() {
        String five = "<path d=\"M0 0h9v9z\" %s/>".repeat(5);
        String lost = problem(five.replace("%s", "cls-4=\"#1a1a1a\""));
        check(lost.contains("black shape") && lost.contains("5 of its 5") && lost.contains("cls-4=\"#1a1a1a\""), lost);
        check(problem(five.replace("%s", "")).contains("have no colour"), "no colour at all");
        eq(problem(five.replace("%s", "fill=\"#a63\"")), "");
        eq(problem("<g fill=\"#a63\">" + five.replace("%s", "") + "</g>"), "");   // from the group round them
        eq(problem("<style>.a{fill:#a63}</style>" + five.replace("%s", "class=\"a\"")), "");
        eq(problem("<style>path{fill:#a63}</style>" + five.replace("%s", "")), "");
        eq(problem(five.replace("%s", "style=\"fill:#a63\"")), "");
        eq(problem(five.replace("%s", "stroke=\"#a63\"")), "");
        eq(problem("<defs><clipPath id=\"c\">" + five.replace("%s", "") + "</clipPath></defs><rect width=\"9\" height=\"9\" fill=\"#a63\"/>"), "");   // a clip isn't drawn
        eq(problem("<path d=\"M0 0h9v9z\"/>"), "");   // a plain one-shape icon is black on purpose
        check(problem("<path d=\"M0 0\">").contains("isn't valid SVG"), "not closed");
    }

    public static void run() {
        // a plain picture, and a whole rig, have nothing to say
        eq(kinds(pic("name", "Sky")), List.of());
        eq(kinds(pic("rig", List.of("head", "eyes", "mouth-open"))), List.of());
        eq(kinds(pic("rig", List.of("head", "eye-l", "eye-r", "mouth-a", "mouth-b"))), List.of());
        check(ImageWarnings.of(null).isEmpty(), "no picture");

        // the owner's example: rigged with no eyes
        eq(kinds(pic("rig", List.of("head", "mouth-open", "arm-l"))), List.of("Missing eyes"));
        eq(kinds(pic("rig", List.of("head", "eye-l", "mouth-open"))), List.of("One eye only"));
        eq(kinds(pic("rig", List.of("arm-l"))), List.of("Missing eyes", "Missing mouth", "Missing head"));

        // (2026-12-19, the owner) face and head warnings are for rigged characters only: a rigged tree, lamp or windmill, or a
        // rigged picture tagged as a thing or place, has no eyes to miss; one tagged as a character (or a person, animal…) still does
        eq(kinds(pic("rig", List.of("leaves", "flame"))), List.of());
        eq(kinds(pic("rig", List.of("spin", "wing-l", "wing-r"))), List.of());
        eq(kinds(pic("tags", List.of("thing"), "rig", List.of("head", "arm-l"))), List.of());
        eq(kinds(pic("tags", List.of("background"), "rig", List.of("leaves"))), List.of());
        eq(kinds(pic("tags", List.of("animal"), "rig", List.of("tail"))), List.of("Missing eyes", "Missing mouth", "Missing head"));
        eq(kinds(pic("tags", List.of("character"), "rig", List.of("head", "eyes", "mouth-a"))), List.of());
        check(ImageWarnings.isCharacter(pic(), List.of("mouth-open")) && !ImageWarnings.isCharacter(pic(), List.of("eyes", "tail")), "a character by its parts");

        // a 3D model's parts are bones: not checked; a file that is gone always is
        eq(kinds(pic("model", true, "rig", List.of("arm-l"))), List.of());
        eq(kinds(pic("file", "images/not-there-" + System.nanoTime() + ".svg")), List.of("Missing file"));

        drawnBlack();

        // a variant missing parts its movements use (the default variant is the picture itself)
        Map<String, Object> v = pic("rig", List.of("head", "eyes", "mouth-open"), "variants", List.of(
            pic("name", "Main", "default", true, "rig", List.of("head", "eyes", "mouth-open")),
            pic("name", "Winter", "rig", List.of("head", "mouth-open"))));
        eq(kinds(v), List.of("Variant missing parts"));
        check(String.valueOf(ImageWarnings.of(v).get(0).get("text")).contains("Winter") && String.valueOf(ImageWarnings.of(v).get(0).get("text")).contains("eyes"), "names the variant and the part");

        // Sort: by name either way; an unknown kind has no date, so newest keeps the order it came in
        List<Map<String, Object>> r = new ArrayList<>(List.of(pic("name", "b"), pic("name", "C"), pic("name", "a")));
        CatalogSearch.sortResults(r, "az");
        eq(r.stream().map(x -> x.get("name")).toList(), List.of("a", "b", "C"));
        CatalogSearch.sortResults(r, "za");
        eq(r.stream().map(x -> x.get("name")).toList(), List.of("C", "b", "a"));
        CatalogSearch.sortResults(r, "newest");
        eq(r.stream().map(x -> x.get("name")).toList(), List.of("C", "b", "a"));
        CatalogSearch.sortResults(r, "");
        eq(r.stream().map(x -> x.get("name")).toList(), List.of("C", "b", "a"));
        check(CatalogSearch.SORTS.contains("oldest") && !CatalogSearch.SORTS.contains("bogus"), "sorts");
    }
}
