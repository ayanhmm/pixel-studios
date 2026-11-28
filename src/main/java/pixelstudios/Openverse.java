package pixelstudios;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Openverse (WordPress's free search of openly licensed media, no account or key): find music, sound effects and
 * ambience, and save one into Connections → Audio with its licence, creator and source kept beside it.
 *
 * <p>Its address is {@code openverseApi} in settings.txt. Searches and downloads are made by the studio (never the
 * page), outside the lock. By default only licences that allow commercial use and changes are shown and saved: CC0,
 * Public Domain Mark and CC BY (whose credit line is kept to paste into captions and descriptions). NC, ND and SA
 * licences are shown only when asked for, marked, and saved only when the owner says so.
 *
 * <p>GET /api/openverse/search?q=&amp;category=music|sound_effect&amp;length=short|medium|long&amp;all=1&amp;page=;
 * POST /api/openverse/save {id, kind?: music | effect | voice, allow?: true}.
 */
final class Openverse {
    private Openverse() {}

    static final List<String> SAFE = List.of("cc0", "pdm", "by");
    static final long MAX_BYTES = 80L * 1024 * 1024;
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    static String api() { return Config.get("openverseApi").replaceAll("/+$", ""); }

    static boolean safe(String license) { return SAFE.contains(license.toLowerCase(Locale.ROOT)); }

    /** Why a licence needs care before posting, or "" for a safe one. */
    static String warning(String license) {
        String l = license.toLowerCase(Locale.ROOT), out = "";
        if (l.contains("nc")) out += "Non-commercial: not for monetised videos. ";
        if (l.contains("nd")) out += "No changes allowed: trimming, looping or lowering it under a voice may count as changing it. ";
        if (l.contains("sa")) out += "Share-alike: may extend to your whole video. ";
        return out.strip();
    }

    private static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", "PixelStudios/1 (local app)"), null, 30);
        if (r.status() == 429) throw new Net.PubError("Openverse says too many searches for now (it allows a limited number an hour without an account). Try again in a while.");
        if (r.status() != 200) throw new Net.PubError("Openverse answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("Openverse sent something unexpected.");
        return U.map(m);
    }

    /** A file ending from Openverse's file type, else from the file's address: mp32, mpeg, mpga → .mp3; x-wav → .wav; oga, opus → .ogg. */
    static String fileExt(String filetype, String url) {
        String t = filetype.isBlank() ? url.replaceFirst("[?#].*", "").replaceFirst(".*/", "").replaceFirst("^[^.]*$", "").replaceFirst(".*\\.", "") : filetype;
        t = t.toLowerCase(Locale.ROOT).replaceFirst("^(audio/|x-)", "").replaceFirst("^x-", "");
        return "." + switch (t) {
            case "mp32", "mp3", "mpeg", "mpga", "mpeg3" -> "mp3";
            case "wave", "wav", "vnd.wave" -> "wav";
            case "oga", "ogg", "vorbis" -> "ogg";
            case "mp4", "m4a", "mp4a" -> "m4a";
            case "aac", "flac" -> t;
            default -> t.isEmpty() ? "bin" : t.replaceAll("[^a-z0-9]", "");
        };
    }

    /** One result as the page sees it. */
    static Map<String, Object> out(Map<String, Object> x) {
        String lic = U.str(x, "license");
        return U.obj("id", U.str(x, "id"), "title", U.str(x, "title").isBlank() ? "Untitled" : U.str(x, "title"), "creator", U.str(x, "creator"),
                "creator_url", U.str(x, "creator_url"), "license", lic, "license_version", U.str(x, "license_version"), "license_url", U.str(x, "license_url"),
                "landing", U.str(x, "foreign_landing_url"), "preview", U.str(x, "url"), "filetype", U.str(x, "filetype"),
                "duration", U.num(x, "duration") / 1000.0, "category", U.str(x, "category"), "source", U.str(x, "source"),
                "attribution", U.str(x, "attribution"), "safe", safe(lic), "warning", warning(lic));
    }

    static Api.Resp search(Map<String, String> q) {
        String words = q.getOrDefault("q", "").strip();
        if (words.isEmpty() || words.length() > 200) return Api.Resp.err(400, "Type what to search for.");
        if (api().isEmpty()) return Api.Resp.err(400, "openverseApi isn't set in settings.txt.");
        StringBuilder url = new StringBuilder(api()).append("/audio/?q=").append(Net.enc(words)).append("&page_size=20&mature=false");
        if (!"1".equals(q.get("all"))) url.append("&license=cc0,pdm,by");
        if (List.of("music", "sound_effect", "podcast").contains(q.getOrDefault("category", ""))) url.append("&category=").append(q.get("category"));
        if (List.of("short", "medium", "long").contains(q.getOrDefault("length", ""))) url.append("&length=").append(q.get("length"));
        int page = 1;
        try { page = Math.max(1, Math.min(20, Integer.parseInt(q.getOrDefault("page", "1")))); } catch (NumberFormatException ignored) { /* 1 */ }
        url.append("&page=").append(page);
        try {
            Map<String, Object> d = getJson(url.toString());
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : U.maps(d.get("results"))) res.add(out(x));
            return Api.Resp.ok(U.obj("results", res, "count", d.get("result_count"), "page", (long) page, "pages", d.get("page_count")));
        } catch (Net.PubError | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't search Openverse: " + e.getMessage());
        }
    }

    static Api.Resp save(Map<String, Object> body) {
        String id = U.str(body, "id");
        if (!id.matches("[0-9a-fA-F-]{8,64}")) return Api.Resp.err(400, "Pick a result to save.");
        synchronized (Store.LOCK) {   // saved before: the same entry
            for (Map<String, Object> a : Store.AUDIO.values())
                if (U.str(a, "openverse_id").equals(id)) return Api.Resp.ok(U.obj("audio", Library.audioOut(a), "existing", true));
        }
        Path tmp = null;
        try {
            Map<String, Object> x = getJson(api() + "/audio/" + id + "/");   // its details from Openverse itself, not from the page
            Map<String, Object> o = out(x);
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow"))
                return Api.Resp.err(400, "Its licence (" + U.str(o, "license").toUpperCase(Locale.ROOT) + ") has limits: " + U.str(o, "warning") + " Save it anyway only if you've checked it's fine for this use.");
            String src = U.str(o, "preview");
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Api.Resp.err(400, "Openverse has no file for this one.");
            String ext = fileExt(U.str(o, "filetype"), src);   // Openverse's own names ("mp32", "mpeg", "x-wav"…) as a file ending
            Files.createDirectories(Library.audioDir().resolve("files"));
            tmp = Library.audioDir().resolve("files").resolve(".openverse-" + U.hex(4) + ".part");
            HttpResponse<InputStream> r = CLIENT.send(HttpRequest.newBuilder(URI.create(src)).timeout(Duration.ofSeconds(180))
                    .header("User-Agent", "PixelStudios/1 (local app)").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) return Api.Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            try (InputStream in = r.body(); var outS = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                long n = 0;
                for (int k; (k = in.read(buf)) > 0; ) {
                    n += k;
                    if (n > MAX_BYTES) throw new IOException("over 80 MB");
                    outS.write(buf, 0, k);
                }
            }
            double d = Media.duration(tmp);
            if (d <= 0) return Api.Resp.err(400, "The downloaded file couldn't be read as audio.");
            if (!Library.AUDIO_EXT.contains(ext)) {   // another kind (AIFF, Opus, WMA…): made into an MP3 the studio can use
                Path mp3 = Library.audioDir().resolve("files").resolve(".openverse-" + U.hex(4) + ".mp3");
                U.Run c = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", tmp.toString(), "-vn", "-c:a", "libmp3lame", "-q:a", "2", mp3.toString()), null);
                Files.deleteIfExists(tmp);
                tmp = mp3;
                if (c.code() != 0 || Media.duration(mp3) <= 0) return Api.Resp.err(400, "Its file (" + ext + ") couldn't be turned into an MP3.");
                ext = ".mp3";
            }
            String kind = List.of("music", "effect", "voice").contains(U.str(body, "kind")) ? U.str(body, "kind")
                    : U.str(o, "category").equals("sound_effect") ? "effect" : "music";
            synchronized (Store.LOCK) {
                Path dst = Library.freeFile(Library.audioDir().resolve("files"), U.str(o, "title"), ext);
                Files.move(tmp, dst);
                tmp = null;
                Map<String, Object> a = U.obj("id", "aud-" + U.hex(3), "name", U.str(o, "title"), "kind", kind, "file", Store.udRel(dst), "duration", d,
                        "created", U.stamp(), "note", "", "source", "openverse", "openverse_id", id, "license", U.str(o, "license"),
                        "license_version", U.str(o, "license_version"), "license_url", U.str(o, "license_url"), "creator", U.str(o, "creator"),
                        "creator_url", U.str(o, "creator_url"), "landing", U.str(o, "landing"), "credit", U.str(o, "attribution"), "license_warning", U.str(o, "warning"), "tags", List.of("openverse"));   // tagged with where it came from
                Store.AUDIO.put(U.str(a, "id"), a);
                Store.writeJson(Library.audioDir().resolve(U.str(a, "id") + ".json"), a);
                return Api.Resp.ok(U.obj("audio", Library.audioOut(a), "existing", false));
            }
        } catch (Net.PubError e) {
            return Api.Resp.err(502, "Couldn't reach Openverse: " + e.getMessage());
        } catch (IOException | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't save it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { /* best effort */ }
        }
    }

}
