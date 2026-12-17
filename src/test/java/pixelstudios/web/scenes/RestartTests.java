package pixelstudios.web.scenes;

import pixelstudios.web.catalog.SecondStudio;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups that start a studio of their own, change its files and start it again: damaged_scene, faces_migrate. */
final class RestartTests {
    private RestartTests() {}

    /** The first file of this name that isn't an earlier version. */
    private static Path current(SecondStudio s, String name, java.util.function.Predicate<Path> p) {
        return s.filesNamed(name).stream().filter(x -> Files.isRegularFile(x) && !s.inVersions(x) && p.test(x)).findFirst()
                .orElseThrow(() -> new AssertionError("no " + name + " under " + s.data));
    }

    /**
     * Code review 2026-12-02, fix 15: a scene file that can't be read comes back from its latest saved version; with no
     * version that reads, its id stays in the video's order, so a later save doesn't drop it.
     */
    static void damagedScene(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "damaged", "second server");
        JsonValue made = JsonValue.obj();
        s.run(() -> {
            Api.Other r = s.call("POST", "/api/reels", JsonValue.obj("project_id", "anime-shorts", "title", "TEST damaged",
                    "prompts", JsonValue.arr(JsonValue.obj("visual", "a"), JsonValue.obj("visual", "b"), JsonValue.obj("visual", "c"))));
            check(r.status() == 200, r);
            made.put("rid", r.json().str("id")).put("ids", r.json().get("clips").strs("id"));
            for (String word : List.of("first words", "second words")) {   // two saves: the file's earlier copy goes to versions/
                Api.Other d = s.call("POST", "/api/reels/" + made.str("rid") + "/clips/" + made.get("ids").get(1).str(), JsonValue.obj("narration", word));
                check(d.status() == 200, d);
            }
            s.call("POST", "/api/save", JsonValue.obj());
        });
        List<String> ids = made.get("ids").strs();
        String rid = made.str("rid");
        java.util.function.Function<String, Path> clipFile = cid -> current(s, cid + ".json", p -> p.getParent().getFileName().toString().equals("clips"));
        Text.write(clipFile.apply(ids.get(1)), "{ broken");   // scene 2: damaged, a version reads
        Text.write(clipFile.apply(ids.get(2)), "{ broken");   // scene 3: damaged, no version
        deleteVersions(s.data, ids.get(2) + ".json");
        s.run(() -> {
            JsonValue r = s.call("GET", "/api/reels/" + rid).json();
            List<String> now = r.get("clips").strs("id");
            eq(now, ids.subList(0, 2), now);   // scene 2 back from its version; scene 3 can't be shown
            eq(r.get("clips").get(1).get("narration"), "first words", r.get("clips").get(1).opt("narration"));
            Api.Other d = s.call("POST", "/api/reels/" + rid, JsonValue.obj("title", "TEST damaged, saved again"));
            check(d.status() == 200, d);
            s.call("POST", "/api/save", JsonValue.obj());
        });
        JsonValue order = Text.json(current(s, "reel.json", p -> p.toString().contains(rid.substring(2)))).get("clip_order");
        check(order.contains(ids.get(2)), order);   // still in the video, for when its file is fixed
    }

    /** Delete data's versions/…/clips/(scene file)/* — every saved version of that scene. */
    private static void deleteVersions(Path data, String sceneFile) {
        try (Stream<Path> s = Files.walk(data)) {
            for (Path p : s.toList()) {
                Path rel = data.relativize(p);
                int n = rel.getNameCount();
                if (n < 4 || !rel.getName(n - 2).toString().equals(sceneFile) || !rel.getName(n - 3).toString().equals("clips")) continue;
                for (int i = 0; i < n - 3; i++)
                    if (rel.getName(i).toString().equals("versions")) {
                        Files.delete(p);
                        break;
                    }
            }
        } catch (IOException e) {
            throw new AssertionError("could not delete the versions of " + sceneFile + ": " + e);
        }
    }

    /**
     * 2026-12-03: the old rule (the second character mirrored unless the layout is Custom; flip = the other way) is
     * written out once on start, so no scene turns: a scene with two characters and no cast entry gets its layer's
     * faces; an own cast's flip becomes faces (or nothing, when it cancelled the turn); a template's cast too.
     */
    static void facesMigrate(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "faces", "faces server");
        JsonValue made = JsonValue.obj();
        s.run(() -> {
            JsonValue pr = s.ok("POST", "/api/projects", JsonValue.obj("name", "Faces", "topic", "t", "site", "kling", "format", "vertical", "template", "two-characters"));
            JsonValue r = s.ok("POST", "/api/reels", JsonValue.obj("project_id", pr.str("id"), "title", "Faces v", "prompts", JsonValue.arr(JsonValue.obj("visual", "a"), JsonValue.obj("visual", "b"), JsonValue.obj("visual", "c"))));
            String rid = r.str("id");
            JsonValue a = s.ok("POST", "/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "A", "notes", ""));
            JsonValue b = s.ok("POST", "/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "B", "notes", ""));
            for (JsonValue cl : r.get("clips"))
                s.ok("POST", "/api/reels/" + rid + "/clips/" + cl.str("id"), JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr(a.str("id"), b.str("id")))));
            JsonValue t = s.ok("POST", "/api/templates", JsonValue.obj("name", "Faces tpl", "from", "two-characters", "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 20), JsonValue.obj("x", 80)))));
            made.put("rid", rid).put("clips", r.get("clips").strs("id")).put("tpl", t.str("id"));
        });
        Path done = s.data.resolve("work/migrations/faces-2026-12-03.done");
        try {
            Files.delete(done);   // as a studio from before 2026-12-03 (its first start converts)
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + done + ": " + e);
        }
        Path tf = current(s, made.str("tpl") + ".json", p -> true);
        JsonValue tj = Text.json(tf);
        tj.get("cast").get("characters").get(1).remove("faces");   // an old template: no faces yet
        Text.write(tf, tj.toString());
        // as before 2026-12-03: scene 2 has its own cast that flipped the second one (cancelling the turn); scene 3 flips the first
        flip(s, made.get("clips").get(1).str(), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj(), JsonValue.obj("flip", true))));
        flip(s, made.get("clips").get(2).str(), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("flip", true), JsonValue.obj())));
        s.run(() -> {
            JsonValue clips = s.call("GET", "/api/reels/" + made.str("rid")).json().get("clips");
            check(clips.size() == 3, clips);
            JsonValue c1 = clips.get(0), c2 = clips.get(1), c3 = clips.get(2);
            eq(c1.get("images").get("layers").get("characters.1").get("faces"), "left", c1.get("images"));   // turned by the old rule: written out
            check(c2.get("cast").get("characters").get(1).is(JsonValue.obj()) && !c2.get("images").opt("layers").opt("characters.1").has("faces"),
                    c2.opt("cast"), c2.get("images"));   // its flip cancelled the turn: as drawn
            JsonValue cast = c3.get("cast").get("characters");
            check(cast.get(0).is(JsonValue.obj("faces", "left")) && cast.get(1).is(JsonValue.obj("faces", "left")), c3.opt("cast"));   // first flipped: left; second turned by the rule: left
            JsonValue tp = s.call("GET", "/api/state").json().get("templates").get("templates").byId(made.str("tpl"));
            eq(tp.get("cast").get("characters").get(1).opt("faces"), "left", tp.get("cast"));   // the template's second one too
            check(Files.exists(done));
        });
    }

    private static void flip(SecondStudio s, String clip, JsonValue cast) {
        Path f = current(s, clip + ".json", p -> true);
        Text.write(f, Text.json(f).with("cast", cast).toString());
    }
}
