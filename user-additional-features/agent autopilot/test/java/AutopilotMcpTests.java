package addontests.autopilot;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static testsupport.helpers.Check.check;

/**
 * Test group: autopilot_mcp (2026-12-24, the owner: an MCP server inside Auto-pilot's folder, off by default, on this
 * computer only, offering Auto-pilot's read and edit tools as Settings → Permissions allows them). Real MCP calls, made
 * the way a client makes them, against the test studio's server.
 */
final class AutopilotMcpTests {
    private AutopilotMcpTests() {}

    private static final String ID = "autopilot-mcp-server", ROUTE = "/api/autopilot-mcp";
    private static final HttpClient HTTP = HttpClient.newBuilder().proxy(ProxySelector.of(null)).connectTimeout(Duration.ofSeconds(5)).build();

    static void autopilotMcp(TestContext ctx) {
        if (!Api.addonThere("agent-autopilot") || !Api.addonThere(ID)) return;
        JsonValue st = Api.get(ROUTE);
        check(st.get("settings").get("on").isFalse() && st.get("status").get("running").isFalse(), "off until the owner turns it on", st.get("settings"), st.get("status"));
        check(st.get("groups").filter(g -> g.get("over_mcp").isTrue()).size() == 19 && st.get("settings").get("groups").size() == 18, "the read, look, edit and 3D groups", st.get("settings").get("groups"));
        // (2027-01-01, the owner: "Keep it as its own group in the MCP settings, off until he ticks it")
        check(st.get("groups").find(g -> g.str("id").equals("building")).get("builds").isTrue() && !st.get("settings").get("groups").contains("building"), "building videos: offered, off until ticked", st.get("settings").get("groups"));
        check(st.str("bridge").endsWith(TestEnvironment.WINDOWS ? "stdio-bridge.bat" : "stdio-bridge.sh"), st.str("bridge"));
        badPorts();
        int port = Programs.freePort();
        JsonValue on = Api.ok(ROUTE, Map.of("on", true, "port", port));
        check(on.get("status").get("running").isTrue() && on.get("status").num("port") == port, on.get("status"));
        JsonValue ap = Api.get("/api/autopilot").get("settings");
        try {
            Mcp m = new Mcp(port);
            talk(m, port);
            refusals(m, port);
            permissions(m);
            pageWork(m);
            building(m);
            AutopilotTestingChecks.overMcp(m::tool, m.tools());
            bridge(port);
            calls();
            Api.ok(ROUTE, Map.of("on", false));
            check(Api.get(ROUTE).get("status").get("running").isFalse(), "turned off");
            check(m.post(init(), "127.0.0.1:" + port, null, null).status() == 0, "nothing listens once it's off");
        } finally {
            Api.ok(ROUTE, Map.of("on", false, "port", 8766));
            Api.ok("/api/autopilot/settings", Map.of("paused", ap.truthy("paused")));
        }
    }

    /** The studio's own port, and ports below 1024 or above 65535, are refused. */
    private static void badPorts() {
        for (int p : List.of(TestEnvironment.PORT, 80, 70000)) {
            Api.Other a = Api.callOn(TestEnvironment.PORT, "POST", ROUTE, Map.of("port", p));
            check(a.status() == 400, p, a.status(), a.text());
        }
    }

