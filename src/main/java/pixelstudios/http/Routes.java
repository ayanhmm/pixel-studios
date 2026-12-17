package pixelstudios.http;

import java.io.IOException;
import java.util.List;

/**
 * One group of routes (2026-12-17): answers a request it knows, or {@code null} so the next group is asked. The
 * studio's routes are ordered lists of these, read top to bottom, so where a route is answered stays visible in one
 * place and a new group is one line.
 */
@FunctionalInterface
public interface Routes {
    /** The answer, or {@code null} when this group has no such route. */
    Response route(Request q) throws IOException;

    /** The first answer in the table's order, or {@code null} when no group knows the request. */
    static Response first(List<Routes> table, Request q) throws IOException {
        for (Routes routes : table) {
            Response r = routes.route(q);
            if (r != null) return r;
        }
        return null;
    }
}
