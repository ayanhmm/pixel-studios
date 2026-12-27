package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import java.util.List;
import java.util.function.BiFunction;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.JsonValue.arr;
import static testsupport.helpers.JsonValue.obj;

/** Part of the test group autopilot_mcp (2026-12-27): an assistant writes, lists, opens and changes a test case, and saves what it saw. */
final class AutopilotTestingChecks {
    private AutopilotTestingChecks() {}

    /** tool: calls one over MCP, answering its result. */
    static void overMcp(BiFunction<String, JsonValue, JsonValue> tool, List<String> offered) {
        if (!Api.addonThere("dev-test-studio")) return;
        check(offered.containsAll(List.of("list_test_cases", "open_test_case", "save_test_result", "add_test_case", "change_test_case")), offered);
        String made = text(tool.apply("add_test_case", obj("name", "TEST over MCP", "description", "why", "folders", arr("TEST folder/Inside"), "steps", arr("Open it", "Press it"), "expect", "It opens"))), id = made.replaceAll("(?s).*(tc-[0-9a-f]+).*", "$1");
        try {
            check(text(tool.apply("list_test_cases", obj("folder", "TEST folder"))).contains(id + ": TEST over MCP [stale]"), "listed under the folder around its own");
            check(!text(tool.apply("list_test_cases", obj("folder", "TEST"))).contains(id), "a folder is matched whole, not by its first letters");
            check(text(tool.apply("open_test_case", obj("id", id))).contains("Press it"), "opened");
            check(tool.apply("save_test_result", obj("id", id, "result", "fail", "by", "Test")).truthy("isError"), "a fail says why");
            check(text(tool.apply("save_test_result", obj("id", id, "result", "fail", "reason", "It was blank", "by", "Test"))).contains("/screenshot"), "and where its screenshot goes");
            check(text(tool.apply("list_test_cases", obj("state", "fail"))).contains("It was blank"), "the failing ones, with the reason");
            check(text(tool.apply("change_test_case", obj("id", id, "name", "TEST renamed"))).contains("TEST renamed"), "changed");
            check(tool.apply("open_test_case", obj("id", "no-such-case")).truthy("isError"), "one that isn't there");
        } finally {
            Http.call("DELETE", "/api/dev-test-studio/cases/" + id);
            Http.call("POST", "/api/dev-test-studio/cases/" + id + "/delete-for-good", obj());
        }
    }

    private static String text(JsonValue r) { return r.get("content").get(0).str("text"); }
}
