package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Net;
import pixelstudios.util.Json;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.Store;
import pixelstudios.http.Response;
import pixelstudios.config.Config;
import pixelstudios.util.Log;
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
import java.io.InputStream;
import java.io.IOException;

/** Getting a card's file: searching or asking a model, downloading, scoring, keeping it. */
public final class GenerateRun {
    private GenerateRun() {}

    static final String UA = "PixelStudios/1.0 (local video studio app)";
    record Cand(String name, Path file, Map<String, Object> ref) {}
    /** What was got and kept in the Catalog, before its card is changed (2026-12-29: a queue's picture waits for an OK). */
    public record Made(Map<String, Object> kept, boolean passed, List<Object> attempts, String sig) {}

    public static Response run(Map<String, Object> owner, boolean isReel, Map<String, Object> card, String key, Map<String, Object> spec, List<Path> temps) throws IOException, InterruptedException {
        Object got = produce(card, key, spec, temps);
        if (got instanceof Response r) return r;
        return apply(owner, isReel, card, key, (Made) got);
    }

    /** The tries, the cut-out and the score, and the one chosen kept in the Catalog: a Made, or the Response saying why none. */
    public static Object produce(Map<String, Object> card, String key, Map<String, Object> spec, List<Path> temps) throws IOException, InterruptedException {
        String usedSig = Generate.sig(spec);   // (code review 2026-12-02 #14) what it's made from: these settings, even if the card changes meanwhile
        String prompt = Util.str(spec, Keys.PROMPT), via = Util.str(spec, Keys.VIA), med = Generate.medium(key);
        Map<String, Object> gen = Generate.generator(via);
        if (gen == null) return Response.err(400, "What was picked to get it isn't in Connections any more.");
        int tries = Math.max(1, Math.min(5, (int) Util.num(spec, AiKeys.TRIES)));
        Map<String, Object> score = Util.map(spec.get(Keys.SCORE)), cut = Util.map(spec.get(AiKeys.CUTOUT));
        Map<String, Object> opts = Util.map(spec.get(Keys.OPTIONS));
        List<Map<String, Object>> results = Util.str(gen, Keys.KIND).equals("search") ? search(via, prompt, key, opts) : List.of();
        if (Util.str(gen, Keys.KIND).equals("search") && results.isEmpty()) return Response.err(404, Util.str(gen, Keys.NAME) + " found nothing for “" + prompt + "”: try other words.");
        List<Object> attempts = new ArrayList<>();
        Cand chosen = null, last = null;
        Path chosenCut = null, lastCut = null;
        boolean passed = false;
        for (int i = 0; i < tries; i++) {
            Cand c;
            if (Util.str(gen, Keys.KIND).equals("search")) {
                if (i >= results.size()) break;   // no more results to try
                try {
                    c = download(via, results.get(i), temps);
                } catch (IOException e) {   // (review 2026-12-11) a file that couldn't or mustn't be downloaded is one failed try
                    attempts.add(Util.obj(Keys.NAME, Util.str(results.get(i), Keys.NAME), Keys.OK, false, Keys.NOTE, String.valueOf(e.getMessage())));
                    continue;
                }
            } else c = fromModel(via, prompt, key, temps);
            Map<String, Object> at = Util.obj(Keys.NAME, c.name());
            Path useFile = c.file(), cutFile = null;
            if (!cut.isEmpty() && !Boolean.TRUE.equals(Transparency.ofFile(c.file())) && !c.name().toLowerCase(Locale.ROOT).endsWith(".svg")) {
                try {
                    byte[] png = Models.call(Util.str(cut, Keys.VIA), ModelRole.CUTOUT, Files.readAllBytes(c.file()), Cutout.mime(c.file()), 180);
                    cutFile = Files.createTempFile("pixel-gen-cut-", ".png");
                    temps.add(cutFile);
                    Files.write(cutFile, png);
                    useFile = cutFile;
                } catch (IOException e) {
                    at.put(Keys.OK, false);
                    at.put(Keys.NOTE, String.valueOf(e.getMessage()).contains("no subject") ? "no subject to cut out" : "its background couldn't be removed");
                    attempts.add(at);
                    continue;
                }
            }
            last = c; lastCut = cutFile;
            boolean ok = true;
            if (!score.isEmpty()) {
                Map<String, Object> ask = Util.obj(Keys.KIND, med, Keys.TITLE, prompt, Keys.DESCRIPTION, prompt, Keys.TEXT, prompt, Keys.FILE, useFile.toString(), Keys.MIME, Scores.mime(useFile));
                String text = new String(Models.call(Util.str(score, Keys.VIA), ModelRole.SCORE, Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", 300), StandardCharsets.UTF_8);
                Object parsed;
                try { parsed = Json.parse(text); } catch (RuntimeException e) { parsed = null; }
                Double s = parsed instanceof Map<?, ?> m && Util.map(m).get(Keys.SCORE) instanceof Number n ? Double.valueOf(n.doubleValue()) : Scores.firstNumber(text);
                at.put(Keys.SCORE, s);
                ok = s != null && s >= Util.num(score, AiKeys.THRESHOLD);
            }
            at.put(Keys.OK, ok);
            attempts.add(at);
            if (ok) { chosen = c; chosenCut = cutFile; passed = true; break; }
        }
        if (chosen == null) {
            if (last == null || Util.str(spec, AiKeys.ON_FAIL).equals("fail")) {
                // (review 2026-12-15) when no file could be got at all, say why the first one couldn't (e.g. "isn't on a secure address")
                String first = last == null && !attempts.isEmpty() ? Util.str(Util.map(attempts.get(0)), Keys.NOTE) : "";
                return Response.err(422, "No try passed for “" + Util.str(card, Keys.NAME) + "” (" + prompt + "; " + attempts.size() + " tried" + (score.isEmpty() ? "" : ", needing a score of at least " + Util.num(score, AiKeys.THRESHOLD)) + "). "
                        + (first.isEmpty() ? "" : "The first: " + first + (first.endsWith(".") ? " " : ". ")) + "Change the prompt, lower the score, or allow more tries.");
            }
            chosen = last; chosenCut = lastCut;
        }
        // keep it in the Catalog, then link the card to it
        return new Made(keep(via, gen, chosen, chosenCut, prompt, key, Util.str(cut, Keys.VIA), Cutout.strengthOf(cut.get(Keys.CLEAN)), opts), passed, attempts, usedSig);
    }

    /** The card is linked to what was made (unless it, or its video or project, was deleted meanwhile). */
    public static Response apply(Map<String, Object> owner, boolean isReel, Map<String, Object> card, String key, Made made) throws IOException {
        Map<String, Object> kept = made.kept();
        boolean passed = made.passed();
        List<Object> attempts = made.attempts();
        String usedSig = made.sig();
        synchronized (Store.LOCK) {
            String id = Util.str(kept, Keys.ID);
            // (code review 2026-12-02 #13) its video or project, or the card, deleted meanwhile: the file stays in the
            // Catalog, nothing is written back
            String cardId = Util.str(card, Keys.ID);
            Map<String, Object> ownerNow = isReel ? Store.REELS.get(Util.str(owner, Keys.ID)) : Store.PROJECTS.get(Util.str(owner, Keys.ID));
            Map<String, Object> cardNow = ownerNow == null ? null : (key.equals("bg_video") ? Cards.videos(ownerNow) : Util.maps(ownerNow.get(Keys.IMAGES))).stream()
                    .filter(x -> Util.str(x, Keys.ID).equals(cardId)).findFirst().orElse(null);
            if (cardNow == null) return Response.err(409, "“" + Util.str(card, Keys.NAME) + "” was deleted while it was being generated; what was found is kept in the Catalog.");
            owner = ownerNow;
            card = cardNow;
            Map<String, Object> s = Util.map(card.get(Keys.GEN));
            s.remove(AiKeys.PENDING);   // (2026-12-29) one waiting for an OK gives way to this one
            s.put(Keys.RESULT, Util.obj(Keys.ID, id, Keys.SIG, usedSig, Keys.AT, Util.stamp(), AiKeys.PASSED, passed, AiKeys.ATTEMPTS, attempts));
            if (key.equals("bg_video")) {
                card.put(Keys.VIDEO, id);
                Cards.save(owner, isReel);
            } else {
                card.put(Keys.LIBRARY, id);   // which of your images it is
                if (Util.truthy(kept, Keys.VARIANT)) card.put(Keys.VARIANT, Util.str(kept, Keys.VARIANT)); else card.remove(Keys.VARIANT);   // (2026-12-03) its no-background variant
                Story.setPicture(new Story.Owner(isReel ? owner : null, isReel ? null : owner), card, Config.ud().resolve(Util.str(kept, Keys.FILE)), Path.of(Util.str(kept, Keys.FILE)).getFileName().toString());
            }
            if (isReel) StoreChanges.touchReel(owner);
            return Response.ok(Util.obj(Keys.ID, id, Keys.NAME, Util.str(kept, Keys.NAME), Keys.CARD, Util.str(card, Keys.ID), AiKeys.PASSED, passed, AiKeys.ATTEMPTS, attempts));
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
    static final int RATE_WAIT = Integer.parseInt(System.getenv().getOrDefault(AiKeys.PIXEL_STUDIOS_RATE_WAIT, "60"));
    static List<Map<String, Object>> searchOnce(String via, String prompt, String key, Map<String, Object> opts) {
        Map<String, String> q = Generate.query(via, prompt, key, opts);
        AddOns.OpenApi api = AddOns.searching(via);
        Response r = null;
        for (int round = 0; round < 3; round++) {   // a site's "too many searches": wait a minute and ask again, rather than fail the card
            r = api == null ? Response.err(400, "not a search") : api.search(via, q);
            if (r.status() == 200 || !String.valueOf(Util.map(r.body()).get(Keys.ERROR)).contains("too many searches") || round == 2) break;
            try { Thread.sleep(RATE_WAIT * 1000L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        if (r.status() != 200) throw new IllegalStateException(String.valueOf(Util.map(r.body()).get(Keys.ERROR)));
        List<Map<String, Object>> res = Util.maps(Util.map(r.body()).get(Keys.RESULTS));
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
        // (review 2026-12-11) through the studio's safe download: https only, nothing on this Mac or a private network (but
        // the API's own server), each redirect checked
        HttpResponse<InputStream> r;
        try { r = Net.fetchFile(url, api.server(via), Map.of("User-Agent", UA), Duration.ofMinutes(5)); }
        catch (IllegalArgumentException e) { throw new IOException("“" + name + "”: " + e.getMessage(), e); }
        if (r.statusCode() != 200) {
            r.body().close();   // (review 2026-12-11) let the connection go
            throw new IOException("“" + name + "” couldn't be downloaded (" + r.statusCode() + ")");
        }
        Net.copyCapped(r.body(), tmp, 150L * 1024 * 1024, "over 150 MB");
        return new Cand(name, tmp, x);
    }
    /** One picture from a model on this Mac: POST /generate {prompt, width, height} → a PNG (or JSON {images: [base64]}). */
    static Cand fromModel(String via, String prompt, String key, List<Path> temps) throws IOException, InterruptedException {
        boolean place = key.equals("place");
        byte[] r = Models.call(via, ModelRole.IMAGE, Json.write(Util.obj(Keys.PROMPT, prompt, Keys.WIDTH, 768, Keys.HEIGHT, place ? 1344 : 768)).getBytes(StandardCharsets.UTF_8), "application/json", 600);
        if (r.length > 0 && r[0] == '{') {
            Object parsed = Json.parse(new String(r, StandardCharsets.UTF_8));
            List<Object> imgs = Util.list(Util.map(parsed).get(Keys.IMAGES));
            if (imgs.isEmpty()) throw new IOException("the model sent no picture");
            r = java.util.Base64.getDecoder().decode(String.valueOf(imgs.get(0)).replaceFirst("^data:[^,]*,", ""));
        }
        Path tmp = Files.createTempFile("pixel-gen-", ".png");
        temps.add(tmp);
        Files.write(tmp, r);
        String name = prompt.length() > 60 ? Util.head(prompt, 60).replaceAll("\\s+\\S*$", "") : prompt;
        return new Cand(name, tmp, Util.obj());
    }
    /** Keeps what was chosen in the Catalog, the way a save from that connection does, and marks it. */
    static Map<String, Object> keep(String via, Map<String, Object> gen, Cand c, Path cutFile, String prompt, String key, String cutVia, int clean, Map<String, Object> opts) throws IOException, InterruptedException {
        CutoutVersions.Cleaned cleaned = null;
        if (cutFile != null && clean >= 0) {   // (2026-12-29) cutout {via, clean}: cleaned against the picture it was cut from, outside the lock
            try { cleaned = CutoutVersions.run(c.file(), cutFile, clean, 0); } catch (IllegalArgumentException e) { Log.warn("generate: the cut-out wasn't cleaned up: " + e.getMessage()); }
        }
        String base = key.equals("place") ? "place" : key.equals("bg_video") ? "background" : key.startsWith("things.") ? "thing" : "character";   // its card's kind
        Map<String, Object> rec;
        boolean video = Util.str(gen, Keys.MEDIUM).equals("video");
        if (Util.str(gen, Keys.KIND).equals("search")) {
            AddOns.OpenApi api = AddOns.searching(via);
            if (api == null) throw new IOException("that open API isn't installed");
            Response r = api.keep(via, c.ref(), prompt, opts);
            if (r.status() != 200) throw new IOException(String.valueOf(Util.map(r.body()).get(Keys.ERROR)));
            rec = Util.map(Util.map(r.body()).get(video ? "video" : "image"));
        } else {
            synchronized (Store.LOCK) {
                String saved = Images.save(c.file(), "generated.png", "library", c.name(), 2048);
                rec = MediaStore.addImage(c.name(), saved, "generated by " + Util.str(gen, Keys.NAME), new ArrayList<>());
            }
        }
        synchronized (Store.LOCK) {
            Map<String, Object> e = (video ? Store.VIDEOS : Store.IMAGES).get(Util.str(rec, Keys.ID));
            if (e == null) throw new IOException("it wasn't kept");
            if (!e.containsKey(Keys.DESCRIPTION)) e.put(Keys.DESCRIPTION, prompt);
            List<Object> tags = new ArrayList<>(Util.list(e.get(Keys.TAGS)));
            for (String t : List.of("auto generated", base)) if (!tags.contains(t) && tags.size() < 12) tags.add(t);
            e.put(Keys.TAGS, tags);
            MediaDetails.addAlias(e, prompt);
            if (video) Videos.save(e); else MediaStore.saveImageAndIndex(e);
            if (cutFile != null) return Cutout.keep(e, cutFile, "cutout.png", cutVia, cleaned, Config.ud().resolve(Util.str(e, Keys.FILE)), clean);   // the copy without its background is what the scene uses
            return e;
        }
    }
}
