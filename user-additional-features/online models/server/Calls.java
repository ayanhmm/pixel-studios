package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the company askers share (2027-01-01): a request with their own headers, a JSON answer, waiting for a long job, and
 *  fetching what it made. A key goes only in the headers each asker names, to its own company's address. */
final class Calls {
    private Calls() {}

    /** Where a definition's own fields are saved in its entry (like Cloudflare's account id). */
    static final String FIELDS = "fields";
    /** How long to wait between looks at a long job (video, clips, renders). Tests make it 0, so no test waits. */
    static volatile long pollMillis = pollWait();

    private static long pollWait() {
        try { return Math.max(0, Long.parseLong(System.getenv().getOrDefault("PIXEL_STUDIOS_POLL_MS", "5000"))); } catch (NumberFormatException e) { return 5000; }
    }

    static Net.Res post(String url, Map<String, String> headers, String type, byte[] body, int timeout) throws Net.PubError {
        Map<String, String> h = new LinkedHashMap<>(headers);
        h.put("Content-Type", type);
        return Net.request("POST", url, h, Net.bytes(body), timeout);
    }

    static Net.Res postJson(String url, Map<String, String> headers, Object body, int timeout) throws Net.PubError {
        return post(url, headers, "application/json", Json.write(body).getBytes(StandardCharsets.UTF_8), timeout);
    }

    static Net.Res get(String url, Map<String, String> headers, int timeout) throws Net.PubError {
        return Net.request("GET", url, headers, null, timeout);
    }

    static Map<String, Object> json(Net.Res r) { return Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))); }

    static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

    static byte[] unb64(String s) { return Base64.getDecoder().decode(s.replaceFirst("^data:[^,]*,", "")); }

    /** Waits, then the next look, while a job runs; false once its time is up. */
    static boolean waitMore(long since, int timeout) throws InterruptedException {
        if (System.currentTimeMillis() - since > timeout * 1000L) return false;
        if (pollMillis > 0) Thread.sleep(pollMillis);
        return true;
    }

    /**
     * What a company made, from the address it answered with: no key is sent. Only https, or the loopback address when the
     * company itself is asked there (the tests' stand-ins), since the address comes from the company's answer.
     */
    static Answer fetch(Asked q, String url, String missingType) throws InterruptedException {
        URI u;
        try { u = URI.create(url); } catch (IllegalArgumentException e) { return Answer.no(502, q.company() + " answered with an address the studio can't open."); }
        boolean loop = List.of("127.0.0.1", "localhost").contains(String.valueOf(u.getHost())) && q.address().startsWith("http://127.0.0.1");
        if (!"https".equals(u.getScheme()) && !loop) return Answer.no(502, q.company() + " answered with an address that isn't https: the studio didn't open it.");
        try {
            Net.Res r = get(url, Map.of(), q.timeout());
            if (r.status() != 200) return Answer.no(502, q.company() + " made it, but it couldn't be downloaded (" + r.status() + "). Try again.");
            String t = r.header("Content-Type").split(";")[0].strip();
            return Answer.made(r.body(), t.isEmpty() || t.equals("application/octet-stream") ? missingType : t);
        } catch (Net.PubError e) {
            return Answer.no(502, q.company() + " made it, but it couldn't be downloaded. " + e.getMessage());
        }
    }
}