    /** initialize, the session, tools/list, a read call, save_draft, a tool from a group not offered, a batch, ending the session. */
    private static void talk(Mcp m, int port) {
        Res r = m.post(init(), host(port), null, null);
        check(r.status() == 200 && r.session() != null && r.session().startsWith("mcp-"), r);
        JsonValue res = r.json().get("result");
        check(res.str("protocolVersion").equals("2025-06-18") && res.get("serverInfo").str("name").equals("pixel-studios") && res.get("capabilities").has("tools"), res);
        m.session = r.session();
        check(m.call(JsonValue.obj("jsonrpc", "2.0", "method", "notifications/initialized")).status() == 202, "a notification gets 202");
        List<String> names = m.tools();
        List<String> offered = Api.get(ROUTE).get("tools").list().stream().map(t -> t.str("name")).toList();
        check(names.equals(offered), "tools/list is what the panel lists", names, offered);
        check(names.contains("studio_overview") && names.contains("save_draft") && !names.contains("delete_video") && !names.contains("build_video")
                && !names.contains("write_video_document") && !names.contains("load_tools"), names);
        JsonValue def = m.rpc("tools/list", JsonValue.obj()).get("result").get("tools").find(t -> t.str("name").equals("studio_overview"));
        check(def.get("inputSchema").str("type").equals("object") && def.get("annotations").get("readOnlyHint").isTrue(), def);
        JsonValue over = m.tool("studio_overview", JsonValue.obj());
        check(!over.truthy("isError") && over.get("content").get(0).str("text").length() > 20, over);
        JsonValue doc = JsonValue.obj("title", "Made over MCP", "scenes", JsonValue.arr(JsonValue.obj("say", "A line for the first scene.")));
        JsonValue saved = m.tool("save_draft", JsonValue.obj("document", doc));
        check(!saved.truthy("isError") && saved.get("content").get(0).str("text").contains("dr-"), saved);
        JsonValue del = m.rpc("tools/call", JsonValue.obj("name", "delete_video", "arguments", JsonValue.obj()));
        check(del.get("error").num("code") == -32602 && del.get("error").str("message").contains("doesn't offer yet"), del);
        JsonValue unknown = m.rpc("resources/list", JsonValue.obj());
        check(unknown.get("error").num("code") == -32601, unknown);
        Res batch = m.call(JsonValue.arr(JsonValue.obj("jsonrpc", "2.0", "id", 7, "method", "ping"), JsonValue.obj("jsonrpc", "2.0", "method", "notifications/cancelled")));
        check(batch.status() == 200 && batch.json().size() == 1 && batch.json().get(0).num("id") == 7, batch);
        Res ended = m.send("DELETE", null, host(port), null, m.session, null);
        check(ended.status() == 204, ended);
        check(m.call(JsonValue.obj("jsonrpc", "2.0", "id", 8, "method", "tools/list")).status() == 404, "an ended session is unknown");
        m.session = m.post(init(), host(port), null, null).session();
    }

    /** On this computer only: another Host or Origin, the studio's own page, a GET, plain text, no session, bad JSON, an unknown version. */
    private static void refusals(Mcp m, int port) {
        check(m.post(init(), "evil.example:" + port, null, null).status() == 403, "another Host");
        check(m.post(init(), host(port), "http://evil.example", null).status() == 403, "another Origin");
        check(m.post(init(), host(port), TestEnvironment.B, null).status() == 403, "the studio's own page");
        check(m.post(init(), host(port), "http://localhost:" + port, null).status() == 200, "its own origin");
        check(m.send("GET", null, host(port), null, null, null).status() == 405, "GET");
        check(m.send("POST", "{}", host(port), null, null, "text/plain").status() == 415, "plain text");
        check(m.send("POST", JsonValue.obj("jsonrpc", "2.0", "id", 1, "method", "tools/list").toString(), host(port), null, null, null).status() == 400, "no session");
        check(m.send("POST", JsonValue.obj("jsonrpc", "2.0", "id", 1, "method", "tools/list").toString(), host(port), null, "mcp-nope", null).status() == 404, "unknown session");
        Res bad = m.send("POST", "{not json", host(port), null, m.session, null);
        check(bad.status() == 400 && bad.json().get("error").num("code") == -32700, bad);
        check(m.send("POST", init().toString(), host(port), null, null, null, "1999-01-01").status() == 400, "an unknown protocol version");
    }

