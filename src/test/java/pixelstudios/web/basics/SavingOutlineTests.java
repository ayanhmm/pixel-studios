package pixelstudios.web.basics;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.outline;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: saving, outline. */
final class SavingOutlineTests {
    private SavingOutlineTests() {}

    private static final Map<String, String> DEFER = Map.of("X-Defer", "1");

    /** Page edits wait for Save, autosave or the next real action; everything else writes at once. */
    static void saving(TestContext ctx) {
        ok("/api/settings", JsonValue.obj("autosave", 0));
        JsonValue r = newReel("cinematic-nature", "Save test", List.of("a", "b"));
        String rid = r.str("id");
        Path folder = ctx.data.resolve("work/reels/" + r.str("folder"));
        Supplier<String> titleOnDisk = () -> Text.json(folder.resolve("reel.json")).str("title");
        Path versions = ctx.data.resolve("versions/work/reels/" + r.str("folder") + "/reel.json");
        IntSupplier nver = () -> Files.exists(versions) ? versions.toFile().list().length : 0;
        int before = nver.getAsInt();
        // an edit sent the way the page sends it changes the model, not the file
        Http.Res d0 = Http.call("POST", "/api/reels/" + rid, JsonValue.obj("title", "Waiting"), DEFER);
        check(d0.status() == 200 && reel(rid).str("title").equals("Waiting") && titleOnDisk.get().equals("Save test"), d0);
        Http.call("POST", "/api/reels/" + rid, JsonValue.obj("title", "Waiting 2"), DEFER);
        check(outline().get("config").num("unsaved") == 1 && titleOnDisk.get().equals("Save test"));
        // Save writes it once, keeping one earlier version
        JsonValue d = ok("/api/save");
        check(d.num("saved") == 1 && d.get("saved_at").truthy() && titleOnDisk.get().equals("Waiting 2") && nver.getAsInt() == before + 1, d);
        check(outline().get("config").num("unsaved") == 0 && ok("/api/save").num("saved") == 0);
        // a real action (adding a clip without the header) saves everything that was waiting first
        Http.call("POST", "/api/reels/" + rid, JsonValue.obj("script", "Hook: waiting"), DEFER);
        String kept = Text.read(folder.resolve("script.md"));   // (2026-12-31) the script lists its scenes, so it isn't empty
        check(!kept.contains("Hook: waiting"), kept);
        String c = r.get("clips").get(0).str("id");
        Http.call("POST", "/api/reels/" + rid + "/clips/" + c, JsonValue.obj("prompt", "changed idea"), DEFER);
        ok("/api/reels/" + rid + "/clips", JsonValue.obj("prompt", "c"));
        check(Text.read(folder.resolve("script.md")).contains("Hook: waiting"), Text.read(folder.resolve("script.md")));
        eq(Text.json(folder.resolve("clips/" + c + ".json")).str("prompt"), "changed idea");
        // a waiting edit never brings back a deleted video
        JsonValue gone = newReel("cinematic-nature", "Delete me");
        Http.call("POST", "/api/reels/" + gone.str("id"), JsonValue.obj("title", "Edited then deleted"), DEFER);
        testsupport.helpers.Api.delete("/api/reels/" + gone.str("id"));
        ok("/api/save");
        check(!Files.exists(ctx.data.resolve("work/reels/" + gone.str("folder"))));
        // autosave: after the set number of seconds
        eq(ok("/api/settings", JsonValue.obj("autosave", 1)).num("autosave"), 1);
        Http.call("POST", "/api/reels/" + rid, JsonValue.obj("title", "Autosaved"), DEFER);
        waitFor(() -> titleOnDisk.get().equals("Autosaved"), "autosave", 8);
        eq(ok("/api/settings", JsonValue.obj("autosave", 99999)).num("autosave"), 3600);
        ok("/api/settings", JsonValue.obj("autosave", 60));
        // private files and calls without the header are never held back
        ok("/api/reels/" + rid, JsonValue.obj("title", "At once"));
        eq(titleOnDisk.get(), "At once");
        testsupport.helpers.Api.delete("/api/reels/" + rid);
    }

