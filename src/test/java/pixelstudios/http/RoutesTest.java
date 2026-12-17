package pixelstudios.http;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: route tables (2026-12-17). Asked in order, the first answer wins, later groups aren't asked, and a
 *  request no group knows gets null, so the next table (or the 404) is reached as before. */
public final class RoutesTest {
    private RoutesTest() {}

    public static void run() throws IOException {
        List<String> asked = new ArrayList<>();
        Routes ideas = q -> { asked.add("ideas"); return q.is("GET", "ideas") ? Response.ok(Map.of("from", "ideas")) : null; };
        Routes any = q -> { asked.add("any"); return Response.ok(Map.of("from", "any")); };
        Routes never = q -> { asked.add("never"); return null; };
        Request get = new Request("GET", List.of("ideas"), Map.of(), null, null, null);
        Request other = new Request("GET", List.of("sites"), Map.of(), null, null, null);

        check(Routes.first(List.of(ideas, any, never), get) != null);
        eq(asked, List.of("ideas"), "the first group that answers ends the search");
        asked.clear();
        check(Routes.first(List.of(ideas, any, never), other) != null);
        eq(asked, List.of("ideas", "any"));
        asked.clear();
        eq(Routes.first(List.of(ideas, never), other), null, "nobody knows it: null, for the next table");
        eq(asked, List.of("ideas", "never"));
        eq(Routes.first(List.of(), other), null);
    }
}
