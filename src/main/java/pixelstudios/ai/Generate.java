package pixelstudios.ai;

import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generate: a card's file got from a prompt instead of picked by hand: a picture for a character, place or thing card
 * (a project's or video's Images), or a video for a video card (their Videos). The settings are on the card, {@code gen:
 * {prompt, via, tries (1–5, 2), on_fail: last | fail, score?: {via, threshold}, cutout?: {via} (characters and things),
 * result?}}, so one generation is used by every scene that names the card, in every video of the project.
 *
 * <p>{@code via} is something that works without a person: a search (Wikimedia Commons, Openverse images, LottieFiles;
 * Wikimedia Commons videos for a video), whose results are tried in order, or a picture model on this Mac (role image:
 * {@code POST /generate {prompt, width, height}} → a PNG, or JSON {images: [base64…]}), asked again for each try. With
 * {@code score}, each try is scored by a scorer on this Mac (role score) and kept only at or above the threshold; with
 * {@code cutout}, its background is removed first (a remover on this Mac). When no try passes: {@code last} keeps the
 * last one, {@code fail} stops (and Compile stops).
 *
 * <p>What's kept goes into the Catalog like any saved file (named as downloaded, with its source and licence), with the
 * prompt as its description and an alias, and the tags "auto generated" and the card's kind; the card is then linked to
 * it. Routes (outside the lock): {@code POST /reels/<rid>/images/<id>/generate}, {@code /projects/<pid>/images/<id>/generate},
 * {@code /reels/<rid>/videos/<id>/generate}, {@code /projects/<pid>/videos/<id>/generate}. A video's {@code gen_due} lists
 * the cards it needs that aren't made yet or whose settings changed (the page's Compile makes them first).
 */
public final class Generate {
    private Generate() {}

    /** Why a spec's options can't be used with its search, or null. */
    static String optionsError(String via, Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "Generate: options must be {name: value}";
        List<Object> defs = List.of();
        for (Map<String, Object> s : AddOns.searches()) if (U.str(s, "id").equals(via)) defs = U.list(s.get("options"));
        for (var e : U.map(v).entrySet()) {
            Map<String, Object> d = null;
            for (Object o : defs) if (U.str(U.map(o), "key").equals(e.getKey())) d = U.map(o);
            if (d == null) return "Generate: “" + e.getKey() + "” isn't an option of this search";
            String val = String.valueOf(e.getValue());
            switch (U.str(d, "type")) {
                case "select" -> { boolean ok = false; for (Object c : U.list(d.get("choices"))) if (String.valueOf(U.list(c).get(0)).equals(val)) ok = true; if (!ok) return "Generate: “" + val + "” isn't a choice for " + U.str(d, "label"); }
                case "number" -> { if (!val.isBlank() && !val.matches("\\d{1,5}(\\.\\d+)?")) return "Generate: " + U.str(d, "label") + " is a number"; }
                default -> { if (!(e.getValue() instanceof Boolean)) return "Generate: " + U.str(d, "label") + " is true or false"; }
            }
        }
        return null;
    }

