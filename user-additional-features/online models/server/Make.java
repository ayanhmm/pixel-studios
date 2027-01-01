package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.catalog.service.AudioServiceImpl;
import pixelstudios.catalog.service.CatalogVideoServiceImpl;
import pixelstudios.catalog.service.ImageServiceImpl;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A card's Make tab (2027-01-01): models that make something you keep (a video clip, clips cut from a long video, music, a
 * rendered video, a video with its background taken out) are asked from their card, never by themselves. The cost shows first
 * ({@link #cost}); what comes back waits in the add-on's made/ folder for a day, and Save puts it in the Library through the
 * Library's own upload, as if you had uploaded it.
 */
final class Make {
    private Make() {}

    /** The roles a card's Make tab asks. Background removal shows it only for a video model ("media": "video"). */
    static final List<ModelRole> ROLES = List.of(ModelRole.VIDEO_MAKER, ModelRole.CLIPPER, ModelRole.MUSIC, ModelRole.RENDER, ModelRole.CUTOUT);
    /** How long what was made waits to be saved. */
    static final Duration KEPT = Duration.ofDays(1);
    private static final int WAIT = 900;
    private static final List<String> MADE_EXT = List.of("mp4", "webm", "mov", "mp3", "wav", "png");

    static Path dir() { return OnlineFiles.dir().resolve("made"); }

    /** What a request will cost, in words, before it's made: from the definition's "rates". */
    static String cost(Map<String, Object> d, String model, Map<String, Object> ask) {
        Map<String, Object> rates = Util.map(Util.map(d.get("rates")).get(model));
        if (rates.isEmpty()) rates = Util.map(Util.map(d.get("rates")).get("*"));
        if (rates.isEmpty()) return "";
        String cur = Util.str(rates, "currency").isEmpty() ? "$" : Util.str(rates, "currency");
        double secs = Util.num(ask, "seconds") > 0 ? Util.num(ask, "seconds") : Util.num(rates, "default_seconds");
        String res = Util.str(ask, "resolution").isEmpty() ? Util.str(rates, "default_resolution") : Util.str(ask, "resolution").toLowerCase(Locale.ROOT);
        double each = Util.num(rates, "per_request");
        Map<String, Object> perSecond = Util.map(rates.get("per_second"));
        if (!perSecond.isEmpty()) {
            double rate = perSecond.containsKey(res) ? Util.num(perSecond, res) : Util.num(perSecond, "*");
            return rate <= 0 ? "" : "About " + money(cur, rate * secs) + " for " + (int) Math.round(secs) + " seconds" + (res.isEmpty() || res.equals("*") ? "" : " at " + res) + ".";
        }
        double perMinute = Util.num(rates, "per_minute");
        if (perMinute > 0) return "About " + money(cur, perMinute * Math.max(secs, 1) / 60) + " for " + (int) Math.round(secs) + " seconds.";
        return each > 0 ? "About " + money(cur, each) + " each time." : "";
    }

    private static String money(String cur, double amount) { return cur + (amount < 1 ? String.format(Locale.ROOT, "%.3f", amount) : String.format(Locale.ROOT, "%.2f", amount)); }

    /** POST …/&lt;id&gt;/make {prompt, seconds, resolution, aspect, image, video_url, json, estimate?}: made files, or only its cost. */
    static Response make(String id, Map<String, Object> body) {
        Map<String, Object> e = OnlineModels.entry(id);
        if (e == null) return Response.err(404, "That online model isn't connected any more.");
        Map<String, Object> d = OnlineFiles.definition(Util.str(e, OnlineModels.FROM));
        ModelRole role = ModelRole.of(Util.str(e, Keys.ROLE));
        if (d == null || !ROLES.contains(role) || (role == ModelRole.CUTOUT && !Util.str(d, "media").equals("video"))) return Response.err(400, Util.str(e, Keys.NAME) + " isn't made from its card.");
        Map<String, Object> ask = new LinkedHashMap<>(body);
        ask.remove("estimate");
        // the cost shows while he is still typing, so it is worked out before the ask is checked
        if (Util.truthy(body, "estimate")) return Response.ok(Util.obj("cost", cost(d, Util.str(e, Keys.MODEL), ask)));
        String bad = askError(role, ask);
        if (bad != null) return Response.err(400, bad);
        String cost = cost(d, Util.str(e, Keys.MODEL), ask);
        String ready = OnlineModels.ready(id);
        if (ready != null) return Response.err(400, ready);
        try {
            Answer a = (Answer) OnlineModels.ask(e, role.path, Json.write(ask).getBytes(StandardCharsets.UTF_8), "application/json", Map.of(), WAIT);
            if (a.statusCode() != 200) return Response.err(a.statusCode(), a.error());
            clean();
            List<Object> files = new ArrayList<>();
            if (role == ModelRole.CLIPPER) {
                List<Map<String, Object>> clips = Util.maps(Util.map(Json.parse(new String(a.body(), StandardCharsets.UTF_8))).get("clips"));
                if (clips.isEmpty()) return Response.err(502, Util.str(e, Keys.NAME) + " found no clips in that video.");
                for (Map<String, Object> c : clips.subList(0, Math.min(20, clips.size()))) {
                    Answer got = Calls.fetch(new Asked(d, Map.of(), "", "", role, new byte[0], "", Map.of(), WAIT), Util.str(c, "url"), "video/mp4");
                    if (got.statusCode() != 200) return Response.err(got.statusCode(), got.error());
                    files.add(keep(got, Util.str(c, "title"), Util.num(c, "seconds")));
                }
            } else files.add(keep(a, "", 0));
            return Response.ok(Util.obj("files", files, "cost", cost));
        } catch (IOException ex) {
            return Response.err(400, ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    static String askError(ModelRole role, Map<String, Object> ask) {
        String prompt = Util.str(ask, Keys.PROMPT).strip(), video = Util.str(ask, "video_url");
        return switch (role) {
            case VIDEO_MAKER, MUSIC -> prompt.isEmpty() ? "Write what to make first." : prompt.length() > 4000 ? "That's too long: at most 4,000 characters." : Util.num(ask, "seconds") > 600 ? "At most 10 minutes." : null;
            case CLIPPER, CUTOUT -> !video.startsWith("https://") || video.length() > 2000 ? "Paste the video's public https address first." : null;
            case RENDER -> ask.get("json") instanceof Map<?, ?> ? null : "Paste the company's JSON first.";
            default -> "It can't make that.";
        };
    }

    private static Map<String, Object> keep(Answer a, String title, double seconds) throws IOException {
        String ext = switch (a.type()) {
            case "video/webm" -> "webm"; case "video/quicktime" -> "mov"; case "audio/mpeg" -> "mp3"; case "audio/wav", "audio/x-wav" -> "wav"; case "image/png" -> "png";
            default -> a.type().startsWith("audio/") ? "mp3" : "mp4";
        };
        String name = Util.hex(8) + "." + ext;
        Files.createDirectories(dir());
        Files.write(dir().resolve(name), a.body());
        return Util.obj(Keys.NAME, name, Keys.TYPE, a.type(), Keys.TITLE, title, "seconds", seconds, "size", a.body().length);
    }

    /** What was made and not saved, gone after a day. */
    static void clean() {
        if (!Files.isDirectory(dir())) return;
        long old = System.currentTimeMillis() - KEPT.toMillis();
        try (Stream<Path> all = Files.list(dir())) {
            for (Path p : all.toList()) if (Files.getLastModifiedTime(p).toMillis() < old) Files.deleteIfExists(p);
        } catch (IOException ex) { Log.warn("Online models: made/ can't be cleaned: " + ex.getMessage()); }
    }

    /** One made file as a data address, to see or hear on the card. */
    static Response show(String name) {
        Path p = made(name);
        if (p == null) return Response.err(404, "That's gone: make it again.");
        try {
            String type = Files.probeContentType(p);
            byte[] b = Files.readAllBytes(p);
            if (b.length > 60L * 1024 * 1024) return Response.err(413, "Too big to show here: save it to the Library.");
            return Response.ok(Util.obj("data", "data:" + typeOf(name, type) + ";base64," + Calls.b64(b)));
        } catch (IOException ex) { return Response.err(500, "It can't be read: " + ex.getMessage()); }
    }

    /** POST …/made/&lt;name&gt;/save {name?, tags?}: into the Library, through its own upload. */
    static Response save(String name, Map<String, Object> body) {
        Path p = made(name);
        if (p == null) return Response.err(404, "That's gone: make it again.");
        String title = Util.cut(Util.str(body, Keys.NAME).strip(), 80);
        Map<String, String> query = new LinkedHashMap<>();
        query.put(Keys.NAME, title.isEmpty() ? "Made online" : title);
        if (!Util.str(body, Keys.TAGS).isBlank()) query.put(Keys.TAGS, Util.str(body, Keys.TAGS));
        String type = typeOf(name, "");
        try {
            Path copy = Files.createTempFile("online-made-", "." + ext(name));
            Files.copy(p, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);   // the upload deletes what it's given
            if (type.startsWith("video/")) { query.put(Keys.QUALITY, "original"); return new CatalogVideoServiceImpl().upload(copy, name, query); }
            if (type.startsWith("audio/")) { query.put(Keys.KIND, "music"); return new AudioServiceImpl().upload(copy, name, query); }
            return new ImageServiceImpl().upload(copy, name, query);
        } catch (IOException ex) { return Response.err(500, "Couldn't save it: " + ex.getMessage()); }
    }

    private static Path made(String name) {
        if (!name.matches("[0-9a-f]{16}\\.[a-z0-9]{2,4}") || !MADE_EXT.contains(ext(name))) return null;
        Path p = dir().resolve(name);
        return Files.isRegularFile(p) ? p : null;
    }

    private static String ext(String name) { return name.substring(name.lastIndexOf('.') + 1); }

    private static String typeOf(String name, String probed) {
        return switch (ext(name)) { case "webm" -> "video/webm"; case "mov" -> "video/quicktime"; case "mp3" -> "audio/mpeg"; case "wav" -> "audio/wav"; case "png" -> "image/png"; case "mp4" -> "video/mp4"; default -> probed == null ? "application/octet-stream" : probed; };
    }
}
