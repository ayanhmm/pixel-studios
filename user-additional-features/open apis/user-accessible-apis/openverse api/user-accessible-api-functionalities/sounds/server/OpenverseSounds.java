package pixelstudios.addons.openapis.openverse.sounds;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Probe;
import pixelstudios.http.Resp;
import pixelstudios.addons.openapis.openverse.Openverse;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Openverse music and sounds. GET /api/openverse/search?q=&amp;category=music|sound_effect&amp;length=short|medium|long
 * &amp;all=1&amp;page=&amp;source=jamendo,ccmixter…&amp;excluded_source=&amp;extension=mp3|wav|…&amp;license_type=commercial,modification;
 * POST /api/openverse/save {id, kind?: music | effect | voice, allow?: true} (into Catalog → Audios). By default only
 * licences that allow commercial use and changes are shown and saved; others only when asked for, and marked.
 */
final class OpenverseSounds {
    private OpenverseSounds() {}

    static final long MAX_BYTES = 80L * 1024 * 1024;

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
        String lic = U.str(x, OpenApiKeys.LICENSE);
        return U.obj(Keys.ID, U.str(x, Keys.ID), Keys.TITLE, U.str(x, Keys.TITLE).isBlank() ? "Untitled" : U.str(x, Keys.TITLE), OpenApiKeys.CREATOR, U.str(x, OpenApiKeys.CREATOR),
                OpenApiKeys.CREATOR_URL, U.webUrl(x.get(OpenApiKeys.CREATOR_URL)), OpenApiKeys.LICENSE, lic, OpenApiKeys.LICENSE_VERSION, U.str(x, OpenApiKeys.LICENSE_VERSION), OpenApiKeys.LICENSE_URL, U.webUrl(x.get(OpenApiKeys.LICENSE_URL)),
                OpenApiKeys.LANDING, U.webUrl(x.get(OpenApiKeys.FOREIGN_LANDING_URL)), Keys.PREVIEW, U.str(x, Keys.URL), OpenApiKeys.FILETYPE, U.str(x, OpenApiKeys.FILETYPE),
                Keys.DURATION, U.num(x, Keys.DURATION) / 1000.0, Keys.CATEGORY, U.str(x, Keys.CATEGORY), Keys.SOURCE, U.str(x, Keys.SOURCE),
                OpenApiKeys.ATTRIBUTION, U.str(x, OpenApiKeys.ATTRIBUTION), OpenApiKeys.SAFE, Openverse.safe(lic), Keys.WARNING, Openverse.warning(lic),
                Keys.TAGS, Openverse.tagsOf(x), OpenApiKeys.GENRES, x.get(OpenApiKeys.GENRES) instanceof List<?> g ? g : List.of(), OpenApiKeys.BIT_RATE, x.get(OpenApiKeys.BIT_RATE));
    }

    static Resp search(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 200) return Resp.err(400, "Type what to search for.");
        if (Openverse.api().isEmpty()) return Resp.err(400, "openverseApi isn't set in its add-on's addresses.json.");
        StringBuilder url = new StringBuilder(Openverse.api()).append("/audio/?q=").append(Net.enc(words)).append("&page_size=20&mature=false");
        if (!"1".equals(q.get(Keys.ALL))) url.append("&license=cc0,pdm,by");
        // Freesound's sounds carry no category on Openverse, so "sound effects from Freesound" is Freesound alone
        boolean onlyFreesound = q.getOrDefault(Keys.SOURCE, "").strip().equalsIgnoreCase("freesound");
        if (List.of("music", "sound_effect", "podcast").contains(q.getOrDefault(Keys.CATEGORY, "")) && !(onlyFreesound && "sound_effect".equals(q.get(Keys.CATEGORY)))) url.append("&category=").append(q.get(Keys.CATEGORY));
        // the studio's lengths (short: under 30 s, medium: 30 s–2 min, long: over 2 min) in Openverse's own groups, which are
        // cut differently (shortest < 30 s, short 30 s–2 min, medium 2–10 min, long > 10 min); sent as they were, "short"
        // gave 30 s–2 min sounds (2026-12-01)
        String len = Map.of("short", "shortest", "medium", "short", "long", "medium,long").get(q.getOrDefault(Keys.LENGTH, ""));
        if (len != null) url.append("&length=").append(len);
        String bad = Openverse.common(q, url);
        if (bad != null) return Resp.err(400, bad);
        int page = Openverse.page(q);
        url.append("&page=").append(page);
        try {
            Map<String, Object> d = Openverse.getJson(url.toString());
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : U.maps(d.get(Keys.RESULTS))) res.add(out(x));
            return Resp.ok(U.obj(Keys.RESULTS, res, Keys.COUNT, d.get(OpenApiKeys.RESULT_COUNT), OpenApiKeys.PAGE, (long) page, OpenApiKeys.PAGES, d.get(OpenApiKeys.PAGE_COUNT)));
        } catch (Net.PubError | RuntimeException e) {
            return Resp.err(502, "Couldn't search Openverse: " + e.getMessage());
        }
    }

    static Resp save(Map<String, Object> body) {
        String id = U.str(body, Keys.ID);
        if (!id.matches("[0-9a-fA-F-]{8,64}")) return Resp.err(400, "Pick a result to save.");
        synchronized (Store.LOCK) {   // saved before: the same entry
            for (Map<String, Object> a : Store.AUDIO.values())
                if (U.str(a, OpenApiKeys.OPENVERSE_ID).equals(id)) return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a), OpenApiKeys.EXISTING, true));
        }
        Path tmp = null;
        try {
            Map<String, Object> x = Openverse.getJson(Openverse.api() + "/audio/" + id + "/");   // its details from Openverse itself, not from the page
            Map<String, Object> o = out(x);
            if (!U.truthy(o, OpenApiKeys.SAFE) && !U.truthy(body, Keys.ALLOW))
                return Resp.err(400, "Its licence (" + U.str(o, OpenApiKeys.LICENSE).toUpperCase(Locale.ROOT) + ") has limits: " + U.str(o, Keys.WARNING) + " Save it anyway only if you've checked it's fine for this use.");
            String src = U.str(o, Keys.PREVIEW);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Resp.err(400, "Openverse has no file for this one.");
            String ext = fileExt(U.str(o, OpenApiKeys.FILETYPE), src);   // Openverse's own names ("mp32", "mpeg", "x-wav"…) as a file ending
            Files.createDirectories(Library.audioDir().resolve("files"));
            tmp = Library.audioDir().resolve("files").resolve(".openverse-" + U.hex(4) + ".part");
            HttpResponse<InputStream> r = Net.fetchFile(src, Openverse.api(), Map.of("User-Agent", "PixelStudios/1 (local app)"), Duration.ofSeconds(180));   // (code review 2026-12-08 #47) https, no redirect to this Mac
            if (r.statusCode() != 200) return Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), tmp, MAX_BYTES, "over " + (MAX_BYTES / 1_000_000) + " MB");
            double d = Probe.duration(tmp);
            if (d <= 0) return Resp.err(400, "The downloaded file couldn't be read as audio.");
            if (!FileTypes.AUDIO_EXT.contains(ext)) {   // another kind (AIFF, Opus, WMA…): made into an MP3 the studio can use
                Path mp3 = Library.audioDir().resolve("files").resolve(".openverse-" + U.hex(4) + ".mp3");
                U.Run c = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", tmp.toString(), "-vn", "-c:a", "libmp3lame", "-q:a", "2", mp3.toString()), null);
                Files.deleteIfExists(tmp);
                tmp = mp3;
                if (c.code() != 0 || Probe.duration(mp3) <= 0) return Resp.err(400, "Its file (" + ext + ") couldn't be turned into an MP3.");
                ext = ".mp3";
            }
            String kind = List.of("music", "effect", "voice").contains(U.str(body, Keys.KIND)) ? U.str(body, Keys.KIND)
                    : U.str(o, Keys.CATEGORY).equals("sound_effect") ? "effect" : "music";
            synchronized (Store.LOCK) {
                Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), U.str(o, Keys.TITLE), ext);
                Files.move(tmp, dst);
                tmp = null;
                Map<String, Object> a = U.obj(Keys.ID, U.newId("aud"), Keys.NAME, U.str(o, Keys.TITLE), Keys.KIND, kind, Keys.FILE, UserData.relative(dst), Keys.DURATION, d,
                        Keys.CREATED, U.stamp(), Keys.NOTE, "", Keys.SOURCE, "openverse", OpenApiKeys.OPENVERSE_ID, id, OpenApiKeys.LICENSE, U.str(o, OpenApiKeys.LICENSE),
                        OpenApiKeys.LICENSE_VERSION, U.str(o, OpenApiKeys.LICENSE_VERSION), OpenApiKeys.LICENSE_URL, U.str(o, OpenApiKeys.LICENSE_URL), OpenApiKeys.CREATOR, U.str(o, OpenApiKeys.CREATOR),
                        OpenApiKeys.CREATOR_URL, U.str(o, OpenApiKeys.CREATOR_URL), OpenApiKeys.LANDING, U.str(o, OpenApiKeys.LANDING), Keys.CREDIT, U.str(o, OpenApiKeys.ATTRIBUTION), OpenApiKeys.LICENSE_WARNING, U.str(o, Keys.WARNING), Keys.TAGS, new ArrayList<Object>());   // where it came from is its source
                Store.putAudio(U.str(a, Keys.ID), a);
                MediaStore.saveAudio(a);
                return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Resp.saveFailed(e, "Openverse");
        } finally {
            U.deleteQuietly(tmp);
        }
    }
}