    /** Ask me and Never tools aren't offered; a paused Auto-pilot pauses MCP calls; fewer groups, fewer tools. */
    private static void permissions(Mcp m) {
        try {
            Api.ok("/api/autopilot/settings", Map.of("permissions", Map.of("tool:studio_overview", "never", "sounds", "ask")));
            List<String> names = m.tools();
            check(!names.contains("studio_overview") && names.stream().noneMatch(n -> n.startsWith("sound_")) && names.contains("search_studio"), names);
            JsonValue no = m.rpc("tools/call", JsonValue.obj("name", "studio_overview", "arguments", JsonValue.obj()));
            check(no.get("error").num("code") == -32602 && no.get("error").str("message").contains("Never"), no);
        } finally {
            Api.ok("/api/autopilot/settings", Map.of("permissions", Map.of("tool:studio_overview", "", "sounds", "allowed")));
        }
        check(m.tools().contains("studio_overview"), "back once allowed");
        try {
            Api.ok("/api/autopilot/settings", Map.of("paused", true));
            JsonValue p = m.tool("studio_overview", JsonValue.obj());
            check(p.truthy("isError") && p.get("content").get(0).str("text").contains("paused"), p);
        } finally {
            Api.ok("/api/autopilot/settings", Map.of("paused", false));
        }
        try {
            Api.ok(ROUTE, Map.of("groups", List.of("reading")));
            List<String> names = m.tools();
            check(names.contains("studio_overview") && !names.contains("save_draft") && !names.contains("start_video"), names);
        } finally {
            Api.ok(ROUTE, Map.of("groups", Api.get(ROUTE).get("groups").filter(g -> g.get("over_mcp").isTrue() && !g.get("builds").isTrue()).stream().map(g -> g.str("id")).toList()));
        }
    }

    /**
     * (2026-12-26, owner: "yes, add them") 3D things over MCP: what a studio page has to draw waits as a page job, a page takes it and reports,
     * and the call answers with what was saved, or why it failed. This test is the page (no Chrome); an ended session's job can still be reported.
     */
    private static void pageWork(Mcp m) {
        List<String> names = m.tools();
        check(names.containsAll(List.of("make_3d_prop", "make_3d_world", "make_3d_movement", "save_3d_character", "make_blocky_prop", "look_at_3d_object", "look_at_picture", "wait_for_page_jobs"))
                && !names.contains("review_video"), names);
        JsonValue shapes = m.rpc("tools/list", JsonValue.obj()).get("result").get("tools").find(t -> t.str("name").equals("make_3d_prop")).get("inputSchema").get("properties").get("shapes");
        check(shapes.str("type").equals("array") && shapes.get("items").str("type").equals("object"), "a list of objects is said to be one", shapes);
        JsonValue world = JsonValue.obj("name", "TEST over MCP", "world", JsonValue.obj("biome", "beach"), "description", "A beach made over MCP, only for this test.", "tags", JsonValue.arr("place", "test", "beach"));
        JsonValue made = answered(m, world, JsonValue.obj("state", "done", "report", JsonValue.obj("made", JsonValue.arr("img-mcp1"), "failed", JsonValue.arr(), "image", "img-mcp1")));
        check(!made.truthy("isError") && made.get("content").get(0).str("text").contains("img-mcp1"), made);
        JsonValue failed = answered(m, world, JsonValue.obj("state", "failed", "report", JsonValue.obj("made", JsonValue.arr(), "failed", JsonValue.arr("no WebGL here"))));
        check(failed.truthy("isError") && failed.get("content").get(0).str("text").contains("no WebGL here"), failed);
        check(m.tool("wait_for_page_jobs", JsonValue.obj()).get("content").get(0).str("text").contains("img-mcp1"), "the session's jobs are listed");
        check(Api.get("/api/autopilot/jobs").get("jobs").isEmpty(), "nothing is left waiting");
        Api.Other gone = Api.callOn(TestEnvironment.PORT, "POST", "/api/autopilot/chats/mcp-nope/jobs/pj-1", Map.of("state", "taken"));
        check(gone.status() == 404, "no such session", gone.status(), gone.text());
    }

