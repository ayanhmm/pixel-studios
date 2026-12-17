package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Short forms of calls the catalog, scenes and templates tests make over and over. */
public final class Calls {
    private Calls() {}

    /** The status of a POST with a JSON body (null: no body). */
    public static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    public static int getStatus(String path) { return Http.call("GET", path).status(); }

    public static int deleteStatus(String path) { return Http.call("DELETE", path).status(); }

    /** Send these bytes as an upload of a file with this name. */
    public static Http.Res upload(String path, byte[] data, String filename) {
        return Http.raw("POST", path, data, Map.of("X-Filename", filename));
    }

    /** A list of n of the same thing (Python's [x] * n). */
    public static List<Object> times(Object x, int n) { return Collections.nCopies(n, x); }

    /** A picture of the Catalog, as the state shows it now. */
    public static JsonValue image(String id) { return Api.state().get("images").byId(id); }

    public static JsonValue projectOf(String id) { return Api.state().get("projects").byId(id); }

    /** The first thing in Recently deleted that matches. */
    public static JsonValue binItem(java.util.function.Predicate<JsonValue> p) { return Api.get("/api/bin").get("items").find(p); }

    /** The Python that the studio starts stand-in model hosts with. */
    public static String python() { return Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip(); }
}
