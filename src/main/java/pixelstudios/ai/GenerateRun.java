package pixelstudios.ai;

import pixelstudios.util.U;
import pixelstudios.util.Net;
import pixelstudios.util.Json;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.Store;
import pixelstudios.http.Resp;
import pixelstudios.config.Config;
import pixelstudios.catalog.Videos;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Cards;
import pixelstudios.addons.AddOns;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import java.time.Duration;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest;
import java.net.http.HttpClient;
import java.net.URI;
import java.io.InputStream;
import java.io.IOException;

/** Getting a card's file: searching or asking a model, downloading, scoring, keeping it. */
public final class GenerateRun {
    private GenerateRun() {}

    static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
    record Cand(String name, Path file, Map<String, Object> ref) {}
    public static Resp run(Map<String, Object> owner, boolean isReel, Map<String, Object> card, String key, Map<String, Object> spec, List<Path> temps) throws IOException, InterruptedException {
        String usedSig = Generate.sig(spec);   // (code review 2026-12-02 #14) what it's made from: these settings, even if the card changes meanwhile
        String prompt = U.str(spec, "prompt"), via = U.str(spec, "via"), med = Generate.medium(key);
        Map<String, Object> gen = Generate.generator(via);
        if (gen == null) return Resp.err(400, "What was picked to get it isn't in Connections any more.");
        int tries = Math.max(1, Math.min(5, (int) U.num(spec, "tries")));
        Map<String, Object> score = U.map(spec.get("score")), cut = U.map(spec.get("cutout"));
        Map<String, Object> opts = U.map(spec.get("options"));
        List<Map<String, Object>> results = U.str(gen, "kind").equals("search") ? search(via, prompt, key, opts) : List.of();
        if (U.str(gen, "kind").equals("search") && results.isEmpty()) return Resp.err(404, U.str(gen, "name") + " found nothing for “" + prompt + "”: try other words.");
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
                return Resp.err(422, "No try passed for “" + U.str(card, "name") + "” (" + prompt + ") ; " + attempts.size() + " tried" + (score.isEmpty() ? "" : ", needing a score of at least " + U.num(score, "threshold")) + "). Change the prompt, lower the score, or allow more tries.");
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
            if (cardNow == null) return Resp.err(409, "“" + U.str(card, "name") + "” was deleted while it was being generated; what was found is kept in the Catalog.");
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
            return Resp.ok(U.obj("id", id, "name", U.str(kept, "name"), "card", U.str(card, "id"), "passed", passed, "attempts", attempts));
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
        Map<String, String> q = Generate.query(via, prompt, key, opts);
        AddOns.OpenApi api = AddOns.searching(via);
        Resp r = null;
        for (int round = 0; round < 3; round++) {   // a site's "too many searches": wait a minute and ask again, rather than fail the card
            r = api == null ? Resp.err(400, "not a search") : api.search(via, q);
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
            Resp r = api.keep(via, c.ref(), prompt, opts);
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
