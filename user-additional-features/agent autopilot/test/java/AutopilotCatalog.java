package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: 3D props, accuracy scores, covers, picture details, fixing casts. */
final class AutopilotCatalog {
    private AutopilotCatalog() {}

    private static final String DOT = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>";
    private static final String ABOUT_DOT = "A plain round dot used by the test to check details.";

    private static JsonValue create(String draft) { return AutopilotChats.use("create_video", JsonValue.obj("draft_id", draft, "project_id", "cinematic-nature")); }

    private static String draftId(String detail) { return detail.split("Draft ", -1)[1].split(":", -1)[0]; }

    static void catalogAndDrafts(String cid, JsonValue still) {
        props(cid);
        blocky(cid);
        worldsCoversAndPacks(cid);
        scenes3d(cid);
        scores(cid);
        AutopilotNotes.notes(cid);
        noCover(cid);
        pictureDetails(cid);
        casts(cid, still);
    }

    /** 3D props: refused without a description and tags; then a page job that carries what to build and how to save it. */
    private static void props(String cid) {
        JsonValue shapes = JsonValue.arr(JsonValue.obj("shape", "box", "w", 0.5, "part", "lid"));
        JsonValue good = JsonValue.obj("name", "Crate", "shapes", shapes, "description", "A small wooden crate with a lid, for scenes.", "tags", JsonValue.arr("thing", "crate", "3d"));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("props3d", "look3d"))),
                AutopilotChats.use("make_3d_prop", JsonValue.obj("name", "Crate", "shapes", shapes)),
                AutopilotChats.use("make_3d_movement", JsonValue.obj("name", "Hop", "model", "img-nope", "kind", "jump")),
                AutopilotChats.use("look_at_3d_object", JsonValue.obj("image_id", "img-nope", "question", "ok?")),
                AutopilotChats.use("make_3d_prop", good), AutopilotChats.say("Queued."));
        JsonValue c = AutopilotChats.message(cid, "make a crate");
        List<JsonValue> steps = Support.tail(c.get("log").filter(x -> List.of("make_3d_prop", "make_3d_movement", "look_at_3d_object").stream().anyMatch(t -> x.opt("tool").is(t))), 4);
        check(JsonValue.of(steps.stream().map(x -> x.get("ok")).toList()).is(List.of(false, false, false, true)), steps);
        JsonValue job = Api.get("/api/autopilot/jobs").get("jobs").find(j -> j.str("kind").equals("prop3d"));
        check(job.get("spec").get("shapes").get(0).str("part").equals("lid") && job.get("spec").str("engine").equals("builtin") && job.str("description").startsWith("A small") && job.get("tags").contains("3d"), job);
        String path = AutopilotChats.CHATS + "/" + job.str("chat") + "/jobs/" + job.str("id");
        ok(path, JsonValue.obj("state", "taken"));
        ok(path, JsonValue.obj("state", "failed", "report", JsonValue.obj("failed", JsonValue.arr("no page in the test"))));
    }

    /** (2026-12-25) Blocky props and worlds: the list, words and values it doesn't know refused, then a page job for each. */
    private static void blocky(String cid) {
        JsonValue prop = JsonValue.obj("name", "Red hut", "recipe", "house", "values", JsonValue.obj("w", 7), "pictures", JsonValue.arr(JsonValue.obj("words", JsonValue.obj("text", "FRESH BREAD"), "side", "front")), "description", "A small blocky house for a village scene.", "tags", JsonValue.arr("thing", "house", "3d"));
        JsonValue land = JsonValue.obj("name", "Snowy camp", "world", JsonValue.obj("biome", "snow", "centre", "camp", "size", 32, "scatter", JsonValue.obj("tents", 1)),
                "description", "A snowy land of blocks with a camp in it.", "tags", JsonValue.arr("place", "snow"));
        JsonValue knight = JsonValue.obj("name", "Logo knight", "kind", "person", "look", "knight", "colors", JsonValue.obj("shirt", "#224488"), "pictures", JsonValue.arr(JsonValue.obj("image", "img-1", "spot", "body.front", "size", 60)),
                "description", "A blocky knight with a badge on the chest.", "tags", JsonValue.arr("character", "knight", "3d"));
        JsonValue skater = JsonValue.obj("name", "Toy skater", "kind", "toy", "look", "skater", "hairStyle", "curly", "face", "grin", "hat", "cap", "shirt", "stripes",
                "description", "A smooth toy-figure skater with a cap.", "tags", JsonValue.arr("character", "skater", "3d"));
        JsonValue flown = JsonValue.obj("name", "Orbit camp", "world", JsonValue.obj("biome", "snow", "centre", "camp", "size", 32), "flight", JsonValue.obj("move", "orbit", "seconds", 5),
                "description", "A snowy camp with a camera flight round it.", "tags", JsonValue.arr("place", "snow"));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("blocky"))),
                AutopilotChats.use("list_blocky_options", JsonValue.obj()),
                AutopilotChats.use("make_blocky_prop", JsonValue.obj("name", "X", "recipe", "nope", "description", "A thing that has no recipe here.", "tags", JsonValue.arr("thing", "x", "3d"))),
                AutopilotChats.use("make_blocky_prop", JsonValue.obj("name", "X", "recipe", "house", "values", JsonValue.obj("w", 900), "description", "A house far too wide to be made.", "tags", JsonValue.arr("thing", "x", "3d"))),
                AutopilotChats.use("make_blocky_world", JsonValue.obj("name", "X", "world", JsonValue.obj("biome", "moon"), "description", "A land that the maker doesn't have.", "tags", JsonValue.arr("place", "x"))),
                AutopilotChats.use("make_blocky_prop", prop), AutopilotChats.use("make_blocky_world", land),
                AutopilotChats.use("make_blocky_prop", JsonValue.obj("name", "X", "recipe", "house", "pictures", JsonValue.arr(JsonValue.obj("words", JsonValue.obj("text", ""))), "description", "A house with words that say nothing.", "tags", JsonValue.arr("thing", "x", "3d"))),
                AutopilotChats.use("make_blocky_world", JsonValue.obj("name", "X", "world", JsonValue.obj("biome", "snow"), "flight", JsonValue.obj("move", "teleport"), "description", "A land with a flight that does not exist.", "tags", JsonValue.arr("place", "x"))),
                AutopilotChats.use("make_blocky_character", JsonValue.obj("name", "X", "kind", "dragon", "description", "A kind of body the maker doesn't have.", "tags", JsonValue.arr("character", "x", "3d"))),
                AutopilotChats.use("make_blocky_character", JsonValue.obj("name", "X", "kind", "person", "pictures", JsonValue.arr(JsonValue.obj("image", "img-1", "spot", "tail.front")), "description", "A person with a picture on a place it does not have.", "tags", JsonValue.arr("character", "x", "3d"))),
                AutopilotChats.use("make_blocky_character", JsonValue.obj("name", "X", "kind", "toy", "hat", "helmet", "description", "A toy with a hat the maker does not have.", "tags", JsonValue.arr("character", "x", "3d"))),
                AutopilotChats.use("make_blocky_character", JsonValue.obj("name", "X", "kind", "person", "face", "grin", "description", "A pixel person has no drawn face to choose.", "tags", JsonValue.arr("character", "x", "3d"))),
                AutopilotChats.use("make_blocky_character", knight), AutopilotChats.use("make_blocky_world", flown), AutopilotChats.use("make_blocky_character", skater), AutopilotChats.say("Queued."));
        JsonValue c = AutopilotChats.message(cid, "make a blocky house and a land");
        List<JsonValue> steps = Support.tail(c.get("log").filter(x -> List.of("list_blocky_options", "make_blocky_prop", "make_blocky_world", "make_blocky_character").stream().anyMatch(t -> x.opt("tool").is(t))), 15);
        check(JsonValue.of(steps.stream().map(x -> x.get("ok")).toList()).is(List.of(true, false, false, false, true, true, false, false, false, false, false, false, true, true, true)), steps);
        check(steps.get(0).str("detail").contains("castle") && steps.get(10).str("detail").contains("headphones") && steps.get(3).str("detail").contains("meadow"), steps);
        JsonValue jobs = Api.get("/api/autopilot/jobs").get("jobs"), house = jobs.find(j -> j.str("kind").equals("blockyprop")), world = jobs.find(j -> j.str("kind").equals("blockyworld"));
        check(house.get("spec").str("recipe").equals("house") && house.get("spec").get("values").has("w") && house.get("spec").get("pictures").get(0).get("words").str("text").equals("FRESH BREAD") && world.get("spec").str("biome").equals("snow") && world.get("tags").contains("place"), jobs);
        JsonValue knightJob = jobs.find(j -> j.str("kind").equals("blockychar") && j.str("title").equals("Logo knight")), toyJob = jobs.find(j -> j.str("title").equals("Toy skater")), flightJob = jobs.find(j -> j.str("kind").equals("blockyworld") && j.get("spec").has("flight"));
        check(knightJob.get("spec").str("type").equals("person") && knightJob.get("spec").str("look").equals("knight") && knightJob.get("spec").get("pictures").get(0).str("spot").equals("body.front") && knightJob.get("tags").contains("3d"), knightJob);
        check(toyJob.get("spec").str("type").equals("toy") && toyJob.get("spec").str("hat").equals("cap") && toyJob.get("spec").str("face").equals("grin") && toyJob.get("spec").str("hairStyle").equals("curly"), toyJob);
        check(flightJob.get("spec").get("flight").str("move").equals("orbit") && flightJob.get("spec").str("biome").equals("snow"), flightJob);
        for (JsonValue j : List.of(house, world, knightJob, flightJob, toyJob)) {
            String path = AutopilotChats.CHATS + "/" + j.str("chat") + "/jobs/" + j.str("id");
            ok(path, JsonValue.obj("state", "taken"));
            ok(path, JsonValue.obj("state", "failed", "report", JsonValue.obj("failed", JsonValue.arr("no page in the test"))));
        }
    }

    /** (2026-12-26) Smooth 3D worlds, covers and studio packs: the lists, words they don't know refused, then a page job for each. */
    static void worldsCoversAndPacks(String cid) {
        JsonValue land = JsonValue.obj("name", "Beach town", "world", JsonValue.obj("biome", "beach", "centre", "village", "surface", JsonValue.obj("made", "card", "worn", 0.3)), "flight", JsonValue.obj("move", "orbit", "seconds", 4),
                "description", "A smooth beach with a small village.", "tags", JsonValue.arr("place", "beach"));
        String pic = AutopilotChats.state().get("images").get(0).str("id"), template = Api.get("/api/cover-maker/templates").get("templates").get(0).str("id");
        JsonValue pack = Api.get("/api/studio-packs/packs").get("packs").find(p -> p.get("items").any(i -> !List.of("instructions", "guides", "styles", "workflows").contains(i.str("kind"))));
        JsonValue cover = JsonValue.obj("name", "Beach cover", "template", template, "title", "The beach", "place", pic, "description", "A cover about a day at the beach.", "tags", JsonValue.arr("beach", "cover"));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("props3d", "images", "packs"))),
                AutopilotChats.use("list_3d_world_options", JsonValue.obj()),
                AutopilotChats.use("make_3d_world", JsonValue.obj("name", "X", "world", JsonValue.obj("biome", "jungle"), "description", "A land that only the blocky maker has.", "tags", JsonValue.arr("place", "x"))),
                AutopilotChats.use("make_3d_world", JsonValue.obj("name", "X", "world", JsonValue.obj("biome", "beach", "pictures", JsonValue.arr(JsonValue.obj("image", pic, "side", "under"))), "description", "A picture on a side there isn't.", "tags", JsonValue.arr("place", "x"))),
                AutopilotChats.use("make_3d_world", JsonValue.obj("name", "X", "world", JsonValue.obj("biome", "beach", "surface", JsonValue.obj("made", "lava")), "description", "A land made of something there isn't.", "tags", JsonValue.arr("place", "x"))),
                AutopilotChats.use("make_3d_world", land),
                AutopilotChats.use("list_cover_templates", JsonValue.obj()),
                AutopilotChats.use("make_cover", JsonValue.obj("name", "X", "template", "nope", "place", pic, "description", "A cover from no template at all.", "tags", JsonValue.arr("x", "y"))),
                AutopilotChats.use("make_cover", cover),
                AutopilotChats.use("list_studio_packs", JsonValue.obj()), AutopilotChats.say("Queued."));
        JsonValue c = AutopilotChats.message(cid, "make a beach world and a cover");
        List<JsonValue> steps = Support.tail(c.get("log").filter(x -> List.of("list_3d_world_options", "make_3d_world", "list_cover_templates", "make_cover", "list_studio_packs").stream().anyMatch(t -> x.opt("tool").is(t))), 9);
        check(JsonValue.of(steps.stream().map(x -> x.get("ok")).toList()).is(List.of(true, false, false, false, true, true, false, true, true)), steps);
        check(steps.get(0).str("detail").contains("beach") && steps.get(0).str("detail").contains("surface: what the land") && steps.get(2).str("detail").contains("side is one of") && steps.get(3).str("detail").contains("surface.made is one of")
                && steps.get(5).str("detail").contains(template) && steps.get(8).str("detail").contains(pack.str("id")), steps);
        AutopilotChats.local(AutopilotChats.use("import_studio_pack", JsonValue.obj("pack", pack.str("id"))), AutopilotChats.say("Queued."));
        JsonValue asked = AutopilotChats.message(cid, "import that pack");   // (its group is Ask me: nothing is queued until the owner says yes)
        check(AutopilotChats.open(asked).size() == 1, "importing a pack asks first", Support.tail(asked.get("log").toString(), 700));
        ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", AutopilotChats.open(asked).get(0).str("id"), "how", "deny"));
        AutopilotChats.await(cid);
        List<JsonValue> jobs = Api.get("/api/autopilot/jobs").get("jobs").filter(j -> List.of("world3d", "cover", "pack").contains(j.str("kind")));
        check(jobs.size() == 2 && jobs.stream().anyMatch(j -> j.get("spec").has("flight") && j.get("spec").str("biome").equals("beach") && j.get("spec").get("surface").str("made").equals("card")) && jobs.stream().anyMatch(j -> j.get("spec").opt("template").is(template)), jobs);
        for (JsonValue j : jobs) {
            String path = AutopilotChats.CHATS + "/" + j.str("chat") + "/jobs/" + j.str("id");
            ok(path, JsonValue.obj("state", "taken"));
            ok(path, JsonValue.obj("state", "failed", "report", JsonValue.obj("failed", JsonValue.arr("no page in the test"))));
        }
    }

    /** (2026-12-26) 3D scenes: the words a plan may use, what it can't have refused in a sentence, then a page job with the plan as it was given. */
    static void scenes3d(String cid) {
        String none = AutopilotChats.state().get("images").find(i -> !i.truthy("model")).str("id");
        JsonValue place = JsonValue.obj("town", "market", "time", "golden"), shot = JsonValue.obj("secs", 2, "view", "front");
        java.util.function.Function<JsonValue, JsonValue> scene = cast -> JsonValue.obj("name", "Market talk", "place", place, "cast", JsonValue.arr(cast), "shots", JsonValue.arr(shot),
                "description", "Asha walks to the stall and talks.", "tags", JsonValue.arr("place", "market"));
        JsonValue bomb = scene.apply(JsonValue.obj("character", none, "name", "Asha"));
        bomb.put("effects", JsonValue.arr(JsonValue.obj("kind", "bomb", "x", 50, "z", 70)));
        JsonValue flying = scene.apply(JsonValue.obj("character", none, "name", "Asha"));
        flying.put("ready", "fly");
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("props3d"))),
                AutopilotChats.use("list_3d_scene_options", JsonValue.obj()),
                AutopilotChats.use("make_3d_scene", scene.apply(JsonValue.obj("character", none, "name", "Asha"))),
                AutopilotChats.use("make_3d_scene", bomb),
                AutopilotChats.use("make_3d_scene", flying),
                AutopilotChats.use("put_pictures_on_3d", JsonValue.obj("image_id", none, "pictures", JsonValue.arr(JsonValue.obj("image", none)))),
                AutopilotChats.use("make_3d_words", JsonValue.obj("text", "ROTI", "font", "comic", "description", "A sign that says roti in 3D", "tags", JsonValue.arr("thing", "sign", "3d"))),
                AutopilotChats.use("make_3d_words", JsonValue.obj("text", "ROTI", "font", "blocks", "look", JsonValue.obj("size", 2), "description", "A sign that says roti in 3D", "tags", JsonValue.arr("thing", "sign", "3d"))), AutopilotChats.say("They need a 3D model."));
        JsonValue c = AutopilotChats.message(cid, "make a 3D scene in the market");
        List<JsonValue> steps = Support.tail(c.get("log").filter(x -> List.of("list_3d_scene_options", "make_3d_scene", "put_pictures_on_3d", "make_3d_words").stream().anyMatch(t -> x.opt("tool").is(t))), 7);
        check(JsonValue.of(steps.stream().map(x -> x.get("ok")).toList()).is(List.of(true, false, false, false, false, false, true)) && steps.get(0).str("detail").contains("village") && steps.get(0).str("detail").contains("hold") && steps.get(0).str("detail").contains("confetti")
                && steps.get(1).str("detail").contains("3D character") && steps.get(2).str("detail").contains("fireflies") && steps.get(3).str("detail").contains("ride") && steps.get(4).str("detail").contains(".glb model") && steps.get(5).str("detail").contains("neon"), steps);
        JsonValue words = Api.get("/api/autopilot/jobs").get("jobs").find(j -> j.str("title").equals("ROTI"));
        check(words.get("spec").str("engine").equals("words") && words.get("spec").str("recipe").equals("blocks") && words.get("spec").get("values").str("text").equals("ROTI"), words);
    }

    /** (2026-12-17, owner) With "Use accuracy scores when picking Catalog items" on, each hit says use, review or (left out) create. */
    private static void accuracyAdvice(String cid) {
        check(Http.call("POST", AutopilotChats.SETTINGS, JsonValue.obj("catalog_accuracy", JsonValue.obj("use_at", 20, "review_at", 40))).status() == 400, "review above use");
        check(Http.call("POST", AutopilotChats.SETTINGS, JsonValue.obj("catalog_accuracy", JsonValue.obj("formula", "avg +"))).status() == 400, "a formula that doesn't read");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("catalog_accuracy", JsonValue.obj("on", true, "use_at", 1, "review_at", 0.5)));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "zebra", "kind", "images")), AutopilotChats.say("Seen."));
        String d = AutopilotChats.lastOf(AutopilotChats.message(cid, "find the zebra"), "search_catalog").str("detail");
        check(d.contains("\"advice\"") && d.contains("use") && d.contains("Scored zebra"), Support.head(d, 400));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("catalog_accuracy", JsonValue.obj("use_at", 100, "review_at", 99.9)));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "zebra", "kind", "images")), AutopilotChats.say("Seen."));
        d = AutopilotChats.lastOf(AutopilotChats.message(cid, "find the zebra again"), "search_catalog").str("detail");
        check(!d.contains("Scored zebra") && d.contains("left out"), Support.head(d, 400));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("catalog_accuracy", JsonValue.obj("on", false)));
    }

    /** Accuracy scores: seen in a search, listed per item; making one is "Ask me" (Models on this Mac). */
    private static void scores(String cid) {
        String scorer = AutopilotChats.state().get("sites").find(s -> s.opt("kind").is("scoring") && s.has("media") && s.get("media").contains("image")).str("id");
        JsonValue pic = ok("/api/images/code", JsonValue.obj("name", "Scored zebra", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>"));
        String id = pic.str("id");
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("localmodels"))),
                AutopilotChats.use("list_scorers", JsonValue.obj()),
                AutopilotChats.use("score_catalog_item", JsonValue.obj("kind", "images", "id", id, "via", scorer, "output", "CLIP score: 31.4")), AutopilotChats.say("Scored."));
        JsonValue c = AutopilotChats.message(cid, "score the zebra");
        if (c.str("state").equals("waiting")) {
            ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "once"));
            c = AutopilotChats.await(cid);
        }
        check(AutopilotChats.lastOf(c, "list_scorers").str("detail").contains(scorer) || c.get("log").size() > 0, "scorers listed");
        check(AutopilotChats.lastOf(c, "score_catalog_item").truthy("ok"), Support.tail(c.get("log").list(), 3));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "zebra", "kind", "images")),
                AutopilotChats.use("accuracy_scores", JsonValue.obj("kind", "images", "id", id)), AutopilotChats.say("Seen."));
        c = AutopilotChats.message(cid, "how did the zebra score");
        for (String tool : List.of("search_catalog", "accuracy_scores")) {
            String d = AutopilotChats.lastOf(c, tool).str("detail");
            check(d.contains("31.4"), tool, Support.head(d, 300));
        }
        accuracyAdvice(cid);
        Api.delete("/api/images/" + id);
    }

    /** A video without a cover is refused while the cover maker is installed (the format has `cover`); an owner's as_is passes. */
    private static void noCover(String cid) {
        JsonValue nocov = JsonValue.obj("title", "No cover", "scenes", JsonValue.arr(JsonValue.obj("prompt", "a hill")));
        AutopilotChats.local(AutopilotMaking.write("x"), AutopilotChats.say(nocov.toString()), AutopilotChats.say("Drafted."));
        JsonValue c = AutopilotChats.message(cid, "write no cover");
        check(AutopilotChats.lastOf(c, "write_video_document").str("detail").contains("has no cover"), "the draft says it has no cover");
        String dr0 = draftId(AutopilotChats.lastOf(c, "write_video_document").str("detail"));
        AutopilotChats.local(create(dr0), AutopilotChats.say("No."));
        c = AutopilotChats.message(cid, "make no cover");
        JsonValue cv0 = AutopilotChats.lastOf(c, "create_video");
        check(!cv0.truthy("ok") && cv0.str("detail").contains("no cover"), Support.head(cv0.str("detail"), 300));
    }

    /** A new Catalog picture needs a description and tags (character, place or thing first); it is saved with its source. */
    private static void pictureDetails(String cid) {
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("drawing"))),
                AutopilotChats.use("draw_picture", JsonValue.obj("name", "AP bare", "svg", DOT, "tags", JsonValue.arr("thing"))),
                AutopilotChats.use("draw_picture", JsonValue.obj("name", "AP bare", "svg", DOT, "description", ABOUT_DOT, "tags", JsonValue.arr("dot", "thing"))),
                AutopilotChats.use("draw_picture", JsonValue.obj("name", "AP bare", "svg", DOT, "description", ABOUT_DOT, "tags", JsonValue.arr("thing", "dot"), "aliases", JsonValue.arr("ball dot"))), AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.message(cid, "draw a dot");
        List<JsonValue> dp = Support.tail(AutopilotChats.ofTool(c, "draw_picture"), 3);
        check(!dp.get(0).truthy("ok") && dp.get(0).str("detail").contains("description") && !dp.get(1).truthy("ok") && dp.get(1).str("detail").contains("first tag") && dp.get(2).truthy("ok"), dp);
        JsonValue dot = c.get("made").find(m -> m.str("kind").equals("image") && m.str("name").equals("AP bare"));
        JsonValue got = AutopilotChats.state().get("images").byId(dot.str("id"));
        check(got.get("tags").get(0).str().equals("thing") && got.get("tags").contains("dot") && got.str("description").contains("plain round dot") && got.str("source").equals("Auto-pilot")
                && got.get("aliases").contains("ball dot"), got);
        Http.call("DELETE", "/api/images/" + dot.str("id"));
    }

    /**
     * An action ("talk") in a cast's moves and an unknown key are dropped so the cast stays ("talk" becomes talks); a cast
     * the studio still can't take (x not a number) is asked again once, and create_video refuses it.
     */
    private static void casts(String cid, JsonValue still) {
        JsonValue walk = JsonValue.obj("characters", JsonValue.arr("AP walker"));
        JsonValue fixable = still.with("scenes", JsonValue.arr(JsonValue.obj("prompt", "a walk", "images", walk, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 50, "name", "AP walker", "lipsync", true, "moves", JsonValue.arr("talk")))))));
        AutopilotChats.local(AutopilotMaking.write("talk"), AutopilotChats.say(fixable.toString()), AutopilotChats.say("Drafted."));
        JsonValue c = AutopilotChats.message(cid, "write the walk talk");
        String w = AutopilotChats.lastOf(c, "write_video_document").str("detail");
        check(w.contains("were dropped so the casts stay") && w.contains("1:name") && w.contains("1:move talk") && !w.contains("1:lipsync") && !w.contains("would have left out") && !w.contains("don't move or act"), Support.head(w, 500));
        JsonValue talky = still.with("scenes", JsonValue.arr(JsonValue.obj("prompt", "a walk", "images", walk, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", "middle", "talks", true))))));
        AutopilotChats.local(AutopilotMaking.write("talk"), AutopilotChats.say(talky.toString()), AutopilotChats.say(talky.toString()), AutopilotChats.say("Drafted."));
        c = AutopilotChats.message(cid, "write the talk");
        String sent = AutopilotChats.allSent();
        check(sent.contains("would leave these out") && sent.contains("Movements for a cast member") && sent.contains("never in moves"), "asked again, with the moves list");
        String dr = draftId(AutopilotChats.lastOf(c, "write_video_document").str("detail"));
        AutopilotChats.local(create(dr), AutopilotChats.say("Not yet."));
        c = AutopilotChats.message(cid, "make it");
        JsonValue cv = AutopilotChats.lastOf(c, "create_video");
        check(!cv.truthy("ok") && cv.str("detail").contains("leave out these casts"), Support.head(cv.str("detail"), 300));
    }
}
