package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.outline;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: inbox. */
final class InboxTests {
    private InboxTests() {}

    /** Script inbox: agents hand in scripts (file or API); the owner edits, makes a video or sets it aside. */
    static void inbox(Ctx ctx) throws IOException {
        Path inbox = ctx.data.resolve("work/agent-scripts");
        Files.createDirectories(inbox);
        // an agent writes a file directly
        Text.write(inbox.resolve("leopard.json"), J.obj(
                "title", "Snow leopards can't roar", "project", "cinematic-nature", "script", "Hook: no roar.",
                "prompts", J.arr("leopard on a ridge", "  ", "close-up of its eyes"), "caption", "No roar! #wildlife",
                "youtube_title", "Why snow leopards can't roar", "youtube_tags", J.arr("snow leopard", "facts"),
                "notes", "Source: snowleopard.org", "by", "Test agent", "evil", "<script>").toString());
        Text.write(inbox.resolve("broken.json"), "{not json");
        // nothing watches the folder (2026-12-03, owner): the page's Refresh button looks, and the count follows it
        J rev = outline().get("rev");
        Api.sleep(4.5);
        eq(outline().get("rev"), rev, "the inbox folder is still being watched");
        J d = ok("/api/agent-scripts/refresh", J.obj());
        check(d.get("scripts").size() == 2 && outline().get("config").get("agent_scripts").is(2) && !outline().get("rev").is(rev), d);
        d = Api.get("/api/agent-scripts");
        J scripts = d.get("scripts");
        J a = scripts.find(x -> x.get("name").is("leopard.json"));
        J broken = scripts.find(x -> x.get("name").is("broken.json"));
        check(a.truthy("ok") && a.get("prompts").is(List.of("leopard on a ridge", "close-up of its eyes")) && a.get("youtube_tags").is("snow leopard, facts"), a);
        check(!a.has("evil") && a.get("by").is("Test agent"), a);
        check(broken.get("ok").isFalse() && broken.str("error").contains("JSON"), broken);
        // an agent hands one in through the API; an unknown project is kept for the owner to fix
        J b = ok("/api/agent-scripts", J.obj("title", "Octopus hearts", "project", "no-such", "prompts", J.arr("octopus swimming")));
        check(b.str("name").startsWith("octopus-hearts-") && b.get("project").is("") && b.get("project_unknown").is("no-such"), b);
        eq(Vid.post("/api/agent-scripts", J.obj("notes", "only notes")), 400);
        // the owner's changes stay in the file
        J e = ok("/api/agent-scripts/" + b.str("name"), J.obj("title", "Octopus: three hearts", "project", "cinematic-nature", "prompts", J.arr("one", "two")));
        check(e.get("title").is("Octopus: three hearts") && e.get("project").is("cinematic-nature") && e.get("prompts").is(List.of("one", "two")), e);
        // create: a video in the project, script and clips from the (edited) script, file moved to done/
        eq(Vid.post("/api/agent-scripts/leopard.json/create", J.obj("project_id", "nope")), 400);
        J v = ok("/api/agent-scripts/leopard.json/create", J.obj("project_id", "cinematic-nature", "title", "Snow leopards: no roar", "stage", "script"));
        J full = Api.get("/api/reels/" + v.str("id"));
        check(full.get("title").is("Snow leopards: no roar") && full.get("script").is("Hook: no roar.") && full.get("stage").is("script"), full);
        eq(full.get("clips").strs("prompt"), List.of("leopard on a ridge", "close-up of its eyes"));
        J done = Text.json(inbox.resolve("done/leopard.json"));
        check(done.get("video").is(v.get("id")) && !Files.exists(inbox.resolve("leopard.json")), done);
        eq(Vid.post("/api/agent-scripts/leopard.json/create", J.obj("project_id", "cinematic-nature")), 404);
        J m = ok("/api/agent-scripts/" + b.str("name") + "/create", J.obj("stage", "making"));
        check(m.get("stage").is("making") && m.get("clips").size() == 2, m);
        // set aside: moved, not deleted
        Api.delete("/api/agent-scripts/broken.json");
        check(Files.exists(inbox.resolve("discarded/broken.json")) && Api.get("/api/agent-scripts").get("scripts").is(List.of()));
        eq(Http.call("GET", "/api/agent-scripts/..%2Fsettings.json").status(), 404);
        for (J x : List.of(v, m)) Api.delete("/api/reels/" + x.str("id"));
    }
}
