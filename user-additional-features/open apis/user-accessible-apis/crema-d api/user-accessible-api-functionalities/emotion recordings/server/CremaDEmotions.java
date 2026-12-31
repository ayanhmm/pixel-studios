package pixelstudios.addons.openapis.cremad.emotions;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CREMA-D's recordings of actors, through Hugging Face's free dataset search. GET /api/crema-d/search?emotion=angry|sad|
 * fear|happy|disgust|neutral&amp;gender=female|male&amp;strength=30|60|80&amp;q=&amp;page= (the clearest first, by the
 * listeners' rating of that emotion); POST /api/crema-d/save {id, emotion?} (into Catalog → Audios, once).
 */
final class CremaDEmotions {
    private CremaDEmotions() {}

    static final long MAX_BYTES = 10L * 1024 * 1024;
    static final int PER_PAGE = 20;
    /** Each emotion (its column in the dataset) and how it is said in a name. */
    static final Map<String, String> EMOTIONS = emotions();
    private static final String ID = "\\d{4}_[A-Z]{3}_[A-Z]{3}_[A-Z]{2}", CREMAD_ID = "cremad_id";

    private static Map<String, String> emotions() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("angry", "Angry");
        m.put("sad", "Sad");
        m.put("fear", "Afraid");
        m.put("happy", "Happy");
        m.put("disgust", "Disgusted");
        m.put("neutral", "Calm");
        return m;
    }

    private static String api() { return Config.get("cremadApi").replaceAll("/+$", ""); }

    /** One page of rows that match: a sleeping search is asked once more, then said in plain words. */
    private static Map<String, Object> rows(String where, String order, int offset, int length) throws Net.PubError {
        String url = api() + "/filter?dataset=" + Net.enc(Config.get("cremadDataset")) + "&config=default&split=train&where=" + Net.enc(where)
                + (order.isEmpty() ? "" : "&orderby=" + Net.enc(order)) + "&offset=" + offset + "&length=" + length;
        Net.Res r = null;
        for (int i = 0; i < 2; i++) {
            r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", "PixelStudios/1 (local app)"), null, 60);
            if (r.status() != 503) break;
        }
        if (r.status() == 503) throw new Net.PubError("its free search was asleep and is waking up. Try again in half a minute.");
        if (r.status() == 429) throw new Net.PubError("too many searches for now. Try again in a while.");
        if (r.status() != 200) throw new Net.PubError("it answered " + r.status() + ".");
        if (!(Json.parse(new String(r.body(), StandardCharsets.UTF_8)) instanceof Map<?, ?> m)) throw new Net.PubError("it sent something unexpected.");
        return Util.map(m);
    }

    /** One recording as the page sees it; emotion: the one searched for, or "" for the one listeners heard most. */
    private static Map<String, Object> out(Map<String, Object> row, String emotion) {
        String id = Util.str(row, Keys.FILE).replaceFirst("\\.wav$", ""), heard = emotion;
        if (heard.isEmpty()) for (String e : EMOTIONS.keySet()) if (heard.isEmpty() || Util.num(row, e) > Util.num(row, heard)) heard = e;
        boolean woman = Util.str(row, "gender").equalsIgnoreCase("female");
        List<Map<String, Object>> files = Util.maps(row.get(Keys.AUDIO));
        String actor = id.length() > 4 ? id.substring(0, 4) : id;
        return Util.obj(Keys.ID, id, Keys.TITLE, EMOTIONS.get(heard) + (woman ? " woman" : " man") + ", actor " + actor, Keys.EMOTION, heard, "gender", woman ? "female" : "male",
                "actor", actor, Keys.TEXT, Util.str(row, "transcription"), "rating", Math.round(Util.num(row, heard) * 100),
                Keys.PREVIEW, files.isEmpty() ? "" : Util.webUrl(files.get(0).get("src")),
                OpenApiKeys.LICENSE, "odbl", OpenApiKeys.LICENSE_VERSION, "1.0", OpenApiKeys.LICENSE_URL, Config.get("cremadLicence"), OpenApiKeys.LANDING, Config.get("cremadSite"), OpenApiKeys.SAFE, true);
    }

    static Response search(Map<String, String> q) {
        String emotion = q.getOrDefault(Keys.EMOTION, ""), gender = q.getOrDefault("gender", ""), strength = q.getOrDefault("strength", "30"), words = q.getOrDefault(Keys.Q, "").strip();
        if (!EMOTIONS.containsKey(emotion)) return Response.err(400, "emotion must be one of " + String.join(", ", EMOTIONS.keySet()) + ".");
        if (!List.of("", "female", "male").contains(gender)) return Response.err(400, "gender must be female or male.");
        if (!strength.matches("\\d{1,2}|100")) return Response.err(400, "strength must be a number from 0 to 100.");
        if (!words.matches("[\\p{L}\\p{N} '.,?!-]{0,80}")) return Response.err(400, "Search for plain words, at most 80 characters.");
        int page;
        try { page = Math.max(1, Math.min(400, Integer.parseInt(q.getOrDefault(OpenApiKeys.PAGE, "1")))); } catch (NumberFormatException e) { page = 1; }
        if (api().isEmpty()) return Response.err(400, "cremadApi isn't set in the CREMA-D add-on's addresses.json.");
        String where = "\"" + emotion + "\">=" + Integer.parseInt(strength) / 100.0
                + (gender.isEmpty() ? "" : " AND \"gender\"='" + (gender.equals("female") ? "Female" : "Male") + "'")
                + (words.isEmpty() ? "" : " AND \"transcription\" ILIKE '%" + words.replace("'", "''") + "%'");
        try {
            Map<String, Object> d = rows(where, "\"" + emotion + "\" DESC", (page - 1) * PER_PAGE, PER_PAGE);
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : Util.maps(d.get("rows"))) res.add(out(Util.map(x.get("row")), emotion));
            long count = (long) Util.num(d, "num_rows_total");
            return Response.ok(Util.obj(Keys.RESULTS, res, Keys.COUNT, count, OpenApiKeys.PAGE, (long) page, OpenApiKeys.PAGES, (count + PER_PAGE - 1) / PER_PAGE));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search CREMA-D: " + e.getMessage());
        }
    }

    static Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID), emotion = Util.str(body, Keys.EMOTION);
        if (!id.matches(ID)) return Response.err(400, "Pick a recording to save.");
        if (!emotion.isEmpty() && !EMOTIONS.containsKey(emotion)) return Response.err(400, "emotion must be one of " + String.join(", ", EMOTIONS.keySet()) + ".");
        synchronized (Store.LOCK) {
            Response had = saved(id);
            if (had != null) return had;
        }
        Path tmp = null;
        try {
            List<Map<String, Object>> found = Util.maps(rows("\"file\"='" + id + ".wav'", "", 0, 1).get("rows"));   // its details from the dataset, not from the page
            if (found.isEmpty()) return Response.err(404, "CREMA-D has no recording " + id + ".");
            Map<String, Object> o = out(Util.map(found.get(0).get("row")), emotion);
            String src = Util.str(o, Keys.PREVIEW);
            if (src.isEmpty()) return Response.err(502, "CREMA-D sent no file for this one.");
            Path files = Library.audioDir().resolve("files");
            Files.createDirectories(files);
            tmp = files.resolve(".crema-d-" + Util.hex(4) + ".part");
            HttpResponse<InputStream> r = Net.fetchFile(src, api(), Map.of("User-Agent", "PixelStudios/1 (local app)"), Duration.ofSeconds(60));
            if (r.statusCode() != 200) return Response.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            Net.copyCapped(r.body(), tmp, MAX_BYTES, "over " + (MAX_BYTES / 1_000_000) + " MB");
            double d = Probe.duration(tmp);
            if (d <= 0) return Response.err(400, "The downloaded file couldn't be read as audio.");
            synchronized (Store.LOCK) {
                Response had = saved(id);   // pressed twice: the first one's entry
                if (had != null) return had;
                Path dst = MediaStore.freeFile(files, Util.str(o, Keys.TITLE), ".wav");
                Files.move(tmp, dst);
                tmp = null;
                Map<String, Object> a = entry(o, id, dst, d);
                Store.putAudio(Util.str(a, Keys.ID), a);
                MediaStore.saveAudio(a);
                return Response.ok(Util.obj(Keys.AUDIO, Library.audioOut(a), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "CREMA-D");
        } finally {
            Util.deleteQuietly(tmp);
        }
    }

    private static Response saved(String id) {
        for (Map<String, Object> a : Store.AUDIO.values())
            if (Util.str(a, CREMAD_ID).equals(id)) return Response.ok(Util.obj(Keys.AUDIO, Library.audioOut(a), OpenApiKeys.EXISTING, true));
        return null;
    }

    /** What is kept in the Library: named, described and tagged so any video can find it. */
    private static Map<String, Object> entry(Map<String, Object> o, String id, Path file, double seconds) {
        String heard = EMOTIONS.get(Util.str(o, Keys.EMOTION)).toLowerCase(java.util.Locale.ROOT), who = Util.str(o, "gender").equals("female") ? "woman" : "man";
        return Util.obj(Keys.ID, Util.newId("aud"), Keys.NAME, Util.str(o, Keys.TITLE), Keys.KIND, "voice", Keys.FILE, UserData.relative(file), Keys.DURATION, seconds,
                Keys.CREATED, Util.stamp(), Keys.NOTE, "", Keys.DESCRIPTION, "An actor (a " + who + ") sounding " + heard + ", saying: \"" + Util.str(o, Keys.TEXT) + "\" Listeners' rating for this emotion: "
                        + o.get("rating") + "%. For the emotion of a line only, not a voice to copy.",
                Keys.TAGS, new ArrayList<Object>(List.of("emotion recording", heard, who)), Keys.SOURCE, "crema-d", CREMAD_ID, id, Keys.EMOTION, Util.str(o, Keys.EMOTION),
                OpenApiKeys.LICENSE, "odbl", OpenApiKeys.LICENSE_VERSION, "1.0", OpenApiKeys.LICENSE_URL, Util.str(o, OpenApiKeys.LICENSE_URL), OpenApiKeys.CREATOR, "actor " + Util.str(o, "actor"),
                OpenApiKeys.LANDING, Util.str(o, OpenApiKeys.LANDING), Keys.CREDIT, "Emotion reference: CREMA-D (Cao et al., 2014), recording " + id + ", Open Database License 1.0. " + Util.str(o, OpenApiKeys.LANDING),
                OpenApiKeys.LICENSE_WARNING, "");
    }
}
