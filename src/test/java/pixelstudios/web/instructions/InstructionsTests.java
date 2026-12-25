package pixelstudios.web.instructions;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: instructions, guides. */
final class InstructionsTests {
    private InstructionsTests() {}

    private static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /** Concepts → User's instructions: cards the owner turns on and off; the ones that are on are in one Markdown file. */
    static void instructions(TestContext ctx) {
        for (JsonValue bad : List.of(JsonValue.obj("title", "", "text", "x"), JsonValue.obj("title", "x", "text", ""), JsonValue.obj("title", "x", "text", "y", "group", "x".repeat(41)),
                JsonValue.obj("title", "x".repeat(101), "text", "y")))
            eq(post("/api/instructions", bad), 400, bad);
        JsonValue a = ok("/api/instructions", JsonValue.obj("title", "Hinglish narration", "text", "Write narration in Hinglish.", "group", "Language & voice"));
        JsonValue b = ok("/api/instructions", JsonValue.obj("title", "No paid APIs", "text", "Use free tools only.", "group", "Tools & models", "enabled", false, "by", "Claude"));
        check(a.get("enabled").isTrue() && a.str("id").startsWith("ui-") && b.get("enabled").isFalse() && b.str("by").equals("Claude"), a, b);
        Path file = ctx.data.resolve("work/user-instructions.md");
        String md = Text.read(file);
        check(md.contains("Hinglish narration") && !md.contains("No paid APIs") && md.contains("## Language & voice"), md);
        ok("/api/instructions/" + b.str("id"), JsonValue.obj("enabled", true));
        JsonValue g = testsupport.helpers.Api.get("/api/instructions");
        check(g.str("enabled_text").contains("No paid APIs") && g.str("file").equals("work/user-instructions.md") && g.get("instructions").size() == 2, g);
        eq(state().get("instructions").strs("group"), List.of("Language & voice", "Tools & models"));   // by topic
        ok("/api/instructions/" + a.str("id"), JsonValue.obj("enabled", false));
        check(!Text.read(file).contains("Hinglish narration"));
        eq(post("/api/instructions/ui-nope", JsonValue.obj("enabled", true)), 404);
        // topics of your own (folders for cards): added, used, renamed (cards follow), removed (cards move to Other)
        check(post("/api/instructions/topics", JsonValue.obj("name", "")) == 400 && post("/api/instructions/topics", JsonValue.obj("name", "Other")) == 400);
        ok("/api/instructions/topics", JsonValue.obj("name", "Mythology"));
        eq(state().get("instruction_topics").get(-1), "Mythology");
        ok("/api/instructions/" + a.str("id"), JsonValue.obj("group", "Mythology", "enabled", true));
        ok("/api/instructions/topics/rename", JsonValue.obj("from", "Mythology", "to", "Myths"));
        check(state().get("instructions").byId(a.str("id")).str("group").equals("Myths") && Text.read(file).contains("## Myths"));
        eq(post("/api/instructions/topics/rename", JsonValue.obj("from", "Other", "to", "X")), 400);   // built-in topics stay
        ok("/api/instructions/topics/remove", JsonValue.obj("name", "Myths"));
        check(state().get("instructions").byId(a.str("id")).str("group").equals("Other") && !state().get("instruction_topics").contains("Myths"));
        ok("/api/instructions/" + a.str("id"), JsonValue.obj("enabled", false));
        for (JsonValue x : List.of(a, b)) testsupport.helpers.Api.delete("/api/instructions/" + x.str("id"));
        check(Text.read(file).contains("(None are on right now.)") && !state().get("instructions").truthy());
        nestedFolders();
    }

    /** project folders inside folders: a folder is written Parent/Child; its parents are kept too */
    private static void nestedFolders() {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Nested", "topic", "t", "site", "kling"));
        String pid = p.str("id");
        JsonValue lay = JsonValue.obj("folders", JsonValue.arr("Space/Rockets"), "items", JsonValue.arr(JsonValue.obj("id", pid, "folder", "Space/Rockets")));
        JsonValue d = ok("/api/projects/layout", lay);
        check(d.get("folders").contains("Space") && d.get("folders").contains("Space/Rockets")
                && state().get("projects").byId(pid).str("folder").equals("Space/Rockets"), d);
        for (JsonValue bad : List.of(JsonValue.arr("Space//Rockets"), JsonValue.arr("x".repeat(61) + "/a"), JsonValue.arr("/Space")))
            eq(post("/api/projects/layout", JsonValue.obj("folders", bad, "items", JsonValue.arr())), 400, bad);
        ok("/api/projects/layout", JsonValue.obj("folders", JsonValue.arr(), "items", JsonValue.arr(JsonValue.obj("id", pid, "folder", ""))));
        testsupport.helpers.Api.delete("/api/projects/" + pid);
    }

    /**
     * 2026-12-01: User's instructions → Guides: how-to knowledge for every project (title, topic, when to read it, the
     * text). Listed with "read it when" in user-instructions.md; full texts in guides.md; deleted ones go to the bin.
     */
    static void guides(TestContext ctx) {
        JsonValue g = ok("/api/guides", JsonValue.obj("title", "TEST guide joints", "group", "Characters & rigs", "when", "drawing a character whose arms bend", "text", "1. Joints.\n2. Pivots."));
        String gid = g.str("id");
        check(gid.startsWith("gd-") && g.str("when").equals("drawing a character whose arms bend"), g);
        check(state().get("guides").any(x -> x.str("id").equals(gid)) && state().get("guide_topics").contains("Characters & rigs"));
        for (JsonValue bad : List.of(JsonValue.obj("title", "", "text", "x"), JsonValue.obj("title", "x", "text", ""), JsonValue.obj("title", "x", "text", "y", "when", "z".repeat(301))))
            eq(post("/api/guides", bad), 400, bad);
        Path work;
        try (Stream<Path> walk = Files.walk(ctx.data)) {
            work = walk.filter(p -> p.getFileName().toString().equals("guides.md") && !p.toString().replace('\\', '/').contains("/versions/"))
                    .findFirst().orElseThrow(() -> new AssertionError("no guides.md")).getParent();
        } catch (IOException e) {
            throw new AssertionError(e.toString());
        }
        check(Text.read(work.resolve("guides.md")).contains("TEST guide joints") && Text.read(work.resolve("guides.md")).contains("2. Pivots."));
        String ui = Text.read(work.resolve("user-instructions.md"));
        check(ui.contains("## Guides") && ui.contains("**TEST guide joints** (" + gid + "): read it when drawing a character whose arms bend") && !ui.contains("2. Pivots."),
                ui.substring(Math.max(0, ui.length() - 400)));
        ok("/api/guides/" + gid, JsonValue.obj("when", "bending arms"));
        check(Text.read(work.resolve("user-instructions.md")).contains("read it when bending arms"));
        testsupport.helpers.Api.delete("/api/guides/" + gid);
        check(!state().get("guides").any(x -> x.str("id").equals(gid)) && !Text.read(work.resolve("guides.md")).contains("TEST guide joints"));
    }
}
