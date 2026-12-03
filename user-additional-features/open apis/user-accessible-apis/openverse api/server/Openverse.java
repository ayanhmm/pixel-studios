package pixelstudios;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * What the two Openverse folders (pictures, sounds) share: its address ({@code openverseApi}, in this folder's
 * settings.txt), licences and their warnings, the filters both searches take, and "more like this". The studio itself
 * has none of it. GET /api/openverse/related?kind=audio|images&amp;id= (more like one result).
 */
final class Openverse {
    private Openverse() {}

    static final List<String> SAFE = List.of("cc0", "pdm", "by");
    static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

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

    static Map<String, Object> getJson(String url) throws Net.PubError {
        Net.Res r = Net.request("GET", url, Map.of("Accept", "application/json", "User-Agent", "PixelStudios/1 (local app)"), null, 30);
        if (r.status() == 429) throw new Net.PubError("Openverse says too many searches for now (it allows a limited number an hour without an account). Try again in a while.");
        if (r.status() != 200) throw new Net.PubError("Openverse answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("Openverse sent something unexpected.");
        return U.map(m);
    }

    /** Tags as their names (with how sure a machine was, for machine-made ones). */
    static List<Object> tagsOf(Map<String, Object> x) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> t : U.maps(x.get("tags"))) {
            if (U.str(t, "name").isBlank() || out.size() >= 15) continue;
            out.add(t.get("accuracy") instanceof Number n ? U.obj("name", U.str(t, "name"), "accuracy", Math.round(n.doubleValue() * 100) / 100.0) : U.obj("name", U.str(t, "name")));
        }
        return out;
    }

    /** The filters both kinds share, as Openverse's own parameters (checked: only known words and names). */
    static String common(Map<String, String> q, StringBuilder url) {
        for (String k : List.of("source", "excluded_source")) {
            String v = q.getOrDefault(k, "").strip().toLowerCase(Locale.ROOT);
            if (v.isEmpty()) continue;
            if (!v.matches("[a-z0-9_.,-]{1,200}")) return k + " must be source names separated by commas, like jamendo,ccmixter";
            url.append('&').append(k).append('=').append(Net.enc(v));
        }
        String lt = q.getOrDefault("license_type", "").strip().toLowerCase(Locale.ROOT);
        if (!lt.isEmpty()) {
            if (!lt.matches("(commercial|modification|all|all-cc)(,(commercial|modification|all|all-cc))*")) return "license_type must be commercial, modification (or both, with a comma)";
            url.append("&license_type=").append(lt);
        }
        String ext = q.getOrDefault("extension", "").strip().toLowerCase(Locale.ROOT);
        if (!ext.isEmpty()) {
            if (!ext.matches("[a-z0-9]{2,5}(,[a-z0-9]{2,5})*")) return "extension must be file endings like mp3 or jpg";
            if (ext.matches("(.*,)?mp3(,.*)?") && !ext.contains("mp32")) ext += ",mp32";   // Openverse calls Jamendo's MP3s "mp32"
            url.append("&extension=").append(ext);
        }
        return null;
    }

    static int page(Map<String, String> q) {
        try { return Math.max(1, Math.min(20, Integer.parseInt(q.getOrDefault("page", "1")))); } catch (NumberFormatException e) { return 1; }
    }

    /** More like one result: GET …/related?kind=audio|images&id=. */
    static Api.Resp related(String kind, Map<String, String> q, UnaryOperator<Map<String, Object>> shown) {
        String id = q.getOrDefault("id", "");
        if (!id.matches("[0-9a-fA-F-]{8,64}")) return Api.Resp.err(400, "Say which result (id).");
        if (api().isEmpty()) return Api.Resp.err(400, "openverseApi isn't set in settings.txt.");
        try {
            Map<String, Object> d = getJson(api() + "/" + kind + "/" + id + "/related/");
            List<Object> res = new ArrayList<>();
            for (Map<String, Object> x : U.maps(d.get("results"))) if (kind.equals("audio") || safe(U.str(x, "license")) || "1".equals(q.get("all"))) res.add(shown.apply(x));
            return Api.Resp.ok(U.obj("results", res));
        } catch (Net.PubError | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't ask Openverse: " + e.getMessage());
        }
    }
}
