package pixelstudios.ai;

import pixelstudios.util.Computer;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.SiteData;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Cards;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generate: a card's file got from a prompt instead of picked by hand: a picture for a character, place or thing card
 * (a project's or video's Images), or a video for a video card (their Videos). The settings are on the card, {@code gen:
 * {prompt, via, tries (1–5, 2), on_fail: last | fail, score?: {via, threshold}, cutout?: {via, clean?} (characters and things; clean: cleaned up after removal, 2026-12-29),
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
        for (Map<String, Object> s : AddOns.searches()) if (Util.str(s, Keys.ID).equals(via)) defs = Util.list(s.get(Keys.OPTIONS));
        for (var e : Util.map(v).entrySet()) {
            Map<String, Object> d = null;
            for (Object o : defs) if (Util.str(Util.map(o), Keys.KEY).equals(e.getKey())) d = Util.map(o);
            if (d == null) return "Generate: “" + e.getKey() + "” isn't an option of this search";
            String val = String.valueOf(e.getValue());
            switch (Util.str(d, Keys.TYPE)) {
                case "select" -> { boolean ok = false; for (Object c : Util.list(d.get(Keys.CHOICES))) if (String.valueOf(Util.list(c).get(0)).equals(val)) ok = true; if (!ok) return "Generate: “" + val + "” isn't a choice for " + Util.str(d, Keys.LABEL); }
                case "number" -> { if (!val.isBlank() && !val.matches("\\d{1,5}(\\.\\d+)?")) return "Generate: " + Util.str(d, Keys.LABEL) + " is a number"; }
                default -> { if (!(e.getValue() instanceof Boolean)) return "Generate: " + Util.str(d, Keys.LABEL) + " is true or false"; }
            }
        }
        return null;
    }

    /** The search's query: the prompt, the slot's defaults, then the options picked. */
    static Map<String, String> query(String via, String prompt, String key, Map<String, Object> opts) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put(Keys.Q, prompt);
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
            Map<String, Object> site = all.get(Util.str(x, Keys.ID));
            if (site == null) continue;
            Map<String, Object> o = Util.obj(Keys.ID, x.get(Keys.ID), Keys.NAME, Util.str(site, Keys.NAME), Keys.MEDIUM, x.get(Keys.MEDIUM), Keys.KIND, "search");
            for (String k : List.of("things_only", "things_only_why", "options")) if (x.get(k) != null) o.put(k, x.get(k));
            out.add(o);
        }
        for (Map<String, Object> e : Models.all(ModelRole.IMAGE)) out.add(Util.obj(Keys.ID, Util.str(e, Keys.ID), Keys.NAME, Util.str(e, Keys.NAME), Keys.MEDIUM, "image", Keys.KIND, "model"));
        return out;
    }

    static Map<String, Object> generator(String id) {
        for (Object o : generators()) if (Util.str(Util.map(o), Keys.ID).equals(id)) return Util.map(o);
        return null;
    }

    static String medium(String key) { return key.equals("bg_video") ? "video" : "image"; }

    // ------------------------------------------------------------ checking and keeping a card's settings
    /** The slot word the search and the tags go by, for a card: place, characters.0, things.0, or bg_video (a video). */
    public static String keyOf(String medium, String kind) {
        return medium.equals("video") ? "bg_video" : kind.equals("place") ? "place" : kind.equals("thing") ? "things.0" : "characters.0";
    }

    /** Why a card's generate settings can't be used, or null. medium: image | video; kind: the card's kind. */
    public static String specError(Object v, String medium, String kind) {
        if (!(v instanceof Map)) return "gen must be {prompt, via, …}";
        Map<String, Object> s = Util.map(v);
        String prompt = Util.str(s, Keys.PROMPT).strip(), key = keyOf(medium, kind);
        if (prompt.isEmpty() || prompt.length() > 500) return "Generate: write a prompt (at most 500 characters)";
        Map<String, Object> g = generator(Util.str(s, Keys.VIA));
        if (g == null && !Models.installed() && Util.str(s, Keys.VIA).startsWith("lm-")) return "Generate: " + Models.NO_MODELS;   // (2026-12-13) a picture model on this Mac, without the locally hosted models add-on
        if (g == null || !Util.str(g, Keys.MEDIUM).equals(medium)) return "Generate: pick what gets it (" + (medium.equals("video") ? "a video search" : "a picture search or a picture model on this Mac") + ")";
        if (Util.truthy(g, Keys.THINGS_ONLY) && key.equals("place")) return "Generate: " + Util.str(g, Keys.THINGS_ONLY_WHY);
        if (s.get(AiKeys.TRIES) != null && (!(s.get(AiKeys.TRIES) instanceof Number n) || n.intValue() < 1 || n.intValue() > 5)) return "Generate: tries is 1 to 5";
        if (s.get(AiKeys.ON_FAIL) != null && !List.of("last", "fail").contains(Util.str(s, AiKeys.ON_FAIL))) return "Generate: on_fail is last or fail";
        String badOpts = optionsError(Util.str(s, Keys.VIA), s.get(Keys.OPTIONS));
        if (badOpts != null) return badOpts;
        if (s.get(Keys.SCORE) != null) {
            Map<String, Object> sc = Util.map(s.get(Keys.SCORE));
            Map<String, Object> m = Models.entry(Util.str(sc, Keys.VIA), ModelRole.SCORE);
            if (m == null && !Models.installed()) return "Generate: " + Models.NO_MODELS;
            if (m == null || !Config.siteMedia(Util.obj(Keys.KIND, "scoring", Keys.MEDIA, m.get(Keys.MEDIA))).contains(medium))
                return "Generate: scoring needs a scorer on " + Computer.THIS + " for " + (medium.equals("video") ? "videos" : "pictures");
            if (!(sc.get(AiKeys.THRESHOLD) instanceof Number)) return "Generate: give the score it must reach";
        }
        if (s.get(AiKeys.CUTOUT) != null) {
            if (medium.equals("video") || key.equals("place")) return "Generate: only characters and things have their background removed";
            if (!Models.installed()) return "Generate: " + Models.NO_MODELS;
            if (Models.entry(Util.str(Util.map(s.get(AiKeys.CUTOUT)), Keys.VIA), ModelRole.CUTOUT) == null) return "Generate: removing the background needs a remover on " + Computer.THIS;
        }
        return null;
    }

    public static Map<String, Object> cleanSpec(Object v, Map<String, Object> was) {
        Map<String, Object> s = Util.map(v), c = new LinkedHashMap<>();
        c.put(Keys.PROMPT, Util.str(s, Keys.PROMPT).strip());
        c.put(Keys.VIA, Util.str(s, Keys.VIA));
        c.put(AiKeys.TRIES, s.get(AiKeys.TRIES) == null ? 2L : ((Number) s.get(AiKeys.TRIES)).longValue());
        c.put(AiKeys.ON_FAIL, s.get(AiKeys.ON_FAIL) == null ? "last" : Util.str(s, AiKeys.ON_FAIL));
        if (s.get(Keys.SCORE) != null) c.put(Keys.SCORE, Util.obj(Keys.VIA, Util.str(Util.map(s.get(Keys.SCORE)), Keys.VIA), AiKeys.THRESHOLD, Util.num(Util.map(s.get(Keys.SCORE)), AiKeys.THRESHOLD)));
        if (s.get(AiKeys.CUTOUT) != null) {
            Map<String, Object> cut = Util.obj(Keys.VIA, Util.str(Util.map(s.get(AiKeys.CUTOUT)), Keys.VIA));
            if (Util.truthy(Util.map(s.get(AiKeys.CUTOUT)), Keys.CLEAN)) cut.put(Keys.CLEAN, true);   // (2026-12-29) only when set, so a card without it keeps its sig
            c.put(AiKeys.CUTOUT, cut);
        }
        if (s.get(Keys.OPTIONS) instanceof Map<?, ?> o && !o.isEmpty()) c.put(Keys.OPTIONS, new LinkedHashMap<>(Util.map(o)));   // the search's own options
        if (was != null && was.get(Keys.RESULT) != null) c.put(Keys.RESULT, was.get(Keys.RESULT));   // what was made stays (made again when the settings changed)
        // (2026-12-29) a picture a queue made, waiting for an OK, stays while the settings stay; other settings drop it
        if (was != null && was.get(AiKeys.PENDING) != null && sig(c).equals(sig(was))) c.put(AiKeys.PENDING, was.get(AiKeys.PENDING));
        return c;
    }

    /** What settings ask for, as a short signature (their result left out). */
    public static String sig(Map<String, Object> spec) {
        Map<String, Object> s = new LinkedHashMap<>(spec);
        s.remove(Keys.RESULT);
        s.remove(AiKeys.PENDING);   // (2026-12-29) nor a picture waiting for an OK
        return Integer.toHexString(Json.write(s).hashCode());
    }

    /** A card with generate settings whose file is missing, or made from other settings. */
    public static boolean cardDue(Map<String, Object> card, String medium) {
        Map<String, Object> s = Util.map(card.get(Keys.GEN));
        if (s.isEmpty()) return false;
        boolean have = medium.equals("video") ? Store.VIDEOS.containsKey(Util.str(card, Keys.VIDEO)) : Util.truthy(card, Keys.IMAGE);
        if (!have) return true;   // no file yet
        Map<String, Object> res = Util.map(s.get(Keys.RESULT));   // a file of its own (picked, uploaded) is never replaced; one it generated is, when its settings changed
        String linked = medium.equals("video") ? Util.str(card, Keys.VIDEO) : Util.str(card, Keys.LIBRARY);
        return !res.isEmpty() && Util.str(res, Keys.ID).equals(linked) && !Util.str(res, Keys.SIG).equals(sig(s));
    }

    /** The cards a video needs made first: its own that are due, and its project's that its scenes name and are due.
     *  [{owner: reel | project, list: images | videos, id, name}]. Under the lock. */
    public static List<Object> dueFor(Map<String, Object> reel) {
        List<Object> out = new ArrayList<>();
        Map<String, Object> project = Records.project(reel);
        java.util.Set<String> named = new java.util.HashSet<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            Map<String, Object> pics = Util.map(c.get(Keys.IMAGES));
            named.add(Util.str(pics, Keys.PLACE));
            for (Object o : Util.list(pics.get(Keys.CHARACTERS))) named.add(String.valueOf(o));
            for (Object o : Util.list(pics.get(Keys.THINGS))) named.add(String.valueOf(o));
            for (Object o : Util.list(c.get(Keys.IMAGE_REFS))) named.add(String.valueOf(o));
            named.add(Util.str(Util.map(c.get(Keys.BG)), Keys.VIDEO));
        }
        for (String[] l : new String[][]{{"images", "image"}, {"videos", "video"}}) {
            for (Map<String, Object> x : l[0].equals("videos") ? Cards.videos(reel) : Util.maps(reel.get(Keys.IMAGES)))
                if (cardDue(x, l[1])) out.add(Util.obj(Keys.OWNER, "reel", AiKeys.LIST, l[0], Keys.ID, Util.str(x, Keys.ID), Keys.NAME, Util.str(x, Keys.NAME)));
            if (project != null) for (Map<String, Object> x : l[0].equals("videos") ? Cards.videos(project) : Util.maps(project.get(Keys.IMAGES)))
                if (named.contains(Util.str(x, Keys.ID)) && cardDue(x, l[1])) out.add(Util.obj(Keys.OWNER, "project", AiKeys.LIST, l[0], Keys.ID, Util.str(x, Keys.ID), Keys.NAME, Util.str(x, Keys.NAME)));
        }
        return out;
    }
}