    /** The search's query: the prompt, the slot's defaults, then the options picked. */
    static Map<String, String> query(String via, String prompt, String key, Map<String, Object> opts) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("q", prompt);
        AddOns.OpenApi api = AddOns.searching(via);
        if (api != null) q.putAll(api.starting(via, key));
        for (var e : opts.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Boolean b) { if (b) q.put(e.getKey(), "1"); else q.remove(e.getKey()); }
            else if (!String.valueOf(v).isBlank()) q.put(e.getKey(), String.valueOf(v));
        }
        if (api != null) q.putAll(api.fixed(via));
        return q;
    }

    /** What can generate or fetch, for the page: [{id, name, medium: image | video, kind: search | model, options}]. */
    public static List<Object> generators() {
        List<Object> out = new ArrayList<>();
        Map<String, Map<String, Object>> all = SiteData.allSites();
        for (Map<String, Object> x : AddOns.searches()) {
            Map<String, Object> site = all.get(U.str(x, "id"));
            if (site == null) continue;
            Map<String, Object> o = U.obj("id", x.get("id"), "name", U.str(site, "name"), "medium", x.get("medium"), "kind", "search");
            for (String k : List.of("things_only", "things_only_why", "options")) if (x.get(k) != null) o.put(k, x.get(k));
            out.add(o);
        }
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : LocalModels.ALL.values()) if (U.str(e, "role").equals("image")) out.add(U.obj("id", U.str(e, "id"), "name", U.str(e, "name"), "medium", "image", "kind", "model"));
        }
        return out;
    }

    static Map<String, Object> generator(String id) {
        for (Object o : generators()) if (U.str(U.map(o), "id").equals(id)) return U.map(o);
        return null;
    }

    static String medium(String key) { return key.equals("bg_video") ? "video" : "image"; }

    // ------------------------------------------------------------ checking and keeping a card's settings
    /** The slot word the search and the tags go by, for a card: place, characters.0, things.0, or bg_video (a video). */
    static String keyOf(String medium, String kind) {
        return medium.equals("video") ? "bg_video" : kind.equals("place") ? "place" : kind.equals("thing") ? "things.0" : "characters.0";
    }

    /** Why a card's generate settings can't be used, or null. medium: image | video; kind: the card's kind. */
    public static String specError(Object v, String medium, String kind) {
        if (!(v instanceof Map)) return "gen must be {prompt, via, …}";
        Map<String, Object> s = U.map(v);
        String prompt = U.str(s, "prompt").strip(), key = keyOf(medium, kind);
        if (prompt.isEmpty() || prompt.length() > 500) return "Generate: write a prompt (at most 500 characters)";
        Map<String, Object> g = generator(U.str(s, "via"));
        if (g == null || !U.str(g, "medium").equals(medium)) return "Generate: pick what gets it (" + (medium.equals("video") ? "a video search" : "a picture search or a picture model on this Mac") + ")";
        if (U.truthy(g, "things_only") && key.equals("place")) return "Generate: " + U.str(g, "things_only_why");
        if (s.get("tries") != null && (!(s.get("tries") instanceof Number n) || n.intValue() < 1 || n.intValue() > 5)) return "Generate: tries is 1 to 5";
        if (s.get("on_fail") != null && !List.of("last", "fail").contains(U.str(s, "on_fail"))) return "Generate: on_fail is last or fail";
        String badOpts = optionsError(U.str(s, "via"), s.get("options"));
        if (badOpts != null) return badOpts;
        if (s.get("score") != null) {
            Map<String, Object> sc = U.map(s.get("score"));
            Map<String, Object> m = LocalModels.ALL.get(U.str(sc, "via"));
            if (m == null || !U.str(m, "role").equals("score") || !Config.siteMedia(U.obj("kind", "scoring", "media", m.get("media"))).contains(medium))
                return "Generate: scoring needs a scorer on this Mac for " + (medium.equals("video") ? "videos" : "pictures");
            if (!(sc.get("threshold") instanceof Number)) return "Generate: give the score it must reach";
        }
        if (s.get("cutout") != null) {
            if (medium.equals("video") || key.equals("place")) return "Generate: only characters and things have their background removed";
            Map<String, Object> m = LocalModels.ALL.get(U.str(U.map(s.get("cutout")), "via"));
            if (m == null || !U.str(m, "role").equals("cutout")) return "Generate: removing the background needs a remover on this Mac";
        }
        return null;
    }

    public static Map<String, Object> cleanSpec(Object v, Map<String, Object> was) {
        Map<String, Object> s = U.map(v), c = new LinkedHashMap<>();
        c.put("prompt", U.str(s, "prompt").strip());
        c.put("via", U.str(s, "via"));
        c.put("tries", s.get("tries") == null ? 2L : ((Number) s.get("tries")).longValue());
        c.put("on_fail", s.get("on_fail") == null ? "last" : U.str(s, "on_fail"));
        if (s.get("score") != null) c.put("score", U.obj("via", U.str(U.map(s.get("score")), "via"), "threshold", U.num(U.map(s.get("score")), "threshold")));
        if (s.get("cutout") != null) c.put("cutout", U.obj("via", U.str(U.map(s.get("cutout")), "via")));
        if (s.get("options") instanceof Map<?, ?> o && !o.isEmpty()) c.put("options", new LinkedHashMap<>(U.map(o)));   // the search's own options
        if (was != null && was.get("result") != null) c.put("result", was.get("result"));   // what was made stays (made again when the settings changed)
        return c;
    }

    /** What settings ask for, as a short signature (their result left out). */
    static String sig(Map<String, Object> spec) {
        Map<String, Object> s = new LinkedHashMap<>(spec);
        s.remove("result");
        return Integer.toHexString(Json.write(s).hashCode());
    }

    /** A card with generate settings whose file is missing, or made from other settings. */
    public static boolean cardDue(Map<String, Object> card, String medium) {
        Map<String, Object> s = U.map(card.get("gen"));
        if (s.isEmpty()) return false;
        boolean have = medium.equals("video") ? Store.VIDEOS.containsKey(U.str(card, "video")) : U.truthy(card, "image");
        if (!have) return true;   // no file yet
        Map<String, Object> res = U.map(s.get("result"));   // a file of its own (picked, uploaded) is never replaced; one it generated is, when its settings changed
        String linked = medium.equals("video") ? U.str(card, "video") : U.str(card, "library");
        return !res.isEmpty() && U.str(res, "id").equals(linked) && !U.str(res, "sig").equals(sig(s));
    }

    /** The cards a video needs made first: its own that are due, and its project's that its scenes name and are due.
     *  [{owner: reel | project, list: images | videos, id, name}]. Under the lock. */
    public static List<Object> dueFor(Map<String, Object> reel) {
        List<Object> out = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        java.util.Set<String> named = new java.util.HashSet<>();
        for (Map<String, Object> c : U.maps(reel.get("clips"))) {
            Map<String, Object> pics = U.map(c.get("images"));
            named.add(U.str(pics, "place"));
            for (Object o : U.list(pics.get("characters"))) named.add(String.valueOf(o));
            for (Object o : U.list(pics.get("things"))) named.add(String.valueOf(o));
            for (Object o : U.list(c.get("image_refs"))) named.add(String.valueOf(o));
            named.add(U.str(U.map(c.get("bg")), "video"));
        }
        for (String[] l : new String[][]{{"images", "image"}, {"videos", "video"}}) {
            for (Map<String, Object> x : l[0].equals("videos") ? Cards.videos(reel) : U.maps(reel.get("images")))
                if (cardDue(x, l[1])) out.add(U.obj("owner", "reel", "list", l[0], "id", U.str(x, "id"), "name", U.str(x, "name")));
            if (project != null) for (Map<String, Object> x : l[0].equals("videos") ? Cards.videos(project) : U.maps(project.get("images")))
                if (named.contains(U.str(x, "id")) && cardDue(x, l[1])) out.add(U.obj("owner", "project", "list", l[0], "id", U.str(x, "id"), "name", U.str(x, "name")));
        }
        return out;
    }

    // ------------------------------------------------------------ making one

    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 5 || !List.of("reels", "projects").contains(p.get(0)) || !List.of("images", "videos").contains(p.get(2)) || !p.get(4).equals("generate") || !q.method().equals("POST")) return null;
        boolean isReel = p.get(0).equals("reels"), video = p.get(2).equals("videos");
        Map<String, Object> owner, card, spec;
        synchronized (Store.LOCK) {
            owner = isReel ? Store.REELS.get(p.get(1)) : Store.PROJECTS.get(p.get(1));
            if (owner == null) return Resp.err(404, isReel ? "Reel not found" : "No such project.");
            card = null;
            for (Map<String, Object> x : video ? Cards.videos(owner) : U.maps(owner.get("images"))) if (U.str(x, "id").equals(p.get(3))) card = x;
            if (card == null) return Resp.err(404, "No such card.");
            spec = U.map(card.get("gen"));
            if (spec.isEmpty()) return Resp.err(400, "“" + U.str(card, "name") + "” has nothing to generate: give it a prompt first.");
            spec = new LinkedHashMap<>(spec);
        }
        List<Path> temps = new ArrayList<>();
        try {
            return GenerateRun.run(owner, isReel, card, video ? "bg_video" : keyOf("image", U.str(card, "kind")), spec, temps);
        } catch (IOException | RuntimeException e) {
            return Resp.err(502, "Generating “" + U.str(card, "name") + "” didn't work: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resp.err(500, "Interrupted");
        } finally {
            for (Path t : temps) U.deleteQuietly(t);
        }
    }







}