    /** GET /api/outline: light lists, "nothing changed" answers, only changed videos, details per item. */
    static void outlineGroup(TestContext ctx) {
        JsonValue a = newReel("cinematic-nature", "Outline A", List.of("first idea", "second idea"), JsonValue.obj("script", "A long script ".repeat(50)));
        JsonValue b = newReel("cinematic-nature", "Outline B");
        String aid = a.str("id"), bid = b.str("id");
        JsonValue o = outline();
        check(o.get("full").isTrue() && o.get("rev").truthy() && o.get("reel_ids").contains(aid) && o.get("reel_ids").contains(bid), o);
        JsonValue la = o.get("reels").byId(aid);
        check(la.get("light").isTrue() && !la.has("script") && la.get("has_script").isTrue(), la);
        check(la.get("clips").all(c -> c.keys().equals(Set.of("id", "status"))) && la.get("clips").size() == 2, la);
        // nothing changed
        JsonValue again = outline(o.get("rev"));
        eq(again, JsonValue.obj("same", true, "rev", o.get("rev")));
        // one video changed: only that one comes back, the id list still has all
        ok("/api/reels/" + aid, JsonValue.obj("title", "Outline A2"));
        JsonValue d = outline(o.get("rev"));
        check(d.get("full").isFalse() && d.get("reels").strs("id").equals(List.of(aid)) && d.get("reels").get(0).str("title").equals("Outline A2"), d);
        check(d.get("reel_ids").contains(bid) && d.dbl("rev") > o.dbl("rev"), d);
        // a project change can change every video's publish state: everything again
        ok("/api/projects", JsonValue.obj("id", "cinematic-nature", "topic", "Nature, changed"));
        check(outline(d.get("rev")).get("full").isTrue());
        // a page from an earlier run (unknown rev) gets everything
        check(outline(1).get("full").isTrue());
        // a video in full
        JsonValue fa = testsupport.helpers.Api.get("/api/reels/" + aid);
        check(fa.str("script").startsWith("Scene 1\nVisual: first idea") && fa.str("script").contains("# Notes\nA long script") && fa.get("clips").get(0).str("prompt").equals("first idea") && fa.get("clips").get(0).has("full_prompt"), fa);
        for (String pl : fa.get("publish").keys())
            for (JsonValue rec : fa.get("publish").get(pl).values())
                check(rec.has("details") && (!pl.equals("youtube") || rec.get("details").has("title")), rec);
        eq(Http.call("GET", "/api/reels/nope").status(), 404);
        // (2026-12-28) GET /api/state stays whole by default; ?light=1 has each video as the outline has it, and only
        // the parts a list doesn't show are left out: everything else is the same as in full
        JsonValue whole = testsupport.helpers.Api.get("/api/state"), light = testsupport.helpers.Api.get("/api/state?light=1"), lr = light.get("reels").byId(aid), wr = whole.get("reels").byId(aid);
        check(!whole.has("light") && wr.get("clips").get(0).has("full_prompt") && wr.str("script").startsWith("Scene 1"), wr);
        check(light.get("light").isTrue() && lr.get("light").isTrue() && !lr.has("script") && lr.get("clips").all(c -> c.keys().equals(Set.of("id", "status"))), lr);
        check(light.keys().containsAll(whole.keys()) && light.get("images").is(whole.get("images")) && light.get("audio").is(whole.get("audio")) && light.get("movements").is(whole.get("movements")), "the other lists are whole");
        eq(light.get("reels").strs("id"), whole.get("reels").strs("id"));
        for (String k : wr.keys())
            if (!List.of("clips", "script", "script_scenes", "publish").contains(k)) check(lr.get(k).is(wr.get(k)), k, lr.get(k), wr.get(k));
        check(lr.get("clips").strs("id").equals(wr.get("clips").strs("id")) && lr.get("clips").strs("status").equals(wr.get("clips").strs("status")), lr.get("clips"));
        check(outline().get("reels").byId(aid).is(lr), "the same as the outline's");
        // ideas: short plain preview in the list, full notes per idea, search over the full notes
        String longText = "Start of the note. " + "filler words ".repeat(40) + "the hidden-word at the end";
        JsonValue i = ok("/api/ideas", JsonValue.obj("title", "Long note", "text", longText));
        JsonValue f = ok("/api/ideas", JsonValue.obj("title", "Formatted", "html", "<b>bold</b> idea"));
        String iid = i.str("id"), fid = f.str("id");
        JsonValue li = outline().get("ideas").byId(iid);
        check(li.str("text").length() == 280 && li.get("more").isTrue() && !li.has("html"), li);
        JsonValue lf = outline().get("ideas").byId(fid);
        check(lf.get("more").isTrue() && lf.str("text").equals("bold idea"), lf);
        eq(testsupport.helpers.Api.get("/api/ideas/" + iid).str("text"), longText);
        check(testsupport.helpers.Api.get("/api/ideas/" + fid).str("html").startsWith("<b>"));
        eq(testsupport.helpers.Api.get("/api/ideas?q=HIDDEN-WORD").get("ids"), List.of(iid));
        // a deleted video drops out of reel_ids
        JsonValue rev = outline().get("rev");
        testsupport.helpers.Api.delete("/api/reels/" + bid);
        check(!outline(rev).get("reel_ids").contains(bid));
        testsupport.helpers.Api.delete("/api/reels/" + aid);
        for (String x : List.of(iid, fid)) testsupport.helpers.Api.delete("/api/ideas/" + x);
    }
}
