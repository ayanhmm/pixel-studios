package pixelstudios.addons.devtests;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.devtests.dao.TestCaseDao;
import pixelstudios.addons.devtests.dao.TestResultDao;
import pixelstudios.addons.devtests.dao.TestStudioFolder;
import pixelstudios.addons.devtests.service.TestCaseServiceImpl;
import pixelstudios.addons.devtests.service.TestResultServiceImpl;
import pixelstudios.addons.devtests.web.TestStudioRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/**
 * Dev test studio (2026-12-27, owner: "various test cases - each will be simple instructions that an ai agent could follow to test
 * different things - like qa"). The cases that come with it are in {@code test-cases/}; the user's own, and every result, are in its
 * user-data. The studio doesn't run anything here by itself: an agent reads a case, follows it and saves what it saw.
 */
public final class DevTestStudioAddOn implements AddOns.Server {
    private final TestStudioRoutes routes;

    public DevTestStudioAddOn() {
        TestResultDao results = new TestResultDao(TestStudioFolder::userData);
        routes = new TestStudioRoutes(new TestCaseServiceImpl(new TestCaseDao(TestStudioFolder::builtIn, TestStudioFolder::userData), results), new TestResultServiceImpl(results));
    }

    @Override public Response route(Request q) { return routes.route(q); }

    @Override public boolean isUpload(String method, List<String> parts) { return TestStudioRoutes.isScreenshot(method, parts); }
}
