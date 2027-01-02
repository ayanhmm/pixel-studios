package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.addons.autopilot.chat.AutopilotChat;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.tools.AutopilotCatalogMatch;
import pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes;
import pixelstudios.addons.autopilot.tools.AutopilotStoryFaults;
import pixelstudios.addons.autopilot.tools.AutopilotFinalCheck;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotVariantFollowUp;
import pixelstudios.addons.autopilot.tools.AutopilotWarnings;
import pixelstudios.util.Util;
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
        casts();
        drawings();
        spoken();
        sameVideoRules();
        storyBeforeFormat();
        storyFaults();
        AutopilotStillScenesTest.run();
    }

    /** (2026-12-24, found in a real run: 86 words for a 30-second short, one background for six scenes, an empty last scene) What sends a new draft back once. */
    private static void storyFaults() {
        String nine = "one two three four five six seven eight nine";
        List<Object> weak = new java.util.ArrayList<>(), good = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            weak.add(Util.obj("narration", nine, "images", i == 7 ? Util.obj("place", "Shrine") : Util.obj("place", "Shrine", "characters", List.of("Karna"))));
            good.add(Util.obj("narration", "one two three four five six seven eight", "images", Util.obj("place", i < 4 ? "Shrine" : "Palace", "characters", List.of("Karna")),
                    "cast", Util.obj("characters", List.of(Util.obj("block", "walk-in")))));
        }
        String said = String.join(" | ", AutopilotStoryFaults.in(Util.obj("scenes", weak), "Karna gives his armour", true));
        check(said.contains("speak 72 words") && said.contains("at most 70 words") && said.contains("shows nobody") && said.contains("same background") && said.contains("background_music"), said);
        eq(AutopilotStoryFaults.in(Util.obj("scenes", good), "Karna gives his armour", true), List.of());   // no music alone: not worth a rewrite
        for (String longer : List.of("a 45-60 second short", "about 60 seconds", "a 1 minute video")) check(!String.join(" ", AutopilotStoryFaults.in(Util.obj("scenes", weak), longer, true)).contains("words"), "the brief's own length counts: " + longer);
        check(!String.join(" ", AutopilotStoryFaults.in(Util.obj("scenes", weak), "a lecture", false)).contains("words"), "a wide video has no length of its own");
        eq(AutopilotStoryFaults.in(Util.obj("scenes", List.of()), "x", true), List.of());
    }

    /** (2026-12-24, owner) The chat and the two video workflows hold the same rules for a video, so neither falls behind the other. */
    private static void sameVideoRules() throws IOException {
        java.nio.file.Path addOn = java.nio.file.Path.of(System.getProperty("ps.root", "."), "user-additional-features", "agent autopilot");
        // (2027-01-02) the chat's instructions are words now: parts.instructions of the add-on's words file
        for (String f : List.of("resources/configs/autopilot/words.json", "resources/workflows/make-a-video.json", "resources/workflows/make-a-short-from-an-idea.json")) {
            String text = f.endsWith("words.json") ? String.join("\n", Util.list(Util.map(Util.map(pixelstudios.util.Json.parse(java.nio.file.Files.readString(addOn.resolve(f)))).get("parts")).get("instructions")).stream().map(String::valueOf).toList())
                    : java.nio.file.Files.readString(addOn.resolve(f));
            for (String rule : List.of("55 to 65 spoken words", "the turn of the story", "never only told", "over 70", "obody smiles in a sad, frightening or angry scene",
                    "m-face-worried", "about the same size", "feet on ground, not on water", "Expressions", "visibly moves in every scene", "Nothing happens"))
                check(text.contains(rule), f + " doesn't say: " + rule);
        }
    }

    /** (2026-12-27, owner: "story is very weak") Both video workflows settle the story before its lines, with the same script and reader steps. */
    private static void storyBeforeFormat() throws IOException {
        java.nio.file.Path flows = java.nio.file.Path.of(System.getProperty("ps.root", "."), "user-additional-features", "agent autopilot", "resources", "workflows");
        Map<String, String> first = new java.util.HashMap<>();
        for (String f : List.of("make-a-video.json", "make-a-short-from-an-idea.json")) {
            String text = java.nio.file.Files.readString(flows.resolve(f));
            for (String rule : List.of("the hard choice THEY make", "three really different versions", "One voice a scene", "What stands in brackets is seen", "all six hold"))
                check(text.contains(rule), f + " doesn't say: " + rule);
            for (Map<String, Object> n : Util.maps(Util.map(pixelstudios.util.Json.parse(text)).get("nodes"))) {
                String name = Util.str(n, "name"), step = Util.str(n, "instruction");
                if (List.of("Write the script", "Fresh reader").contains(name)) eq(first.merge(name, step, (was, now) -> was), step);
            }
        }
        eq(first.size(), 2);
    }

    /** (2026-12-24) The words a document speaks, counted: a scene's lines, else its narration; pauses and stops aren't words. */
    private static void spoken() {
        String said = AutopilotDocumentFixes.spokenLength(Util.obj("scenes", List.of(
                Util.obj("narration", "not counted: it has lines", "lines", List.of(Util.obj("text", "एक तीर... [pause 0.3] और राजा !"))),
                Util.obj("narration", "Two words"))));
        check(said.contains("Spoken: 6 words, about 3 seconds"), said);
        eq(AutopilotDocumentFixes.spokenLength(Util.obj("scenes", List.of())), "");
    }

    /** (2026-12-24, the owner's Eklavya videos) a movement by its name, a thing's word on a character, and things off the picture. */
    private static void casts() {
        Map<String, Object> ch = Util.obj("x", 30, "move", "Head bob"), wrong = Util.obj("move", "breathing"), thing = Util.obj("x", 70, "y", 5, "size", 40), side = Util.obj("x", 99, "size", 40), fine = Util.obj("x", 50, "y", 40, "size", 40);
        Map<String, Object> doc = Util.obj("scenes", List.of(Util.obj("cast", Util.obj("characters", new java.util.ArrayList<>(List.of(ch, wrong)), "things", Util.obj("items", List.of(thing, side, fine))))));
        String note = AutopilotDocumentFixes.cleanCasts(doc);
        eq(ch.get("moves"), List.of("m-head-bob"));
        check(!ch.containsKey("move") && !wrong.containsKey("move") && note.contains("1:move") && note.contains("\"moves\": [\"m-head-bob\"]"), "a wrong word is dropped, with the shape to write: " + note);
        for (String id : List.of("m-head-bob", "m-arm-swing", "m-face-smile", "m-face-worried", "m-face-surprised", "m-face-angry")) check(pixelstudios.catalog.Movements.get(id) != null, "the note names real movements: " + id);
        String moved = AutopilotDocumentFixes.keepOnScreen(doc, true);
        check(!thing.containsKey("y") && moved.contains("1:y 5"), "a statue cut off at the top goes back to its template's place: " + moved);
        eq(side.get("x"), 80L);
        eq(fine.get("y"), 40);
        eq(AutopilotDocumentFixes.keepOnScreen(doc, true), "");
    }

    /** (2026-12-24) a drawing that comes out black, or a rigged character with nothing to move, isn't saved. */
    private static void drawings() {
        String black = "<svg xmlns='http://www.w3.org/2000/svg'>" + "<path d='M0 0h9v9z' cls-2='#e6e6e6'/>".repeat(4) + "</svg>", plain = "<svg xmlns='http://www.w3.org/2000/svg'><rect width='9' height='9' fill='#a63'/></svg>";
        String parts = "<svg xmlns='http://www.w3.org/2000/svg'><g id='ps-head'><rect width='9' height='9' fill='#a63'/>%s</g></svg>", mouths = "<g id='ps-mouth-closed'/><g id='ps-mouth-open'/>";
        check(AutopilotRouteTools.drawingProblem("draw_picture", Util.obj("svg", black, "tags", List.of("character"))).contains("black shape"), "black");
        check(AutopilotRouteTools.drawingProblem("change_variant", Util.obj("fields", Util.obj("svg", black))).contains("black shape"), "a variant's too");
        check(AutopilotRouteTools.drawingProblem("draw_picture", Util.obj("svg", plain, "tags", List.of("character", "jointed"))).contains("no movable parts"), "jointed without parts");
        check(AutopilotRouteTools.drawingProblem("draw_picture", Util.obj("svg", parts.formatted(""), "tags", List.of("character", "rigged"))).contains("ps-mouth-closed, ps-mouth-open"), "no mouths");
        check(AutopilotRouteTools.drawingProblem("draw_picture", Util.obj("svg", parts.formatted(mouths), "tags", List.of("character", "rigged"))) == null, "a whole one is fine");
        check(AutopilotRouteTools.drawingProblem("draw_picture", Util.obj("svg", plain, "tags", List.of("thing", "lamp"))) == null && AutopilotRouteTools.drawingProblem("rename", Util.obj("svg", black)) == null, "a thing, another tool");
    }

    /** A word and its plural give the same stem (they didn't: "movies" was "movy", "buses" was "buse"). */
    private static void stems() {
        String[][] same = { { "movie", "movies" }, { "bus", "buses" }, { "city", "cities" }, { "house", "houses" }, { "box", "boxes" },
                { "dragon", "dragons" }, { "church", "churches" }, { "glass", "glasses" }, { "tree", "trees" }, { "walk", "walking" }, { "name", "named" } };
        for (String[] p : same) eq(AutopilotCatalogMatch.stem(p[1]), AutopilotCatalogMatch.stem(p[0]));
        check(!AutopilotCatalogMatch.stem("bus").equals(AutopilotCatalogMatch.stem("bush")), "different words stay apart");
        Map<String, Object> film = Util.obj("name", "Old movie", "tags", List.of("cinema"));
        check(AutopilotCatalogMatch.score(film, AutopilotCatalogMatch.words("movies")) == 3, "a plural finds the name's word");
        check(AutopilotCatalogMatch.score(film, AutopilotCatalogMatch.words("cinemas")) == 2, "and a tag's");
        eq(AutopilotCatalogMatch.score(film, AutopilotCatalogMatch.words("tractor")), 0);
    }

    /** A tag with no words left (one letter, or only small words) matches that tag only, not every item. */
    private static void tags() {
        Map<String, Object> x = Util.obj("tags", List.of("x", "horses")), y = Util.obj("tags", List.of("barn"));
        check(AutopilotCatalogMatch.hasTag(x, "x") && !AutopilotCatalogMatch.hasTag(y, "x"), "a one-letter tag");
        check(!AutopilotCatalogMatch.hasTag(y, "the"), "a tag of small words only");
        check(AutopilotCatalogMatch.hasTag(x, "horse") && AutopilotCatalogMatch.hasTag(y, ""), "plurals; no tag asked");
    }

    /** A new picture is held back only when most of the words that say what it is match. */
    private static void sameName() {
        eq(AutopilotCatalogMatch.keyWords("Old man"), List.of("man"));
        eq(AutopilotCatalogMatch.keyWords("Big red"), List.of("big", "red"));   // nothing but looks: all of them count
        check(!AutopilotRouteTools.alike(AutopilotCatalogMatch.keyWords("Old man"), Set.copyOf(AutopilotCatalogMatch.words("Old tree"))), "old man isn't old tree");
        check(!AutopilotRouteTools.alike(AutopilotCatalogMatch.keyWords("Red lantern"), Set.copyOf(AutopilotCatalogMatch.words("Red car"))), "red lantern isn't red car");
        check(!AutopilotRouteTools.alike(AutopilotCatalogMatch.keyWords("Brown horse"), Set.copyOf(AutopilotCatalogMatch.words("Brown cow"))), "brown horse isn't brown cow");
        check(AutopilotRouteTools.alike(AutopilotCatalogMatch.keyWords("Brown horse"), Set.copyOf(AutopilotCatalogMatch.words("White horse"))), "brown horse is like white horse");
        check(!AutopilotRouteTools.alike(AutopilotCatalogMatch.keyWords("Village chief"), Set.copyOf(AutopilotCatalogMatch.words("Village well"))), "half the words isn't most");
    }

    /** Only a MUST FIX warning (left out, missing picture) holds a build; a voice, or one the build takes care of (build_makes), never does. */
    private static void warnings() {
        List<Map<String, Object>> notes = List.of(Util.obj("scene", "Clip 1", "scene_id", "c-1", "kind", "Voice", "text", "Its voice is gone", "must_fix", false));
        eq(AutopilotWarnings.holdsBuild(notes), 0L);
        eq(AutopilotWarnings.holdsBuild(List.of(Util.obj("scene", "Clip 3", "scene_id", "c-3", "kind", "Left out", "text", "Its made video is missing", "must_fix", true, "build_makes", true))), 0L);   // review #3
        List<Map<String, Object>> held = List.of(Util.obj("scene", "Clip 2", "scene_id", "c-2", "kind", "Missing pictures", "text", "Ghost has no picture", "must_fix", true),
                notes.get(0));
        eq(AutopilotWarnings.holdsBuild(held), 1L);
        String text = AutopilotWarnings.all(held);
        check(text.contains("MUST FIX Clip 2") && text.contains("Ghost") && text.indexOf("MUST FIX") < text.indexOf("Voice"), text);
        eq(AutopilotWarnings.all(List.of()), "");
    }

    /** What it drew and the videos it changed are kept under the lock; the warnings come in from before it; one note. */
    private static void finalCheck() {
        Map<String, Object> c = Util.obj();
        Map<String, Object> drawn = Util.obj("kind", "image", "id", "img-aaaaaa", "name", "Kite", "action", "made");
        AutopilotFinalCheck.after(c, "draw_picture", Util.obj("name", "Kite"), true, drawn);
        Map<String, Object> scene = Util.obj("kind", "video", "id", "cl-bbbbbb", "name", "Scene 2", "action", "changed");
        AutopilotFinalCheck.after(c, "add_scene", Util.obj("video_id", "rl-cccccc"), true, scene);
        check(Util.map(Util.map(c.get(AutopilotKeys.CHECK_TODO)).get("reels")).containsKey("rl-cccccc"), "the scene's video, not the scene", c);
        String note = AutopilotFinalCheck.nudge(c, Map.of("rl-cccccc", "1 warning(s) about video rl-cccccc"));
        check(note != null && note.contains("Kite") && note.contains("rl-cccccc") && note.contains("1 warning"), note);
        check(!c.containsKey(AutopilotKeys.CHECK_TODO) && Util.truthy(c, AutopilotKeys.CHECK_NUDGED), c);
        AutopilotFinalCheck.after(c, "draw_picture", Util.obj("name", "Kite 2"), true, drawn);
        eq(AutopilotFinalCheck.nudge(c, Map.of()), null);   // once per message
        Map<String, Object> d = Util.obj();
        AutopilotFinalCheck.after(d, "draw_picture", Util.obj("name", "Kite"), true, drawn);
        AutopilotFinalCheck.after(d, "look_at_picture", Util.obj("image_id", "img-aaaaaa"), true, null);
        AutopilotFinalCheck.after(d, "add_scene", Util.obj("video_id", "rl-cccccc"), true, scene);
        eq(AutopilotFinalCheck.nudge(d, Map.of()), null);   // looked at, and the video has nothing left to fix
    }

    /** The variants come from before the lock (look); after only keeps the list. */
    private static void variants() {
        Map<String, Object> c = Util.obj();
        Map<String, Object> looked = Util.obj("name", "Pony", "variants", Util.obj("va-111111", "Side view"));
        String said = AutopilotVariantFollowUp.after(c, "change_drawing", Util.obj("image_id", "img-dddddd", "svg", "<svg/>"), true, looked);
        check(said.contains("Side view") && said.contains("img-dddddd"), said);
        String left = AutopilotVariantFollowUp.after(c, "change_variant", Util.obj("image_id", "img-dddddd", "variant_id", "va-111111", "fields", Util.obj("svg", "<svg/>")), true, null);
        check(left.contains("Every variant"), left);
        eq(AutopilotVariantFollowUp.after(c, "change_drawing", Util.obj("image_id", "img-dddddd", "svg", "<svg/>"), true, null), "");   // no picture found
        eq(AutopilotVariantFollowUp.look("change_drawing", Util.obj("image_id", "img-zzzzzz", "svg", "<svg/>"), true), null);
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
            Method slim = Class.forName("pixelstudios.addons.autopilot.chat.AutopilotTurn").getDeclaredMethod("slim", Map.class);
            slim.setAccessible(true);
            List<Object> msgs = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                msgs.add(Util.obj("role", "assistant", "text", "", "calls", List.of(Util.obj("name", "search_catalog", "args", Util.obj()))));
                msgs.add(Util.obj("role", "tool", "text", "x".repeat(1300) + " found img-00000" + i + " " + "y".repeat(800)));
            }
            Map<String, Object> c = Util.obj("messages", msgs);
            slim.invoke(null, c);
            check(Util.maps(c.get("messages")).stream().noneMatch(m -> Util.truthy(m, "slim") && m.get("role").equals("tool")), "two waiting answers: nothing cut yet");
            for (int i = 5; i < 8; i++) {
                msgs.add(Util.obj("role", "assistant", "text", "", "calls", List.of(Util.obj("name", "search_catalog", "args", Util.obj()))));
                msgs.add(Util.obj("role", "tool", "text", "x".repeat(1300) + " found img-00000" + i + " " + "y".repeat(800)));
            }
            slim.invoke(null, c);
            List<Map<String, Object>> tools = Util.maps(c.get("messages")).stream().filter(m -> m.get("role").equals("tool")).toList();
            long cut = tools.stream().filter(m -> Util.truthy(m, "slim")).count();
            eq(cut, 5L);   // all but the last three, at once
            check(String.valueOf(tools.get(0).get("text")).contains("Ids it also named: img-000000"), tools.get(0).get("text"));
            check(!Util.truthy(tools.get(tools.size() - 1), "slim"), "the newest stay whole");
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** The chat list reads a chat's file again when it changed (its cache goes by the file's time and size). */
    private static void listCache() throws IOException {
        String id = "ch-unit02";
        ChatDao.write(id, Util.obj("id", id, "title", "One", "state", "done", "updated", "2026-12-15T00:00:00Z"));
        check(AutopilotChat.list().stream().anyMatch(r -> r.get("id").equals(id) && r.get("title").equals("One")), "listed");
        ChatDao.write(id, Util.obj("id", id, "title", "Three, renamed", "state", "done", "updated", "2026-12-15T00:00:01Z"));
        check(AutopilotChat.list().stream().anyMatch(r -> r.get("id").equals(id) && r.get("title").equals("Three, renamed")), "a changed file is read again", AutopilotChat.list());
        ChatDao.moveToDeleted(id);
        check(AutopilotChat.list().stream().noneMatch(r -> r.get("id").equals(id)), "a deleted chat leaves the list");
    }
}
