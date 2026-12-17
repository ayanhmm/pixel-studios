package pixelstudios.web.templates;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Copying a template. Test group: template_copy. */
final class TemplateCopyTests {
    private TemplateCopyTests() {}

    /**
     * Code review 2026-12-08 #27: copying a template through the API (POST /templates {from}) keeps the parts the body
     * leaves out (its instructions, motion on top, …), as ⧉ Duplicate does.
     */
    static void templateCopy(TestContext ctx) {
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST templateCopy (delete me)", "from", "story-card", "instructions_own", "Slow and calm.", "bg_motion", JsonValue.arr("rain")));
        JsonValue c = null;
        try {
            c = ok("/api/templates", JsonValue.obj("name", "TEST rv27 copy (delete me)", "from", t.str("id")));
            check(c.opt("instructions_own").is("Slow and calm.") && c.opt("bg_motion").is(List.of("rain")), c);
            JsonValue c2 = ok("/api/templates", JsonValue.obj("name", "TEST rv27 copy 2 (delete me)", "from", t.str("id"), "bg_motion", JsonValue.arr()));
            check(!c2.truthy("bg_motion") && c2.opt("instructions_own").is("Slow and calm."), c2);   // what the body sends wins
            Api.delete("/api/templates/" + c2.str("id"));
        } finally {
            if (c != null) Api.delete("/api/templates/" + c.str("id"));
            Api.delete("/api/templates/" + t.str("id"));
        }
    }
}
