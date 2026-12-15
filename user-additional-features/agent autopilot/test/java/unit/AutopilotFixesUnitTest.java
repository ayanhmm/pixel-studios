package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.addons.autopilot.chat.ApChat;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.ApCatalogMatch;
import pixelstudios.addons.autopilot.tools.ApFinalCheck;
import pixelstudios.addons.autopilot.tools.ApRouteTools;
import pixelstudios.addons.autopilot.tools.ApVariantFollowUp;
import pixelstudios.addons.autopilot.tools.ApWarnings;
import pixelstudios.util.U;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests of the 2026-12-12 Auto-pilot fixes (the owner's review of PR #9, 2026-12-15, asked for them): word stems and
 * scores, tags, the same-name check, which warnings hold a build, the check before done and the variants' list (worked
 * out before the chat's lock, written under it), Stop's signal, trimming in batches, and the chat list's cache.
 */
final class AutopilotFixesUnitTest {
    private AutopilotFixesUnitTest() {}

    static void run() throws IOException {
        stems();
        tags();
        sameName();
        warnings();
        finalCheck();
        variants();
        stopSignal();
        slim();
        listCache();
    }

    /** A word and its plural give the same stem (they didn't: "movies" was "movy", "buses" was "buse"). */
    private static void stems() {
        String[][] same = { { "movie", "movies" }, { "bus", "buses" }, { "city", "cities" }, { "house", "houses" }, { "box", "boxes" },
                { "dragon", "dragons" }, { "church", "churches" }, { "glass", "glasses" }, { "tree", "trees" }, { "walk", "walking" }, { "name", "named" } };
        for (String[] p : same) eq(ApCatalogMatch.stem(p[1]), ApCatalogMatch.stem(p[0]));
        check(!ApCatalogMatch.stem("bus").equals(ApCatalogMatch.stem("bush")), "different words stay apart");
        Map<String, Object> film = U.obj("name", "Old movie", "tags", List.of("cinema"));
        check(ApCatalogMatch.score(film, ApCatalogMatch.words("movies")) == 3, "a plural finds the name's word");
        check(ApCatalogMatch.score(film, ApCatalogMatch.words("cinemas")) == 2, "and a tag's");
        eq(ApCatalogMatch.score(film, ApCatalogMatch.words("tractor")), 0);
    }

    /** A tag with no words left (one letter, or only small words) matches that tag only, not every item. */
    private static void tags() {
        Map<String, Object> x = U.obj("tags", List.of("x", "horses")), y = U.obj("tags", List.of("barn"));
        check(ApCatalogMatch.hasTag(x, "x") && !ApCatalogMatch.hasTag(y, "x"), "a one-letter tag");
        check(!ApCatalogMatch.hasTag(y, "the"), "a tag of small words only");
        check(ApCatalogMatch.hasTag(x, "horse") && ApCatalogMatch.hasTag(y, ""), "plurals; no tag asked");
    }

    /** A new picture is held back only when most of the words that say what it is match. */
    private static void sameName() {
        eq(ApCatalogMatch.keyWords("Old man"), List.of("man"));
        eq(ApCatalogMatch.keyWords("Big red"), List.of("big", "red"));   // nothing but looks: all of them count
        check(!ApRouteTools.alike(ApCatalogMatch.keyWords("Old man"), Set.copyOf(ApCatalogMatch.words("Old tree"))), "old man isn't old tree");
        check(!ApRouteTools.alike(ApCatalogMatch.keyWords("Red lantern"), Set.copyOf(ApCatalogMatch.words("Red car"))), "red lantern isn't red car");
        check(!ApRouteTools.alike(ApCatalogMatch.keyWords("Brown horse"), Set.copyOf(ApCatalogMatch.words("Brown cow"))), "brown horse isn't brown cow");
        check(ApRouteTools.alike(ApCatalogMatch.keyWords("Brown horse"), Set.copyOf(ApCatalogMatch.words("White horse"))), "brown horse is like white horse");
        check(!ApRouteTools.alike(ApCatalogMatch.keyWords("Village chief"), Set.copyOf(ApCatalogMatch.words("Village well"))), "half the words isn't most");
    }

    /** Only a MUST FIX warning (left out, missing picture) holds a build; a voice, or one the build takes care of (build_makes), never does. */
    private static void warnings() {
        List<Map<String, Object>> notes = List.of(U.obj("scene", "Clip 1", "scene_id", "c-1", "kind", "Voice", "text", "Its voice is gone", "must_fix", false));
        eq(ApWarnings.holdsBuild(notes), 0L);
        eq(ApWarnings.holdsBuild(List.of(U.obj("scene", "Clip 3", "scene_id", "c-3", "kind", "Left out", "text", "Its made video is missing", "must_fix", true, "build_makes", true))), 0L);   // review #3
        List<Map<String, Object>> held = List.of(U.obj("scene", "Clip 2", "scene_id", "c-2", "kind", "Missing pictures", "text", "Ghost has no picture", "must_fix", true),
                notes.get(0));
        eq(ApWarnings.holdsBuild(held), 1L);
        String text = ApWarnings.all(held);
        check(text.contains("MUST FIX Clip 2") && text.contains("Ghost") && text.indexOf("MUST FIX") < text.indexOf("Voice"), text);
        eq(ApWarnings.all(List.of()), "");
    }

    /** What it drew and the videos it changed are kept under the lock; the warnings come in from before it; one note. */
    private static void finalCheck() {
        Map<String, Object> c = U.obj();
        Map<String, Object> drawn = U.obj("kind", "image", "id", "img-aaaaaa", "name", "Kite", "action", "made");
        ApFinalCheck.after(c, "draw_picture", U.obj("name", "Kite"), true, drawn);
        Map<String, Object> scene = U.obj("kind", "video", "id", "cl-bbbbbb", "name", "Scene 2", "action", "changed");
        ApFinalCheck.after(c, "add_scene", U.obj("video_id", "rl-cccccc"), true, scene);
        check(U.map(U.map(c.get(AutopilotKeys.CHECK_TODO)).get("reels")).containsKey("rl-cccccc"), "the scene's video, not the scene", c);
        String note = ApFinalCheck.nudge(c, Map.of("rl-cccccc", "1 warning(s) about video rl-cccccc"));
        check(note != null && note.contains("Kite") && note.contains("rl-cccccc") && note.contains("1 warning"), note);
        check(!c.containsKey(AutopilotKeys.CHECK_TODO) && U.truthy(c, AutopilotKeys.CHECK_NUDGED), c);
        ApFinalCheck.after(c, "draw_picture", U.obj("name", "Kite 2"), true, drawn);
        eq(ApFinalCheck.nudge(c, Map.of()), null);   // once per message
        Map<String, Object> d = U.obj();
        ApFinalCheck.after(d, "draw_picture", U.obj("name", "Kite"), true, drawn);
        ApFinalCheck.after(d, "look_at_picture", U.obj("image_id", "img-aaaaaa"), true, null);
        ApFinalCheck.after(d, "add_scene", U.obj("video_id", "rl-cccccc"), true, scene);
        eq(ApFinalCheck.nudge(d, Map.of()), null);   // looked at, and the video has nothing left to fix
    }

    /** The variants come from before the lock (look); after only keeps the list. */
    private static void variants() {
        Map<String, Object> c = U.obj();
        Map<String, Object> looked = U.obj("name", "Pony", "variants", U.obj("va-111111", "Side view"));
        String said = ApVariantFollowUp.after(c, "change_drawing", U.obj("image_id", "img-dddddd", "svg", "<svg/>"), true, looked);
        check(said.contains("Side view") && said.contains("img-dddddd"), said);
        String left = ApVariantFollowUp.after(c, "change_variant", U.obj("image_id", "img-dddddd", "variant_id", "va-111111", "fields", U.obj("svg", "<svg/>")), true, null);
        check(left.contains("Every variant"), left);
        eq(ApVariantFollowUp.after(c, "change_drawing", U.obj("image_id", "img-dddddd", "svg", "<svg/>"), true, null), "");   // no picture found
        eq(ApVariantFollowUp.look("change_drawing", U.obj("image_id", "img-zzzzzz", "svg", "<svg/>"), true), null);
    }

    /** Stop's signal is per thread: a long wait ends once it's set; other threads never stop. */
    private static void stopSignal() {
        AtomicBoolean asked = new AtomicBoolean();
        StopSignal.set(asked::get);
        try {
            check(!StopSignal.stopped() && StopSignal.sleep(10), "not stopped yet");
            asked.set(true);
            long t0 = System.currentTimeMillis();
            check(!StopSignal.sleep(5000) && System.currentTimeMillis() - t0 < 1000, "a wait ends at once");
            AtomicBoolean other = new AtomicBoolean(true);
            Thread t = new Thread(() -> other.set(StopSignal.stopped()));
            t.start();
            try { t.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            check(!other.get(), "another thread isn't stopped");
        } finally { StopSignal.clear(); }
        check(!StopSignal.stopped(), "cleared");
    }

    /** Older long answers are shortened in batches, keeping the ids they named; a few small ones leave the request as it was. */
    @SuppressWarnings("unchecked")
    private static void slim() {
        try {
            Method slim = Class.forName("pixelstudios.addons.autopilot.chat.ApTurn").getDeclaredMethod("slim", Map.class);
            slim.setAccessible(true);
            List<Object> msgs = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                msgs.add(U.obj("role", "assistant", "text", "", "calls", List.of(U.obj("name", "search_catalog", "args", U.obj()))));
                msgs.add(U.obj("role", "tool", "text", "x".repeat(1300) + " found img-00000" + i + " " + "y".repeat(800)));
            }
            Map<String, Object> c = U.obj("messages", msgs);
            slim.invoke(null, c);
            check(U.maps(c.get("messages")).stream().noneMatch(m -> U.truthy(m, "slim") && m.get("role").equals("tool")), "two waiting answers: nothing cut yet");
            for (int i = 5; i < 8; i++) {
                msgs.add(U.obj("role", "assistant", "text", "", "calls", List.of(U.obj("name", "search_catalog", "args", U.obj()))));
                msgs.add(U.obj("role", "tool", "text", "x".repeat(1300) + " found img-00000" + i + " " + "y".repeat(800)));
            }
            slim.invoke(null, c);
            List<Map<String, Object>> tools = U.maps(c.get("messages")).stream().filter(m -> m.get("role").equals("tool")).toList();
            long cut = tools.stream().filter(m -> U.truthy(m, "slim")).count();
            eq(cut, 5L);   // all but the last three, at once
            check(String.valueOf(tools.get(0).get("text")).contains("Ids it also named: img-000000"), tools.get(0).get("text"));
            check(!U.truthy(tools.get(tools.size() - 1), "slim"), "the newest stay whole");
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** The chat list reads a chat's file again when it changed (its cache goes by the file's time and size). */
    private static void listCache() throws IOException {
        String id = "ch-unit02";
        ChatDao.write(id, U.obj("id", id, "title", "One", "state", "done", "updated", "2026-12-15T00:00:00Z"));
        check(ApChat.list().stream().anyMatch(r -> r.get("id").equals(id) && r.get("title").equals("One")), "listed");
        ChatDao.write(id, U.obj("id", id, "title", "Three, renamed", "state", "done", "updated", "2026-12-15T00:00:01Z"));
        check(ApChat.list().stream().anyMatch(r -> r.get("id").equals(id) && r.get("title").equals("Three, renamed")), "a changed file is read again", ApChat.list());
        ChatDao.moveToDeleted(id);
        check(ApChat.list().stream().noneMatch(r -> r.get("id").equals(id)), "a deleted chat leaves the list");
    }
}
