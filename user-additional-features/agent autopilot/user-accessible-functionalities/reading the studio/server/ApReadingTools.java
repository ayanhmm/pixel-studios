package pixelstudios.addons.autopilot.reading;

import pixelstudios.store.SiteData;
import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.ApChat;
import pixelstudios.addons.autopilot.ApData;
import pixelstudios.addons.autopilot.ApTools;
import pixelstudios.addons.autopilot.chat.ApSpending;
import pixelstudios.addons.autopilot.tools.ApDocFixes;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auto-pilot: reading the studio (2026-12-09, Ayan). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApReadingTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("studio_overview", "reading", "The studio now: each project (id, name, topic, its site, voices) and its videos (id, title, stage, scene count), and how much is in the Catalog. Start here.", ApTools.schema()),
        new ApTools.Tool("open_video", "reading", "One video as its whole video document (the JSON the importer takes). Long: pass part to read the rest.", ApTools.schema("video_id", "string", "The video's id", true, "part", "integer", "Which part of a long answer (1, 2…)", false)),
        new ApTools.Tool("open_project", "reading", "One project's settings, voices, images (cards), videos, and its own instructions and creation style (project_instructions: follow them for this project; where they differ from the owner's general instructions, the project's win).", ApTools.schema("project_id", "string", "The project's id", true)),
        new ApTools.Tool("search_catalog", "reading", "Search the Catalog by words: images (characters, places, things, with variants), audio, videos. Reuse what's there before asking for new pictures, but look at a found picture (look_at_picture) before you rely on it matching what was asked; when the owner asks for a new one, make it.", ApTools.schema("query", "string", "Words to look for", true, "kind", "string", "images, audio or videos (all when left out)", false)),
        new ApTools.Tool("list_scorers", "reading", "The scorers that can give a Catalog item an accuracy score (how well the file matches its words): models on this Mac (score_catalog_item runs them) and scoring websites (the owner runs those and gives you their answer).", ApTools.schema()),
        new ApTools.Tool("accuracy_scores", "reading", "All the accuracy scores kept for one Catalog item (newest first, at most 10): who scored it, when, the score and the scorer's answer.", ApTools.schema("kind", "string", "images, audio or videos", true, "id", "string", "The item's id", true)),
        new ApTools.Tool("studio_resources", "reading", "Everything a video can use, in short lines: templates and blocks, a project's voice cards and cards, voice emotions, movements, movable aspects, Catalog pictures (3D, rigged, variants), sounds and music, background videos, watermarks, generators, models on this Mac. The writing model gets the same list.", ApTools.schema("project_id", "string", "A project, for its voice cards and cards (optional)", false, "part", "integer", "Which part of a long answer", false)),
        new ApTools.Tool("build_status", "reading", "How a video's build is going or went.", ApTools.schema("video_id", "string", "The video's id", true)),
        new ApTools.Tool("wait_for_page_jobs", "reading", "Wait (up to 5 minutes) for this chat's page jobs (a build, a 3D character being saved) to finish, and get what each made: a saved 3D character's picture id, to look at.", ApTools.schema()));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) {
        return switch (name) {
            case "studio_overview" -> "Looked at the studio";
            case "open_video" -> "Opened video " + U.str(a, "video_id");
            case "open_project" -> "Opened project " + U.str(a, "project_id");
            case "search_catalog" -> "Searched the Catalog for “" + U.cut(U.str(a, "query"), 60) + "”";
            case "build_status" -> "Checked the build of " + U.str(a, "video_id");
            case "studio_resources" -> "Read the studio's resources";
            case "list_scorers" -> "Read the scorers";
            case "accuracy_scores" -> "Read the scores of " + U.str(a, "id");
            case "wait_for_page_jobs" -> "Waited for the page jobs";
            default -> null;
        };
    }

    @Override public ApTools.Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException {
        return switch (name) {
            case "studio_overview" -> overview();
            case "list_scorers" -> scorers();
            case "accuracy_scores" -> scores(U.str(a, "kind"), U.str(a, "id"));
            case "wait_for_page_jobs" -> waitJobs(ctx);
            case "studio_resources" -> ApTools.Out.ok(ApTools.part(ApResources.studioResources(U.str(a, "project_id")), a));
            case "open_video" -> {
                Resp r = ApTools.api("GET", null, "reels", U.str(a, "video_id"), "export");
                yield r.status() == 200 ? ApTools.Out.ok(ApTools.part(ApTools.json(r.body()), a)) : ApTools.Out.err(ApTools.bad(r));
            }
            case "open_project" -> openProject(U.str(a, "project_id"));
            case "search_catalog" -> search(U.str(a, "query"), U.str(a, "kind"));
            case "build_status" -> {
                Resp r = ApTools.api("GET", null, "reels", U.str(a, "video_id"), "progress");
                yield r.status() == 200 ? ApTools.Out.ok(ApTools.json(r.body())) : ApTools.Out.err(ApTools.bad(r));
            }
            default -> ApTools.Out.err("No tool " + name);
        };
    }

    private static Map<String, Object> brief(Map<String, Object> e) {
        return U.clean(U.obj("score", e.get("score"), "scale", e.get("scale"), "by", U.str(e, "by_name"), "at", U.str(e, "at")));
    }

    private static ApTools.Out scores(String kind, String id) throws IOException {
        if (!List.of("images", "audio", "videos").contains(kind)) return ApTools.Out.err("kind is images, audio or videos.");
        for (Map<String, Object> x : U.maps(U.map(ApTools.api("GET", null, "state").body()).get(kind))) if (U.str(x, "id").equals(id)) {
            List<Map<String, Object>> all = U.maps(x.get("accuracy"));
            if (all.isEmpty()) return ApTools.Out.ok("“" + U.str(x, "name") + "” has no score yet.");
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> e : all) { Map<String, Object> b = new LinkedHashMap<>(brief(e)); b.put("answer", U.cut(U.str(e, "output"), 300)); out.add(b); }
            return ApTools.Out.ok(ApTools.json(U.obj("name", U.str(x, "name"), "accuracy", out)));
        }
        return ApTools.Out.err("No " + kind + " item " + id + ". search_catalog finds them.");
    }

    private static ApTools.Out scorers() throws IOException {
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        List<Object> mac = new ArrayList<>(), web = new ArrayList<>();
        for (Map<String, Object> m : U.maps(st.get("local_models"))) if (U.str(m, "role").equals("score")) mac.add(U.clean(U.obj("via", U.str(m, "id"), "name", U.str(m, "name"))));
        for (var e : SiteData.allSites().entrySet()) if ("scoring".equals(Config.siteKind(e.getValue()))) web.add(U.obj("via", e.getKey(), "name", U.str(e.getValue(), "name"), "scores", Config.siteMedia(e.getValue())));
        return ApTools.Out.ok(ApTools.part(ApTools.json(U.obj("on_this_mac", mac, "websites_the_owner_runs", web)), Map.of()));
    }

    /** (2026-12-09, found testing: a model couldn't see the 3D character it had asked to save, so it guessed ids) */
    private static ApTools.Out waitJobs(ApChat.Ctx ctx) {
        if (ctx == null) return ApTools.Out.err("No chat.");
        long until = System.currentTimeMillis() + 5 * 60_000L;
        while (true) {
            List<Object> jobs = new ArrayList<>();
            boolean open = false;
            synchronized (ApData.LOCK) {
                for (Map<String, Object> j : U.maps(ctx.c.get("page_jobs"))) {
                    String st = U.str(j, "state");
                    if (!List.of("done", "failed").contains(st)) open = true;
                    jobs.add(U.clean(U.obj("title", U.str(j, "title"), "kind", U.str(j, "kind"), "state", st.isBlank() ? "waiting" : st,
                            "picture", U.str(U.map(j.get("report")), "image"), "failed", U.map(j.get("report")).get("failed"))));
                }
            }
            if (jobs.isEmpty()) return ApTools.Out.ok("This chat has no page jobs.");
            java.util.Collections.reverse(jobs);   // newest first (found testing: an old failed build led the list)
            boolean c3 = jobs.stream().anyMatch(j -> "character3d".equals(U.str(U.map(j), "kind")));
            if (!open) return ApTools.Out.ok(ApTools.json(U.obj("jobs", jobs)) + (c3 ? "\nA saved 3D character's picture (its poster) can be looked at with look_at_picture." : "\nbuild_status says how a build went, scene by scene."));
            if (System.currentTimeMillis() > until || ApSpending.stopping(ctx.c))
                return ApTools.Out.ok(ApTools.json(U.obj("jobs", jobs)) + "\nStill going after five minutes; call again to wait longer.");
            try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return ApTools.Out.err("Interrupted."); }
        }
    }

    private static ApTools.Out overview() throws IOException {
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        List<Object> projects = new ArrayList<>();
        for (Map<String, Object> p : U.maps(st.get("projects"))) {
            List<Object> vids = new ArrayList<>();
            for (Map<String, Object> r : U.maps(st.get("reels"))) if (U.str(r, "project_id").equals(U.str(p, "id")))
                vids.add(U.obj("id", U.str(r, "id"), "title", U.str(r, "title"), "stage", U.str(r, "stage"), "scenes", (long) U.list(r.get("clips")).size(), "built", U.truthy(r, "final")));
            List<Object> voices = new ArrayList<>();
            for (Map<String, Object> v : U.maps(p.get("voices"))) voices.add(U.str(v, "name"));
            projects.add(U.clean(U.obj("id", U.str(p, "id"), "name", U.str(p, "name"), "topic", U.cut(U.str(p, "topic"), 200), "site", U.str(p, "site"), "voices", voices, "videos", vids)));
        }
        Map<String, Object> out = U.obj("projects", projects, "catalog", U.obj("images", (long) U.list(st.get("images")).size(), "audio", (long) U.list(st.get("audio")).size(), "videos", (long) U.list(st.get("videos")).size()));
        return ApTools.Out.ok(ApTools.part(ApTools.json(out), Map.of()));
    }

    private static ApTools.Out openProject(String pid) throws IOException {
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        for (Map<String, Object> p : U.maps(st.get("projects"))) if (U.str(p, "id").equals(pid)) {
            Map<String, Object> o = new LinkedHashMap<>(p);
            List<Object> vids = new ArrayList<>();
            for (Map<String, Object> r : U.maps(st.get("reels"))) if (U.str(r, "project_id").equals(pid)) vids.add(U.obj("id", U.str(r, "id"), "title", U.str(r, "title"), "stage", U.str(r, "stage")));
            o.put("videos", vids);
            String own = ApResources.projectInstructions(pid);   // (2026-12-09, Ayan) its own rules and style picks: follow them for this project
            if (!own.isBlank()) o.put("project_instructions", own);
            return ApTools.Out.ok(ApTools.part(ApTools.json(o), Map.of()));
        }
        return ApTools.Out.err("No project " + pid + ". studio_overview lists them.");
    }

    /** (2026-12-09, found testing: "hanuman bheem bhima" found nothing, so the model searched ten times) any word counts;
     *  a word in the name counts twice; best first. */
    private static int score(Map<String, Object> x, List<String> words) {
        String name = U.str(x, "name").toLowerCase(Locale.ROOT);
        StringBuilder vs = new StringBuilder();
        for (Map<String, Object> v : U.maps(x.get("variants"))) vs.append(' ').append(U.str(v, "name"));
        String hay = (U.str(x, "description") + " " + U.str(x, "tags") + " " + U.str(x, "aliases") + " " + U.str(x, "variant_name") + vs).toLowerCase(Locale.ROOT);
        int n = 0;
        for (String w : words) n += name.contains(w) ? 2 : hay.contains(w) ? 1 : 0;
        return n;
    }

    private static ApTools.Out search(String query, String kind) throws IOException {
        List<String> words = new ArrayList<>();
        for (String w : query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}-]+")) if (w.length() > 1) words.add(w);
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("images", "audio", "videos")) {
            if (!kind.isBlank() && !kind.equals(k) && !(kind.equals("image") && k.equals("images"))) continue;
            List<Object> hits = new ArrayList<>();
            List<Map<String, Object>> ranked = new ArrayList<>();
            for (Map<String, Object> x : U.maps(st.get(k))) if (!U.truthy(x, "hidden") && (words.isEmpty() || score(x, words) > 0)) ranked.add(x);
            ranked.sort((p, q) -> score(q, words) - score(p, words));
            for (Map<String, Object> x : ranked) {
                // (2026-12-09, found testing) the movable parts themselves (what movements can move), 3D models marked; no empty fields
                Map<String, Object> h = new java.util.LinkedHashMap<>(U.obj("id", U.str(x, "id"), "name", U.str(x, "name")));
                if (!U.str(x, "description").isBlank()) h.put("description", U.cut(U.str(x, "description"), 200));
                if (!U.list(x.get("tags")).isEmpty()) h.put("tags", x.get("tags"));
                if (!U.list(x.get("rig")).isEmpty()) h.put("movable_parts", x.get("rig"));
                if (U.truthy(x, "model")) h.put("3d", true);
                if (k.equals("images") && ApDocFixes.icon(x)) h.put("icon", "emoji-like: the owner doesn't want these in videos");
                if (x.get("duration") != null) h.put("duration", x.get("duration"));
                if (!U.maps(x.get("accuracy")).isEmpty()) h.put("accuracy", brief(U.maps(x.get("accuracy")).get(0)));   // (2026-12-10, Ayan) its latest score
                List<Object> vs = new ArrayList<>();
                for (Map<String, Object> v : U.maps(x.get("variants"))) vs.add(U.str(v, "name"));
                if (!vs.isEmpty()) h.put("variants", vs);
                hits.add(h);
                if (hits.size() >= 25) break;
            }
            out.put(k, hits);
        }
        // (2026-12-09, found testing: a model searched the Catalog for a project's name five times, getting {} each time)
        if (out.values().stream().allMatch(v -> U.list(v).isEmpty()))
            return ApTools.Out.ok("Nothing in the Catalog matches “" + query + "”" + (kind.isBlank() ? "" : " (" + kind + ")")
                    + ". The Catalog holds pictures, sounds and videos only: projects and their videos are in studio_overview and open_project. Try other words, or make it new.");
        return ApTools.Out.ok(ApTools.part(ApTools.json(out), Map.of()));
    }
}
