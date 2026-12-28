package pixelstudios.addons.autopilot.reading;

import pixelstudios.videos.SceneMusic;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.chat.AutopilotSpending;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.tools.AutopilotCatalogMatch;
import pixelstudios.addons.autopilot.tools.AutopilotCardIds;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotStudioSearch;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: reading the studio (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 */
public final class AutopilotReadingTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("studio_overview", "reading", "The studio now: each project (id, name, topic, its site, voices) and its videos (id, title, stage, scene count), and how much is in the Catalog. Start here.", AutopilotTools.schema()),
        new AutopilotTools.Tool("open_video", "reading", "One video as its whole video document (the JSON the importer takes). Long: pass part to read the rest.", AutopilotTools.schema("video_id", "string", "The video's id", true, "part", "integer", "Which part of a long answer (1, 2…)", false)),
        new AutopilotTools.Tool("open_project", "reading", "One project's settings, voices, images (cards), videos, and its own instructions and creation style (project_instructions: follow them for this project; where they differ from the owner's general instructions, the project's win).", AutopilotTools.schema("project_id", "string", "The project's id", true)),
        new AutopilotTools.Tool("search_catalog", "reading", "Search the Catalog (images: characters, places, things, with variants; audio; videos, 3D scenes among them) by words and/or tags, best match first. Do this before drawing, generating or saving anything new: search by the thing's name and by its kind of tags (catalog_tags lists every tag), or describe it several ways at once with pick_best_match, and look at a found picture (look_at_picture) before you rely on it matching what was asked; when the owner asks for a new one, make it. Words match whole words (plurals too) in names, tags, descriptions, aliases and variants; tags must all match. Each hit gives its accuracy_score (0 to 100, how well the file matches its words; none = unscored), its source tags, and its variants with their details (variant: the one matching your words best); when the owner turned accuracy on, each hit also has advice: use, review (look at it first) or create. With search by meaning on (and match not all), plain descriptions work too (\"a sound of rain on a roof\"): the closest come first (match: 0 to 1) and close matches are marked: use a close one rather than make a near copy.", AutopilotTools.schema("query", "string", "Words to look for (optional when tags are given)", false, "tags", "array", "Tags the item must all have (whole tags, for example [\"character\", \"rigged\"]); catalog_tags lists them", false, "match", "string", "any (default: an item matching any word counts, best first) or all (every word must match)", false, "kind", "string", "images, audio or videos (all when left out)", false, "video_id", "string", "A video: each picture then says whether it is a card of that video or its project, with the card id a scene's images take", false, "min_accuracy", "number", "Only items scored at least this (0 to 100); unscored items still come", false, "formula", "string", "How an item's accuracy is worked out (default: the average of its scores), e.g. min, latest, user, by(\"Scorer name\"), either(user, avg)", false)),
        new AutopilotTools.Tool("search_studio", "reading", "Search everything in the studio in one go instead of reading whole lists: Catalog pictures, sounds and videos, projects, videos (titles, scripts, narration), movements, poses, movable aspects, templates, blocks, the owner's instructions, creation styles, guides, and add-ons' things such as the drawing desk's ready-made shapes (sources lists them all). Sources the owner put in the semantic index are searched by meaning (closest first, close matches marked: use one rather than make a near copy), the rest by words. Each result has its source, id and name; open it with that kind's own tool (open_video, open_project, read_guide…) or use it by id.", AutopilotTools.schema("query", "string", "What you're looking for, in plain words (\"a calm sea at night\", \"how to write a hook\")", true, "sources", "array", "Which sources to search, by id (for example [\"guides\", \"instructions\"]); all when left out. sources_list: true lists them", false, "tags", "array", "Tags each item must have (whole tags)", false, "by", "string", "meaning or words (left out: meaning where the index has it)", false, "limit", "integer", "How many results, 1 to 50 (default 20)", false, "sources_list", "boolean", "true: list the sources (id, what's in it, whether it's searched by meaning) and search nothing", false, "video_id", "string", "A video: each Catalog picture found then says its card id in that video, or the exact set_video_card call that adds it", false)),
        new AutopilotTools.Tool("pick_best_match", "reading", "Find the best item for one card, scene sound or video: give 2 to 4 descriptions of the same thing (name, look or sound, what it does, mood). Each is searched, by meaning where it can, and the items are merged: found by more descriptions and closer first. Use it before making anything new; look at the top ones (look_at_picture) and pick the one that fits.", AutopilotTools.schema("descriptions", "array", "2 to 4 ways to say the same thing you need (at most 5)", true, "source", "string", "images (default), audio, videos, or another source id (search_studio with sources_list: true lists them)", false, "tags", "array", "Tags each item must have (whole tags), e.g. [\"character\"]", false, "video_id", "string", "A video: each picture then says its card id in that video, or the call that adds it", false, "keep", "integer", "How many candidates to show, 1 to 10 (default 5)", false)),
        new AutopilotTools.Tool("catalog_tags", "reading", "Every tag used in the Catalog with how many items have it (images, audio or videos), most used first: pick tags here for search_catalog.", AutopilotTools.schema("kind", "string", "images, audio or videos (all when left out)", false)),
        new AutopilotTools.Tool("list_scorers", "reading", "The scorers that can give a Catalog item an accuracy score (how well the file matches its words): models on this Mac (score_catalog_item runs them) and scoring websites (the owner runs those and gives you their answer).", AutopilotTools.schema()),
        new AutopilotTools.Tool("connection_notes", "reading", "What each connection is good for: the owner's usage notes on sites, open APIs, models on this Mac and AI providers. For a voice model they describe each voice: read them (kind audio) before you pick a voice or a voice model. No kind or id: one line for each connection.", AutopilotTools.schema("kind", "string", "audio, images, video, render, captions, clipping, scoring, background-removal, semantic-index or ai-agents: all the notes of that kind", false, "id", "string", "One connection's id: all its notes", false, "part", "integer", "Which part of a long answer (1, 2…)", false)),
        new AutopilotTools.Tool("accuracy_scores", "reading", "All the accuracy scores kept for one Catalog item (newest first, at most 20; the owner's own are by \"Your score\"; left-out ones are marked invalid): who scored it, when, the score and the scorer's answer.", AutopilotTools.schema("kind", "string", "images, audio or videos", true, "id", "string", "The item's id", true)),
        new AutopilotTools.Tool("studio_resources", "reading", "Everything a video can use, in short lines: templates and blocks, video styles with their settings, a project's voice cards and cards, voice emotions, movements, movable aspects, Catalog pictures (3D, rigged, variants), sounds and music, background videos, watermarks, generators, models on this Mac. The writing model gets the same list.", AutopilotTools.schema("project_id", "string", "A project, for its voice cards and cards (optional)", false, "part", "integer", "Which part of a long answer", false)),
        new AutopilotTools.Tool("build_status", "reading", "How a video's build is going or went.", AutopilotTools.schema("video_id", "string", "The video's id", true)),
        new AutopilotTools.Tool("wait_for_page_jobs", "reading", "Wait (up to 5 minutes; 45 seconds a call over MCP) for this chat's page jobs (a build, a 3D character being saved) to finish, and get what each made: a saved 3D character's picture id, to look at.", AutopilotTools.schema()));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "studio_overview" -> "Looked at the studio";
            case "open_video" -> "Opened video " + Util.str(a, Keys.VIDEO_ID);
            case "open_project" -> "Opened project " + Util.str(a, Keys.PROJECT_ID);
            case "search_catalog" -> "Searched the Catalog for “" + Util.cut(Util.str(a, Keys.QUERY), 60) + "”" + (Util.list(a.get(Keys.TAGS)).isEmpty() ? "" : " tagged " + Util.list(a.get(Keys.TAGS)));
            case "pick_best_match" -> "Looked for the best " + (Util.str(a, Keys.SOURCE).isBlank() ? "picture" : Util.str(a, Keys.SOURCE)) + " for \u201c" + Util.cut(strs(a.get("descriptions")).stream().findFirst().orElse(""), 60) + "\u201d (" + strs(a.get("descriptions")).size() + " ways)";
            case "search_studio" -> Util.truthy(a, "sources_list") ? "Read what can be searched" : "Searched the studio for “" + Util.cut(Util.str(a, Keys.QUERY), 60) + "”" + (Util.list(a.get("sources")).isEmpty() ? "" : " in " + String.join(", ", Util.list(a.get("sources")).stream().map(String::valueOf).toList()));
            case "catalog_tags" -> "Read the Catalog's tags";
            case "build_status" -> "Checked the build of " + Util.str(a, Keys.VIDEO_ID);
            case "studio_resources" -> "Read the studio's resources";
            case "list_scorers" -> "Read the scorers";
            case "connection_notes" -> "Read the usage notes of " + (Util.truthy(a, Keys.ID) ? Util.str(a, Keys.ID) : Util.truthy(a, Keys.KIND) ? "the " + Util.str(a, Keys.KIND) + " connections" : "the connections");
            case "accuracy_scores" -> "Read the scores of " + Util.str(a, Keys.ID);
            case "wait_for_page_jobs" -> "Waited for the page jobs";
            default -> null;
        };
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "studio_overview" -> overview();
            case "list_scorers" -> scorers();
            case "connection_notes" -> AutopilotConnectionNotes.read(a);
            case "accuracy_scores" -> scores(Util.str(a, Keys.KIND), Util.str(a, Keys.ID));
            case "wait_for_page_jobs" -> waitJobs(ctx);
            case "studio_resources" -> AutopilotTools.Out.ok(AutopilotTools.part(AutopilotResources.studioResources(Util.str(a, Keys.PROJECT_ID)), a));
            case "open_video" -> {
                Response r = AutopilotTools.api("GET", null, "reels", Util.str(a, Keys.VIDEO_ID), "export");
                String cards = AutopilotCardIds.cardLine(Util.str(a, Keys.VIDEO_ID));   // (2026-12-15) the export names cards by name; scenes take their ids
                yield r.status() == 200 ? AutopilotTools.Out.ok(AutopilotTools.part((cards.isEmpty() ? "" : cards + "\n\n") + AutopilotTools.json(r.body()), a)) : AutopilotTools.Out.err(AutopilotTools.bad(r));
            }
            case "open_project" -> openProject(Util.str(a, Keys.PROJECT_ID));
            case "search_catalog" -> {
                String formula = Util.str(a, "formula").strip(), bad = pixelstudios.catalog.Accuracy.check(formula);   // (2026-12-17) accuracy filtering
                if (bad != null) yield AutopilotTools.Out.err(bad);
                Double min;
                try { min = pixelstudios.catalog.Accuracy.min(a.get("min_accuracy")); } catch (IllegalArgumentException e) { yield AutopilotTools.Out.err(e.getMessage()); }
                yield search(Util.str(a, Keys.QUERY), Util.str(a, Keys.KIND), tagList(a.get(Keys.TAGS)), Util.str(a, AutopilotKeys.MATCH), Util.str(a, Keys.VIDEO_ID).strip(), min, formula);
            }
            case "search_studio" -> AutopilotStudioSearch.run(a);
            case "pick_best_match" -> {   // (2026-12-21) several descriptions of one thing, put together
                String t = AutopilotStudioSearch.best(strs(a.get("descriptions")), Util.str(a, Keys.SOURCE), tagList(a.get(Keys.TAGS)), Util.str(a, Keys.VIDEO_ID).strip(),
                        a.get("keep") instanceof Number k ? k.intValue() : 5);
                yield t.startsWith("Give descriptions") || t.startsWith("That search didn't work") ? AutopilotTools.Out.err(t) : AutopilotTools.Out.ok(t);
            }
            case "catalog_tags" -> tags(Util.str(a, Keys.KIND));
            case "build_status" -> buildStatus(ctx, Util.str(a, Keys.VIDEO_ID).strip());
            default -> AutopilotTools.Out.err("No tool " + name);
        };
    }

    /**
     * build_status (2026-12-17, owner: auto-pilot efficiency): the build's progress, with a hint when nothing is building
     * (never built: ask with build_video; built: say so and check_built_video) and when the answer is the same as the last
     * time this chat asked about this video (stop checking), so a model doesn't ask the same thing over and over.
     */
    static AutopilotTools.Out buildStatus(AutopilotContext ctx, String rid) throws IOException {
        Response r = AutopilotTools.api("GET", null, "reels", rid, "progress");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        Map<String, Object> p = Util.map(r.body());
        String text = AutopilotTools.json(p), hint = "";
        if (Util.str(p, Keys.STATE).equals("idle")) {
            boolean waiting = false;
            if (ctx != null) for (Map<String, Object> j : Util.maps(ctx.c.get(AutopilotKeys.PAGE_JOBS)))
                if (Util.str(j, Keys.VIDEO).equals(rid) && List.of("waiting", "taken").contains(Util.str(j, Keys.STATE))) waiting = true;
            Response g = AutopilotTools.api("GET", null, "reels", rid);
            Map<String, Object> reel = g.status() == 200 ? Util.map(g.body()) : Map.of();
            if (waiting) hint = "Its build is asked for and waits for an Auto-pilot page to start it: wait_for_page_jobs waits for that.";
            else if (Util.truthy(reel, Keys.FINAL))
                hint = "No build is running. It is compiled" + (Util.str(reel, Keys.FINAL_BUILT).isBlank() ? "" : " (" + Util.str(reel, Keys.FINAL_BUILT) + ")")
                        + (SceneMusic.outOfDate(reel) ? ", but it changed since then: build_video builds it again." : ": check_built_video measures it.");
            else hint = "No build is running and this video was never compiled: ask to build it with build_video.";
        }
        if (ctx != null) {
            Map<String, Object> last = Util.map(ctx.c.get(AutopilotKeys.LAST_STATUS));
            String key = Integer.toHexString((text + "|" + hint).hashCode());   // a short mark of the answer, kept in the chat
            boolean same = key.equals(Util.str(last, rid));
            last.put(rid, key);
            ctx.c.put(AutopilotKeys.LAST_STATUS, last);
            if (same) hint = "Same as before: stop checking. " + (Util.str(p, Keys.STATE).equals("idle") ? hint : "wait_for_page_jobs waits for the build; or tell the owner where it stands.");
        }
        return AutopilotTools.Out.ok(hint.isEmpty() ? text : hint + "\n" + text);
    }

    private static Map<String, Object> brief(Map<String, Object> e) {
        return Util.clean(Util.obj(Keys.SCORE, e.get(Keys.SCORE), Keys.SCALE, e.get(Keys.SCALE), Keys.BY, Util.str(e, Keys.BY_NAME), Keys.AT, Util.str(e, Keys.AT), "invalid", Util.truthy(e, "invalid") ? true : null));
    }

    private static AutopilotTools.Out scores(String kind, String id) throws IOException {
        if (!List.of("images", "audio", "videos").contains(kind)) return AutopilotTools.Out.err("kind is images, audio or videos.");
        for (Map<String, Object> x : Util.maps(Util.map(AutopilotTools.api("GET", null, "state").body()).get(kind))) if (Util.str(x, Keys.ID).equals(id)) {
            List<Map<String, Object>> all = Util.maps(x.get(Keys.ACCURACY));
            if (all.isEmpty()) return AutopilotTools.Out.ok("“" + Util.str(x, Keys.NAME) + "” has no score yet.");
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> e : all) { Map<String, Object> b = new LinkedHashMap<>(brief(e)); b.put(AutopilotKeys.ANSWER, Util.cut(Util.str(e, Keys.OUTPUT), 300)); out.add(b); }
            return AutopilotTools.Out.ok(AutopilotTools.json(Util.obj(Keys.NAME, Util.str(x, Keys.NAME), Keys.ACCURACY, out)));
        }
        return AutopilotTools.Out.err("No " + kind + " item " + id + ". search_catalog finds them.");
    }

    private static AutopilotTools.Out scorers() throws IOException {
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        List<Object> mac = new ArrayList<>(), web = new ArrayList<>();
        for (Map<String, Object> m : Util.maps(st.get(Keys.LOCAL_MODELS))) if (Util.str(m, Keys.ROLE).equals("score")) mac.add(Util.clean(Util.obj(Keys.VIA, Util.str(m, Keys.ID), Keys.NAME, Util.str(m, Keys.NAME))));
        for (var e : SiteData.allSites().entrySet()) if ("scoring".equals(Config.siteKind(e.getValue()))) web.add(Util.obj(Keys.VIA, e.getKey(), Keys.NAME, Util.str(e.getValue(), Keys.NAME), AutopilotKeys.SCORES, Config.siteMedia(e.getValue())));
        return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(Util.obj(AutopilotKeys.ON_THIS_MAC, mac, AutopilotKeys.WEBSITES_THE_OWNER_RUNS, web)), Map.of()));
    }

    /** (2026-12-09, found testing: a model couldn't see the 3D character it had asked to save, so it guessed ids) */
    private static AutopilotTools.Out waitJobs(AutopilotContext ctx) {
        if (ctx == null) return AutopilotTools.Out.err("No chat.");
        long until = System.currentTimeMillis() + ctx.waitMs();
        while (true) {
            List<Object> jobs = new ArrayList<>();
            boolean open = false;
            synchronized (AutopilotData.LOCK) {
                for (Map<String, Object> j : Util.maps(ctx.c.get(AutopilotKeys.PAGE_JOBS))) {
                    String st = Util.str(j, Keys.STATE);
                    if (!List.of("done", "failed").contains(st)) open = true;
                    jobs.add(Util.clean(Util.obj(Keys.TITLE, Util.str(j, Keys.TITLE), Keys.KIND, Util.str(j, Keys.KIND), Keys.STATE, st.isBlank() ? "waiting" : st,
                            Keys.PICTURE, Util.str(Util.map(j.get(AutopilotKeys.REPORT)), Keys.IMAGE), Keys.VIDEO, Util.map(j.get(AutopilotKeys.REPORT)).get(Keys.VIDEO), Keys.MADE, Util.map(j.get(AutopilotKeys.REPORT)).get(Keys.MADE), Keys.FAILED, Util.map(j.get(AutopilotKeys.REPORT)).get(Keys.FAILED))));
                }
            }
            if (jobs.isEmpty()) return AutopilotTools.Out.ok("This chat has no page jobs.");
            java.util.Collections.reverse(jobs);   // newest first (found testing: an old failed build led the list)
            boolean pics = jobs.stream().map(j -> PageJobKind.of(Util.str(Util.map(j), Keys.KIND))).anyMatch(k -> k != null && k.picture());
            if (!open) return AutopilotTools.Out.ok(AutopilotTools.json(Util.obj(Keys.JOBS, jobs)) + (pics ? "\nA saved picture (a 3D thing's is its poster) can be looked at with look_at_picture." : "\nbuild_status says how a build went, scene by scene."));
            if (System.currentTimeMillis() > until || AutopilotSpending.stopping(ctx.c))
                return AutopilotTools.Out.ok(AutopilotTools.json(Util.obj(Keys.JOBS, jobs)) + "\nStill going after " + (ctx.waitMs() < 60_000 ? ctx.waitMs() / 1000 + " seconds" : "five minutes") + "; call again to wait longer.");
            try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return AutopilotTools.Out.err("Interrupted."); }
        }
    }

    private static AutopilotTools.Out overview() throws IOException {
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        List<Object> projects = new ArrayList<>();
        for (Map<String, Object> p : Util.maps(st.get(Keys.PROJECTS))) {
            List<Object> vids = new ArrayList<>();
            for (Map<String, Object> r : Util.maps(st.get(Keys.REELS))) if (Util.str(r, Keys.PROJECT_ID).equals(Util.str(p, Keys.ID)))
                vids.add(Util.obj(Keys.ID, Util.str(r, Keys.ID), Keys.TITLE, Util.str(r, Keys.TITLE), Keys.STAGE, Util.str(r, Keys.STAGE), Keys.SCENES, (long) Util.list(r.get(Keys.CLIPS)).size(), Keys.BUILT, Util.truthy(r, Keys.FINAL)));
            List<Object> voices = new ArrayList<>();
            for (Map<String, Object> v : Util.maps(p.get(Keys.VOICES))) voices.add(Util.str(v, Keys.NAME));
            projects.add(Util.clean(Util.obj(Keys.ID, Util.str(p, Keys.ID), Keys.NAME, Util.str(p, Keys.NAME), AutopilotKeys.TOPIC, Util.cut(Util.str(p, AutopilotKeys.TOPIC), 200), Keys.SITE, Util.str(p, Keys.SITE), Keys.VOICES, voices, Keys.VIDEOS, vids)));
        }
        Map<String, Object> out = Util.obj(Keys.PROJECTS, projects, Keys.CATALOG, Util.obj(Keys.IMAGES, (long) Util.list(st.get(Keys.IMAGES)).size(), Keys.AUDIO, (long) Util.list(st.get(Keys.AUDIO)).size(), Keys.VIDEOS, (long) Util.list(st.get(Keys.VIDEOS)).size()));
        return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(out), Map.of()));
    }

    private static AutopilotTools.Out openProject(String pid) throws IOException {
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        for (Map<String, Object> p : Util.maps(st.get(Keys.PROJECTS))) if (Util.str(p, Keys.ID).equals(pid)) {
            Map<String, Object> o = new LinkedHashMap<>(p);
            List<Object> vids = new ArrayList<>();
            for (Map<String, Object> r : Util.maps(st.get(Keys.REELS))) if (Util.str(r, Keys.PROJECT_ID).equals(pid)) vids.add(Util.obj(Keys.ID, Util.str(r, Keys.ID), Keys.TITLE, Util.str(r, Keys.TITLE), Keys.STAGE, Util.str(r, Keys.STAGE)));
            o.put(Keys.VIDEOS, vids);
            o.put("card_ids", AutopilotCardIds.projectCards(pid));   // (2026-12-15) name: card id, for a scene's images
            String own = AutopilotResources.projectInstructions(pid);   // (2026-12-09, owner) its own rules and style picks: follow them for this project
            if (!own.isBlank()) o.put(AutopilotKeys.PROJECT_INSTRUCTIONS, own);
            return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(o), Map.of()));
        }
        return AutopilotTools.Out.err("No project " + pid + ". studio_overview lists them.");
    }

    /** pick_best_match's descriptions: a list, or one text with the descriptions on lines of their own or between | (commas stay in a description). */
    static List<String> strs(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) { for (Object o : l) if (o != null && !String.valueOf(o).isBlank()) out.add(String.valueOf(o).strip()); }
        else if (v != null) for (String t : String.valueOf(v).split("[|\\n]")) if (!t.isBlank()) out.add(t.strip());
        return out;
    }

    /** tags as a list: an array, or one string with commas (models send both). */
    static List<String> tagList(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) { for (Object o : l) if (!String.valueOf(o).isBlank()) out.add(String.valueOf(o).trim()); }
        else if (v != null) for (String t : String.valueOf(v).split(",")) if (!t.isBlank()) out.add(t.trim());
        return out;
    }

    private static List<String> kinds(String kind) {
        List<String> out = new ArrayList<>();
        for (String k : List.of("images", "audio", "videos")) if (kind.isBlank() || kind.equals(k) || (kind.equals("image") && k.equals("images")) || (kind.equals("video") && k.equals("videos"))) out.add(k);
        return out;
    }

    /** (2026-12-09, found testing: "hanuman bheem bhima" found nothing, so the model searched ten times) any word counts, best
     *  first; (2026-12-12) whole words with plurals, tags (all must match), match all, variants' tags and descriptions. */
    private static AutopilotTools.Out search(String query, String kind, List<String> tags, String match, String videoId, Double min, String formula) throws IOException {
        AutopilotAccuracyAdvice.Choice choice = AutopilotAccuracyAdvice.Choice.load();
        long low = 0;
        List<String> words = AutopilotCatalogMatch.words(query);
        if (words.isEmpty() && tags.isEmpty()) return AutopilotTools.Out.err("Give words (query), tags, or both. catalog_tags lists the tags.");
        boolean all = "all".equals(match);
        // (2026-12-24, found testing: "img-bc885e img-b9e6a7" was searched by meaning and answered with a lab bench) ids find exactly those items
        List<String> ids = List.of(query.strip().split("[\\s,]+"));
        boolean byId = !query.isBlank() && ids.stream().allMatch(w -> w.matches("(img|aud|vid)-[a-z0-9]{4,20}"));
        // (2026-12-13) by meaning when the studio can (not with match all, which asks for every word); else by words
        Map<String, List<Map<String, Object>>> meaning = all || byId ? null : AutopilotMeaningSearch.ranked(query, kind);
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        if (kinds(kind).equals(List.of("videos"))) {   // (2026-12-27, owner) the Video library shows 3D scenes, kept as pictures: they are found among the videos too
            List<Object> both = new ArrayList<>(Util.maps(st.get(Keys.VIDEOS)));
            for (Map<String, Object> x : Util.maps(st.get(Keys.IMAGES))) if (pixelstudios.catalog.CatalogSearch.isScene(x)) both.add(x);
            st = new LinkedHashMap<>(st);
            st.put(Keys.VIDEOS, both);
            if (meaning != null) meaning = AutopilotMeaningSearch.asVideos(meaning);
        }
        if (meaning != null && AutopilotMeaningSearch.none(meaning, st, kinds(kind), tags)) meaning = null;   // nothing close has the tags: by words
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : kinds(kind)) {
            List<Object> hits = new ArrayList<>();
            List<Map<String, Object>> ranked = new ArrayList<>();
            if (byId) {
                for (String id : ids) for (Map<String, Object> x : Util.maps(st.get(k))) if (Util.str(x, Keys.ID).equals(id)) ranked.add(x);
            } else if (meaning != null) {
                for (Map<String, Object> x : AutopilotMeaningSearch.items(meaning.getOrDefault(k, List.of()), Util.maps(st.get(k)))) if (AutopilotCatalogMatch.hasTags(x, tags)) ranked.add(x);
            } else {
                for (Map<String, Object> x : Util.maps(st.get(k))) {
                    if (Util.truthy(x, Keys.HIDDEN) || !AutopilotCatalogMatch.hasTags(x, tags)) continue;
                    if (!words.isEmpty() && (all ? AutopilotCatalogMatch.hits(x, words) < words.size() : AutopilotCatalogMatch.score(x, words) == 0)) continue;
                    ranked.add(x);
                }
                ranked.sort((p, q) -> AutopilotCatalogMatch.score(q, words) - AutopilotCatalogMatch.score(p, words));
            }
            for (Map<String, Object> x : ranked) {
                Double acc = AutopilotAccuracyAdvice.value(x, formula, choice);   // (2026-12-17, owner) accuracy: a minimum, and the owner's use / review / create
                if (min != null && acc != null && acc < min) continue;
                String advice = AutopilotAccuracyAdvice.advice(acc, choice);
                if (choice.on() && advice.equals("create")) { low++; continue; }
                // (2026-12-09, found testing) the movable parts themselves (what movements can move), 3D models marked; no empty fields
                Map<String, Object> h = new java.util.LinkedHashMap<>(Util.obj(Keys.ID, Util.str(x, Keys.ID), Keys.NAME, Util.str(x, Keys.NAME)));
                if (meaning != null) AutopilotMeaningSearch.mark(h, meaning.get(k));
                if (!Util.str(x, Keys.DESCRIPTION).isBlank()) h.put(Keys.DESCRIPTION, Util.cut(Util.str(x, Keys.DESCRIPTION), 200));
                if (!Util.list(x.get(Keys.TAGS)).isEmpty()) h.put(Keys.TAGS, x.get(Keys.TAGS));
                if (!Util.list(x.get(Keys.RIG)).isEmpty()) h.put(AutopilotKeys.MOVABLE_PARTS, x.get(Keys.RIG));
                if (Util.truthy(x, Keys.MODEL)) h.put("3d", true);
                boolean scene = pixelstudios.catalog.CatalogSearch.isScene(x);
                if (scene) h.put("3d_scene", "plays behind a scene: use its id as the scene's place, like a picture");
                if (k.equals("images") && AutopilotDocumentFixes.icon(x)) h.put(Keys.ICON, "emoji-like: the owner doesn't want these in videos");
                if (k.equals("images") && AutopilotDocumentFixes.broken(x)) h.put("broken", "its drawing comes out as a black shape: don't use it as it is");
                if (x.get(Keys.DURATION) != null) h.put(Keys.DURATION, x.get(Keys.DURATION));
                if (!Util.maps(x.get(Keys.ACCURACY)).isEmpty()) h.put(Keys.ACCURACY, brief(Util.maps(x.get(Keys.ACCURACY)).get(0)));   // (2026-12-10, owner) its latest score
                if (acc != null) h.put("accuracy_score", acc);
                if (choice.on()) h.put(AutopilotKeys.ADVICE, advice);
                if (!Util.list(x.get("sources")).isEmpty()) h.put("sources", x.get("sources"));
                // (2026-12-17, owner) variants with their details, and the one the words match best
                List<Object> vs = new ArrayList<>();
                String bestVariant = "";
                int bestHits = 0;
                for (Map<String, Object> v : Util.maps(x.get(Keys.VARIANTS))) {
                    Map<String, Object> vo = new LinkedHashMap<>(Util.obj(Keys.ID, Util.str(v, Keys.ID), Keys.NAME, Util.str(v, Keys.NAME)));
                    if (!Util.str(v, Keys.DESCRIPTION).isBlank()) vo.put(Keys.DESCRIPTION, Util.cut(Util.str(v, Keys.DESCRIPTION), 160));
                    if (!Util.list(v.get(Keys.TAGS)).isEmpty()) vo.put(Keys.TAGS, v.get(Keys.TAGS));
                    vs.add(vo);
                    String vt = (Util.str(v, Keys.NAME) + " " + Util.str(v, Keys.DESCRIPTION) + " " + Util.list(v.get(Keys.TAGS))).toLowerCase(java.util.Locale.ROOT);
                    int n = (int) words.stream().filter(vt::contains).count();
                    if (n > bestHits) { bestHits = n; bestVariant = Util.str(v, Keys.NAME); }
                }
                if (!vs.isEmpty()) h.put(Keys.VARIANTS, vs);
                if (!bestVariant.isEmpty()) h.put("variant", bestVariant);
                if (k.equals("images") || scene) {   // (2026-12-15) the card id a scene's images take, or (2026-12-17) the exact call that makes it a card
                    String card = AutopilotCardIds.cardHint(Util.str(x, Keys.ID), Util.str(x, Keys.NAME), videoId);
                    if (!card.isEmpty()) h.put("card", card);
                }
                hits.add(h);
                if (hits.size() >= 25) break;
            }
            out.put(k, hits);
            if (ranked.size() > hits.size()) out.put(k + "_more", (long) (ranked.size() - hits.size()) + " more match: add words or tags to narrow it");
        }
        String head = (meaning != null ? AutopilotMeaningSearch.header(out) : "") + (choice.on() ? AutopilotAccuracyAdvice.header(choice) : "")
                + (low > 0 ? low + " more matched but scored below " + (long) choice.review() + ": make a new one if nothing here fits.\n" : "");
        // (2026-12-09, found testing: a model searched the Catalog for a project's name five times, getting {} each time)
        if (low > 0 && out.values().stream().filter(v -> v instanceof List<?>).allMatch(v -> Util.list(v).isEmpty())) return AutopilotTools.Out.ok(head + "Nothing that matches scored well enough to use: make a new one.");
        if (out.values().stream().allMatch(v -> Util.list(v).isEmpty()))
            return AutopilotTools.Out.ok("Nothing in the Catalog matches “" + query + "”" + (tags.isEmpty() ? "" : " tagged " + tags) + (kind.isBlank() ? "" : " (" + kind + ")")
                    + (tags.isEmpty() ? "" : ". Tags must match whole tags: catalog_tags lists them; try fewer tags")
                    + ". The Catalog holds pictures, sounds and videos only: projects and their videos are in studio_overview and open_project. Try other words, or make it new.");
        return AutopilotTools.Out.ok(head + AutopilotTools.part(AutopilotTools.json(out), Map.of()));
    }

    /** (2026-12-12) every tag in the Catalog with its count, most used first. */
    private static AutopilotTools.Out tags(String kind) throws IOException {
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : kinds(kind)) {
            Map<String, Long> n = new java.util.HashMap<>();
            for (Map<String, Object> x : Util.maps(st.get(k))) if (!Util.truthy(x, Keys.HIDDEN)) for (String t : AutopilotCatalogMatch.tags(x)) n.merge(t, 1L, Long::sum);
            if (k.equals("videos")) for (Map<String, Object> x : Util.maps(st.get(Keys.IMAGES))) if (pixelstudios.catalog.CatalogSearch.isScene(x) && !Util.truthy(x, Keys.HIDDEN)) for (String t : AutopilotCatalogMatch.tags(x)) n.merge(t, 1L, Long::sum);   // (the Video library shows them)
            List<Map.Entry<String, Long>> es = new ArrayList<>(n.entrySet());
            es.sort((p, q) -> !p.getValue().equals(q.getValue()) ? Long.compare(q.getValue(), p.getValue()) : p.getKey().compareTo(q.getKey()));
            Map<String, Object> m = new LinkedHashMap<>();
            for (Map.Entry<String, Long> e : es) { if (m.size() >= 300) break; m.put(e.getKey(), e.getValue()); }
            out.put(k, m);
        }
        return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(out), Map.of()) + "\nSearch by tags with search_catalog {tags: [...]} (all must match), with or without words.");
    }
}
