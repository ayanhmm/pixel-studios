package pixelstudios.addons.devtests.web;

import pixelstudios.addons.devtests.api.TestCaseService;
import pixelstudios.addons.devtests.api.TestResultService;
import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * /api/dev-test-studio. GET cases, GET summary, GET cases/&lt;id&gt;; POST cases {name, description, folders, start, steps, expect, clean_up, covers}
 * adds one, POST cases/&lt;id&gt; changes one, POST cases/&lt;id&gt;/duplicate | restore | delete-for-good, DELETE cases/&lt;id&gt;;
 * POST folders {path, from?}, POST folders/delete {path};
 * POST cases/&lt;id&gt;/results {result, reason, by}, DELETE cases/&lt;id&gt;/results/&lt;run&gt;, POST and GET …/results/&lt;run&gt;/screenshot
 * (a raw picture in, {data} out). Outside the studio's lock: it only touches this add-on's own files.
 */
public final class TestStudioRoutes {
    private final TestCaseService cases;
    private final TestResultService results;

    public TestStudioRoutes(TestCaseService cases, TestResultService results) { this.cases = cases; this.results = results; }

    public static boolean isScreenshot(String method, List<String> p) {
        return method.equals("POST") && p.size() == 6 && p.get(0).equals(TestStudioKeys.ID) && p.get(1).equals(TestStudioKeys.CASES) && p.get(3).equals(TestStudioKeys.RESULTS) && p.get(5).equals(TestStudioKeys.SCREENSHOT);
    }

    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals(TestStudioKeys.ID)) return null;
        boolean get = q.method().equals("GET"), post = q.method().equals("POST"), delete = q.method().equals("DELETE");
        Map<String, Object> b = q.body();
        if (get && q.is("GET", TestStudioKeys.ID, "summary")) return cases.summary();
        if (post && q.is("POST", TestStudioKeys.ID, TestStudioKeys.FOLDERS)) return Util.str(b, "from").isEmpty() ? cases.addFolder(Util.str(b, "path")) : cases.renameFolder(Util.str(b, "from"), Util.str(b, "path"));
        if (post && q.is("POST", TestStudioKeys.ID, TestStudioKeys.FOLDERS, "delete")) return cases.deleteFolder(Util.str(b, "path"));
        if (!p.get(1).equals(TestStudioKeys.CASES)) return null;
        if (p.size() == 2) return get ? cases.all() : post ? cases.add(b) : null;
        String id = p.get(2);
        if (p.size() == 3) return get ? cases.one(id) : post ? cases.change(id, b) : delete ? cases.delete(id) : null;
        if (p.size() == 4 && post) switch (p.get(3)) {
            case "duplicate": return cases.duplicate(id);
            case "restore": return cases.restore(id);
            case "delete-for-good": return cases.deleteForGood(id);
            default: break;
        }
        return p.get(3).equals(TestStudioKeys.RESULTS) ? resultRoute(q, id, p) : null;
    }

    private Response resultRoute(Request q, String id, List<String> p) {
        Response there = cases.one(id);
        if (there.status() != 200) return there;
        if (p.size() == 4 && q.method().equals("POST")) return results.save(id, q.body());
        if (p.size() == 5 && q.method().equals("DELETE")) return results.delete(id, p.get(4));
        if (p.size() != 6 || !p.get(5).equals(TestStudioKeys.SCREENSHOT)) return null;
        return q.method().equals("POST") ? results.setScreenshot(id, p.get(4), q.upload()) : q.method().equals("GET") ? results.screenshot(id, p.get(4)) : null;
    }
}