    /**
     * (2027-01-01, the owner: "Offer Auto-pilot's existing build tools over MCP ... A build answers at once with a job. wait_for_page_jobs and build_status
     * give the result ... Keep Auto-pilot's checks ... Test with no studio page open") Off until the group is ticked and Permissions allow it; a build
     * answers at once, says when no hidden page can open, and this test, as the page, finishes it.
     */
    private static void building(Mcp m) {
        List<String> tools = List.of("build_video", "render_scene", "cancel_build", "picture_queues", "make_all_voices", "voices_plan", "voices_progress");
        check(m.tools().stream().noneMatch(tools::contains), "not offered until ticked", m.tools());
        List<String> before = Api.get(ROUTE).get("settings").get("groups").map(JsonValue::str);
        JsonValue hidden = Api.get("/api/autopilot").get("settings").opt("hidden_page");
        JsonValue rid = null;
        try {
            java.util.List<String> g = new java.util.ArrayList<>(before);
            g.add("building");
            Api.ok(ROUTE, Map.of("groups", g));
            check(m.tools().stream().noneMatch(tools::contains), "ticked, but Building videos is still Ask me in Permissions", m.tools());
            Api.ok("/api/autopilot/settings", Map.of("permissions", Map.of("building", "allowed"), "hidden_page", false));
            List<String> names = m.tools();
            check(names.containsAll(tools) && names.containsAll(List.of("check_built_video", "build_status", "wait_for_page_jobs")), names);
            rid = Api.newReel("cinematic-nature", "TEST built over MCP", List.of("A quiet sunrise."));
            long t = System.currentTimeMillis();
            JsonValue b = m.tool("build_video", JsonValue.obj("video_id", rid.str("id"), "anyway", true));
            String said = b.get("content").get(0).str("text");
            check(!b.truthy("isError") && System.currentTimeMillis() - t < 10_000 && said.startsWith("Job pj-") && said.contains("wait_for_page_jobs") && said.contains("hidden page is switched off"), "answers at once, and says no page will open", b);
            JsonValue jobs = Api.get("/api/autopilot/jobs").get("jobs");
            check(jobs.size() == 1 && jobs.get(0).str("kind").equals("build") && jobs.get(0).str("video").equals(rid.str("id")) && jobs.get(0).str("chat").startsWith("mcp-"), jobs);
            String path = "/api/autopilot/chats/" + jobs.get(0).str("chat") + "/jobs/" + jobs.get(0).str("id");
            Api.ok(path, JsonValue.obj("state", "taken"));
            Api.ok(path, JsonValue.obj("state", "done", "report", JsonValue.obj("made", JsonValue.arr("c1"), "failed", JsonValue.arr(), "built", true)));
            String waited = m.tool("wait_for_page_jobs", JsonValue.obj()).get("content").get(0).str("text");
            check(waited.contains(jobs.get(0).str("id")) || waited.contains("c1") || waited.toLowerCase().contains("done"), "the build is reported", waited);
            check(!m.tool("build_status", JsonValue.obj("video_id", rid.str("id"))).truthy("isError"), "build_status answers over MCP");
        } finally {
            if (rid != null) Api.callOn(TestEnvironment.PORT, "DELETE", "/api/reels/" + rid.str("id"), null);
            Api.ok("/api/autopilot/settings", Map.of("permissions", Map.of("building", "ask"), "hidden_page", !hidden.isFalse()));
            Api.ok(ROUTE, Map.of("groups", before));
        }
    }

    /** Calls make_3d_world while this test, as a studio page, takes its job and reports. */
    private static JsonValue answered(Mcp m, JsonValue world, JsonValue report) {
        java.util.concurrent.CompletableFuture<JsonValue> call = java.util.concurrent.CompletableFuture.supplyAsync(() -> m.tool("make_3d_world", world));
        JsonValue job = null;
        for (int i = 0; i < 100 && job == null; i++) {
            JsonValue jobs = Api.get("/api/autopilot/jobs").get("jobs");
            if (jobs.isEmpty()) try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
            else job = jobs.get(0);
        }
        check(job != null && job.str("kind").equals("world3d") && job.str("chat").startsWith("mcp-"), "it waits for a page", job, call.isDone() ? call.join() : "still waiting");
        String path = "/api/autopilot/chats/" + job.str("chat") + "/jobs/" + job.str("id");
        Api.ok(path, JsonValue.obj("state", "taken"));
        Api.ok(path, report);
        return call.join();
    }

