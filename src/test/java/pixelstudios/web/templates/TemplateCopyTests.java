package pixelstudios.web.templates;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.ok;
import java.util.List;
import testsupport.helpers.J;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** Copying a template. Test group: template_copy. */
final class TemplateCopyTests {
    private TemplateCopyTests() {}

    /**
     * Code review 2026-12-08 #27: copying a template through the API (POST /templates {from}) keeps the parts the body
     * leaves out (its instructions, motion on top, …), as ⧉ Duplicate does.
     */
    static void templateCopy(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST templateCopy (delete me)", "from", "story-card", "instructions_own", "Slow and calm.", "bg_motion", J.arr("rain")));
        J c = null;
        try {
            c = ok("/api/templates", J.obj("name", "TEST rv27 copy (delete me)", "from", t.str("id")));
            check(c.opt("instructions_own").is("Slow and calm.") && c.opt("bg_motion").is(List.of("rain")), c);
            J c2 = ok("/api/templates", J.obj("name", "TEST rv27 copy 2 (delete me)", "from", t.str("id"), "bg_motion", J.arr()));
            check(!c2.truthy("bg_motion") && c2.opt("instructions_own").is("Slow and calm."), c2);   // what the body sends wins
            Api.delete("/api/templates/" + c2.str("id"));
        } finally {
            if (c != null) Api.delete("/api/templates/" + c.str("id"));
            Api.delete("/api/templates/" + t.str("id"));
        }
    }
}
