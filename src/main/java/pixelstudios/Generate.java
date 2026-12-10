package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
final class Generate {
    private Generate() {}

    static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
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
    static List<Object> generators() {
        List<Object> out = new ArrayList<>();
        Map<String, Map<String, Object>> all = Config.allSites();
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
    static String specError(Object v, String medium, String kind) {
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

    static Map<String, Object> cleanSpec(Object v, Map<String, Object> was) {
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
    static boolean cardDue(Map<String, Object> card, String medium) {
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
    static List<Object> dueFor(Map<String, Object> reel) {
        List<Object> out = new ArrayList<>();
        Map<String, Object> project = Model.project(reel);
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
    record Cand(String name, Path file, Map<String, Object> ref) {}

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() != 5 || !List.of("reels", "projects").contains(p.get(0)) || !List.of("images", "videos").contains(p.get(2)) || !p.get(4).equals("generate") || !q.method().equals("POST")) return null;
        boolean isReel = p.get(0).equals("reels"), video = p.get(2).equals("videos");
        Map<String, Object> owner, card, spec;
        synchronized (Store.LOCK) {
            owner = isReel ? Store.REELS.get(p.get(1)) : Store.PROJECTS.get(p.get(1));
            if (owner == null) return Api.Resp.err(404, isReel ? "Reel not found" : "No such project.");
            card = null;
            for (Map<String, Object> x : video ? Cards.videos(owner) : U.maps(owner.get("images"))) if (U.str(x, "id").equals(p.get(3))) card = x;
            if (card == null) return Api.Resp.err(404, "No such card.");
            spec = U.map(card.get("gen"));
            if (spec.isEmpty()) return Api.Resp.err(400, "“" + U.str(card, "name") + "” has nothing to generate: give it a prompt first.");
            spec = new LinkedHashMap<>(spec);
        }
        List<Path> temps = new ArrayList<>();
        try {
            return run(owner, isReel, card, video ? "bg_video" : keyOf("image", U.str(card, "kind")), spec, temps);
        } catch (IOException | RuntimeException e) {
            return Api.Resp.err(502, "Generating “" + U.str(card, "name") + "” didn't work: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        } finally {
            for (Path t : temps) U.deleteQuietly(t);
        }
    }

    static Api.Resp run(Map<String, Object> owner, boolean isReel, Map<String, Object> card, String key, Map<String, Object> spec, List<Path> temps) throws IOException, InterruptedException {
        String usedSig = sig(spec);   // (code review 2026-12-02 #14) what it's made from: these settings, even if the card changes meanwhile
        String prompt = U.str(spec, "prompt"), via = U.str(spec, "via"), med = medium(key);
        Map<String, Object> gen = generator(via);
        if (gen == null) return Api.Resp.err(400, "What was picked to get it isn't in Connections any more.");
        int tries = Math.max(1, Math.min(5, (int) U.num(spec, "tries")));
        Map<String, Object> score = U.map(spec.get("score")), cut = U.map(spec.get("cutout"));
        Map<String, Object> opts = U.map(spec.get("options"));
        List<Map<String, Object>> results = U.str(gen, "kind").equals("search") ? search(via, prompt, key, opts) : List.of();
        if (U.str(gen, "kind").equals("search") && results.isEmpty()) return Api.Resp.err(404, U.str(gen, "name") + " found nothing for “" + prompt + "”: try other words.");
        List<Object> attempts = new ArrayList<>();
        Cand chosen = null, last = null;
        Path chosenCut = null, lastCut = null;
        boolean passed = false;
        for (int i = 0; i < tries; i++) {
            Cand c;
            if (U.str(gen, "kind").equals("search")) {
                if (i >= results.size()) break;   // no more results to try
                c = download(via, results.get(i), temps);
            } else c = fromModel(via, prompt, key, temps);
            Map<String, Object> at = U.obj("name", c.name());
            Path useFile = c.file(), cutFile = null;
            if (!cut.isEmpty() && !Boolean.TRUE.equals(Transparency.ofFile(c.file())) && !c.name().toLowerCase(Locale.ROOT).endsWith(".svg")) {
                try {
                    byte[] png = ModelTests.callRole(U.str(cut, "via"), "cutout", "/cutout", Files.readAllBytes(c.file()), Cutout.mime(c.file()), 180);
                    cutFile = Files.createTempFile("pixel-gen-cut-", ".png");
                    temps.add(cutFile);
                    Files.write(cutFile, png);
                    useFile = cutFile;
                } catch (IOException e) {
                    at.put("ok", false);
                    at.put("note", String.valueOf(e.getMessage()).contains("no subject") ? "no subject to cut out" : "its background couldn't be removed");
                    attempts.add(at);
                    continue;
                }
            }
            last = c; lastCut = cutFile;
            boolean ok = true;
            if (!score.isEmpty()) {
                Map<String, Object> ask = U.obj("kind", med, "title", prompt, "description", prompt, "text", prompt, "file", useFile.toString(), "mime", Scores.mime(useFile));
                String text = new String(ModelTests.callRole(U.str(score, "via"), "score", "/score", Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", 300), StandardCharsets.UTF_8);
                Object parsed;
                try { parsed = Json.parse(text); } catch (RuntimeException e) { parsed = null; }
                Double s = parsed instanceof Map<?, ?> m && U.map(m).get("score") instanceof Number n ? Double.valueOf(n.doubleValue()) : Scores.firstNumber(text);
                at.put("score", s);
                ok = s != null && s >= U.num(score, "threshold");
            }
            at.put("ok", ok);
            attempts.add(at);
            if (ok) { chosen = c; chosenCut = cutFile; passed = true; break; }
        }
        if (chosen == null) {
            if (last == null || U.str(spec, "on_fail").equals("fail"))
                return Api.Resp.err(422, "No try passed for “" + U.str(card, "name") + "” (" + prompt + ") ; " + attempts.size() + " tried" + (score.isEmpty() ? "" : ", needing a score of at least " + U.num(score, "threshold")) + "). Change the prompt, lower the score, or allow more tries.");
            chosen = last; chosenCut = lastCut;
        }
        // keep it in the Catalog, then link the card to it
        Map<String, Object> kept = keep(via, gen, chosen, chosenCut, prompt, key, U.str(cut, "via"), opts);
        synchronized (Store.LOCK) {
            String id = U.str(kept, "id");
            // (code review 2026-12-02 #13) its video or project, or the card, deleted meanwhile: the file stays in the
            // Catalog, nothing is written back
            String cardId = U.str(card, "id");
            Map<String, Object> ownerNow = isReel ? Store.REELS.get(U.str(owner, "id")) : Store.PROJECTS.get(U.str(owner, "id"));
            Map<String, Object> cardNow = ownerNow == null ? null : (key.equals("bg_video") ? Cards.videos(ownerNow) : U.maps(ownerNow.get("images"))).stream()
                    .filter(x -> U.str(x, "id").equals(cardId)).findFirst().orElse(null);
            if (cardNow == null) return Api.Resp.err(409, "“" + U.str(card, "name") + "” was deleted while it was being generated; what was found is kept in the Catalog.");
            owner = ownerNow;
            card = cardNow;
            Map<String, Object> s = U.map(card.get("gen"));
            s.put("result", U.obj("id", id, "sig", usedSig, "at", U.stamp(), "passed", passed, "attempts", attempts));
            if (key.equals("bg_video")) {
                card.put("video", id);
                Cards.save(owner, isReel);
            } else {
                card.put("library", id);   // which of your images it is
                if (U.truthy(kept, "variant")) card.put("variant", U.str(kept, "variant")); else card.remove("variant");   // (2026-12-03) its no-background variant
                Story.setPicture(new Story.Owner(isReel ? owner : null, isReel ? null : owner), card, Config.UD.resolve(U.str(kept, "file")), Path.of(U.str(kept, "file")).getFileName().toString());
            }
            if (isReel) StoreChanges.touchReel(owner);
            return Api.Resp.ok(U.obj("id", id, "name", U.str(kept, "name"), "card", U.str(card, "id"), "passed", passed, "attempts", attempts));
        }
    }

    /** Searches with the prompt; with no result, again without its last word, down to two words (a search for every
     *  word of a long prompt often finds nothing). */
    static List<Map<String, Object>> search(String via, String prompt, String key, Map<String, Object> opts) {
        String words = prompt.strip();
        while (true) {
            List<Map<String, Object>> res = searchOnce(via, words, key, opts);
            int cut = words.lastIndexOf(' ');
            if (!res.isEmpty() || cut < 0 || words.substring(0, cut).strip().split("\\s+").length < 2) return res;
            words = words.substring(0, cut).strip();
        }
    }

    /** Seconds to wait when a search site says "too many searches" before asking again (twice at most); tests set it lower. */
    static final int RATE_WAIT = Integer.parseInt(System.getenv().getOrDefault("PIXEL_STUDIOS_RATE_WAIT", "60"));

    static List<Map<String, Object>> searchOnce(String via, String prompt, String key, Map<String, Object> opts) {
        Map<String, String> q = query(via, prompt, key, opts);
        AddOns.OpenApi api = AddOns.searching(via);
        Api.Resp r = null;
        for (int round = 0; round < 3; round++) {   // a site's "too many searches": wait a minute and ask again, rather than fail the card
            r = api == null ? Api.Resp.err(400, "not a search") : api.search(via, q);
            if (r.status() == 200 || !String.valueOf(U.map(r.body()).get("error")).contains("too many searches") || round == 2) break;
            try { Thread.sleep(RATE_WAIT * 1000L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        if (r.status() != 200) throw new IllegalStateException(String.valueOf(U.map(r.body()).get("error")));
        List<Map<String, Object>> res = U.maps(U.map(r.body()).get("results"));
        String wider = res.isEmpty() ? api.wider(via, key, opts) : null;
        if (wider != null) return searchOnce(via, prompt, wider, opts);
        return res;
    }

    /** A search result as a file to look at (its small picture; a video's smallest copy). */
    static Cand download(String via, Map<String, Object> x, List<Path> temps) throws IOException, InterruptedException {
        AddOns.OpenApi api = AddOns.searching(via);
        if (api == null) throw new IOException("that open API isn't installed");
        AddOns.Found found = api.file(via, x);
        String url = found.url(), name = found.name(), ext = found.ext();
        if (!url.startsWith("http")) throw new IOException("no file for “" + name + "”");
        Path tmp = Files.createTempFile("pixel-gen-", ext);
        temps.add(tmp);
        HttpResponse<InputStream> r = CLIENT.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).header("User-Agent", UA).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) throw new IOException("“" + name + "” couldn't be downloaded (" + r.statusCode() + ")");
        Net.copyCapped(r.body(), tmp, 150L * 1024 * 1024, "over 150 MB");
        return new Cand(name, tmp, x);
    }

    /** One picture from a model on this Mac: POST /generate {prompt, width, height} → a PNG (or JSON {images: [base64]}). */
    static Cand fromModel(String via, String prompt, String key, List<Path> temps) throws IOException, InterruptedException {
        boolean place = key.equals("place");
        byte[] r = ModelTests.callRole(via, "image", "/generate", Json.write(U.obj("prompt", prompt, "width", 768, "height", place ? 1344 : 768)).getBytes(StandardCharsets.UTF_8), "application/json", 600);
        if (r.length > 0 && r[0] == '{') {
            Object parsed = Json.parse(new String(r, StandardCharsets.UTF_8));
            List<Object> imgs = U.list(U.map(parsed).get("images"));
            if (imgs.isEmpty()) throw new IOException("the model sent no picture");
            r = java.util.Base64.getDecoder().decode(String.valueOf(imgs.get(0)).replaceFirst("^data:[^,]*,", ""));
        }
        Path tmp = Files.createTempFile("pixel-gen-", ".png");
        temps.add(tmp);
        Files.write(tmp, r);
        String name = prompt.length() > 60 ? U.head(prompt, 60).replaceAll("\\s+\\S*$", "") : prompt;
        return new Cand(name, tmp, U.obj());
    }

    /** Keeps what was chosen in the Catalog, the way a save from that connection does, and marks it. */
    static Map<String, Object> keep(String via, Map<String, Object> gen, Cand c, Path cutFile, String prompt, String key, String cutVia, Map<String, Object> opts) throws IOException, InterruptedException {
        String base = key.equals("place") ? "place" : key.equals("bg_video") ? "background" : key.startsWith("things.") ? "thing" : "character";   // its card's kind
        Map<String, Object> rec;
        boolean video = U.str(gen, "medium").equals("video");
        if (U.str(gen, "kind").equals("search")) {
            AddOns.OpenApi api = AddOns.searching(via);
            if (api == null) throw new IOException("that open API isn't installed");
            Api.Resp r = api.keep(via, c.ref(), prompt, opts);
            if (r.status() != 200) throw new IOException(String.valueOf(U.map(r.body()).get("error")));
            rec = U.map(U.map(r.body()).get(video ? "video" : "image"));
        } else {
            synchronized (Store.LOCK) {
                String saved = Images.save(c.file(), "generated.png", "library", c.name(), 2048);
                rec = MediaStore.addImage(c.name(), saved, "generated by " + U.str(gen, "name"), new ArrayList<>());
            }
        }
        synchronized (Store.LOCK) {
            Map<String, Object> e = (video ? Store.VIDEOS : Store.IMAGES).get(U.str(rec, "id"));
            if (e == null) throw new IOException("it wasn't kept");
            if (!e.containsKey("description")) e.put("description", prompt);
            List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
            for (String t : List.of("auto generated", base)) if (!tags.contains(t) && tags.size() < 12) tags.add(t);
            e.put("tags", tags);
            MediaDetails.addAlias(e, prompt);
            if (video) Videos.save(e); else MediaStore.saveImageAndIndex(e);
            if (cutFile != null) return Cutout.keep(e, cutFile, "cutout.png", cutVia);   // the copy without its background is what the scene uses
            return e;
        }
    }
}