    /** The stdio bridge, as Claude Desktop runs it: initialize and tools/list on its stdin, answers on its stdout. */
    private static void bridge(int port) {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        ProcessBuilder pb = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), "pixelstudios.addons.autopilot.mcp.bridge.McpStdioBridge", "--port", String.valueOf(port));
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        Process p = null;
        try {
            p = pb.start();
            Writer in = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
            BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            in.write(init() + "\n" + JsonValue.obj("jsonrpc", "2.0", "method", "notifications/initialized") + "\n"
                    + JsonValue.obj("jsonrpc", "2.0", "id", 2, "method", "tools/list") + "\n");
            in.flush();
            JsonValue a = JsonValue.parse(out.readLine()), b = JsonValue.parse(out.readLine());
            check(a.get("result").get("serverInfo").str("name").equals("pixel-studios"), a);
            check(b.num("id") == 2 && b.get("result").get("tools").size() > 20, b.toString().length());
            in.close();
            check(p.waitFor(10, TimeUnit.SECONDS), "the bridge ends with its stdin");
        } catch (Exception e) {
            throw new AssertionError("the stdio bridge: " + e, e);
        } finally {
            if (p != null) p.destroyForcibly();
        }
    }

    /** The panel's short log: each call, its tool and whether it worked, never its arguments. */
    private static void calls() {
        JsonValue calls = Api.get(ROUTE).get("calls");
        check(calls.any(c -> c.str("tool").equals("studio_overview") && c.truthy("ok")) && calls.any(c -> c.str("tool").equals("save_draft")), calls);
        check(calls.list().stream().noneMatch(c -> c.has("arguments") || c.toString().contains("A line for the first scene")), "no arguments kept");
        Api.ok(ROUTE + "/log/clear");
        check(Api.get(ROUTE).get("calls").isEmpty(), "cleared");
    }

    private static String host(int port) { return "127.0.0.1:" + port; }

    private static JsonValue init() {
        return JsonValue.obj("jsonrpc", "2.0", "id", 1, "method", "initialize", "params",
                JsonValue.obj("protocolVersion", "2025-06-18", "capabilities", JsonValue.obj(), "clientInfo", JsonValue.obj("name", "test client", "version", "1")));
    }

    private record Res(int status, String text, String session) {
        JsonValue json() { return JsonValue.parse(text); }
    }

    /** A tiny MCP client over Streamable HTTP (JSON answers only, as this server gives). */
    private static final class Mcp {
        final int port;
        String session;
        int next = 100;

        Mcp(int port) { this.port = port; }

        Res post(JsonValue body, String host, String origin, String session) { return send("POST", body.toString(), host, origin, session, null); }

        Res call(JsonValue body) { return post(body, host(port), null, session); }

        JsonValue rpc(String method, JsonValue params) {
            Res r = call(JsonValue.obj("jsonrpc", "2.0", "id", next++, "method", method, "params", params));
            check(r.status() == 200, method, r);
            return r.json();
        }

        List<String> tools() { return rpc("tools/list", JsonValue.obj()).get("result").get("tools").list().stream().map(t -> t.str("name")).toList(); }

        JsonValue tool(String name, JsonValue args) {
            JsonValue r = rpc("tools/call", JsonValue.obj("name", name, "arguments", args));
            check(r.has("result"), name, r);
            return r.get("result");
        }

        Res send(String method, String body, String host, String origin, String session, String type) { return send(method, body, host, origin, session, type, null); }

        /** One request; status 0 when nothing answers. */
        Res send(String method, String body, String host, String origin, String session, String type, String version) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp")).timeout(Duration.ofSeconds(60))
                    .header("Host", host).header("Accept", "application/json, text/event-stream")
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            if (body != null) b.header("Content-Type", type != null ? type : "application/json");
            if (origin != null) b.header("Origin", origin);
            if (session != null) b.header("Mcp-Session-Id", session);
            if (version != null) b.header("MCP-Protocol-Version", version);
            try {
                HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
                return new Res(r.statusCode(), r.body(), r.headers().firstValue("Mcp-Session-Id").orElse(null));
            } catch (java.net.ConnectException e) {
                return new Res(0, "", null);
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                return new Res(0, String.valueOf(e), null);
            }
        }
    }
}
