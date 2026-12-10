package pixelstudios.connections.service;

import pixelstudios.catalog.Images;
import pixelstudios.connections.Sites;
import pixelstudios.connections.api.SiteExtrasService;
import pixelstudios.connections.validation.SiteUsageValidator;
import pixelstudios.http.Resp;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** A site's limit, usage and icon, and an open API's Test. */
public final class SiteExtrasServiceImpl implements SiteExtrasService {
    private static final String UA = "PixelStudios/1.0 (local video studio app)";

    /** POST /sites/&lt;id&gt;/test: asks an open API its Test address (settings.txt's 6th part, or the address the owner
     *  gave, else its address; with a 7th part, a JSON body, it's a POST) and keeps what came back: {at, ok, status, ms, type, bytes, address, preview, error?}.
     *  Called outside the studio's lock (a slow answer must not hold it up); only the result is saved under it. */
    @Override public Resp test(String sid) {
        Map<String, Object> site;
        synchronized (Store.LOCK) { site = SiteData.allSites().get(sid); }
        if (site == null) return missing();
        if (!"api".equals(U.str(site, "type"))) return Resp.err(400, "Only open APIs have a Test: a website is tried by opening it.");
        String address = U.truthy(site, "test") ? U.str(site, "test") : U.str(site, "url");
        Map<String, Object> out = U.obj("at", U.stamp(), "address", address);
        long t0 = System.nanoTime();
        try {
            String sent = U.str(site, "test_body");   // a JSON body (a GraphQL API): sent as a POST
            Net.Res r = sent.isEmpty() ? Net.request("GET", address, Map.of("Accept", "application/json, */*", "User-Agent", UA), null, 20)
                    : Net.request("POST", address, Map.of("Accept", "application/json", "Content-Type", "application/json", "User-Agent", UA), Net.bytes(sent.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 20);
            String type = r.header("content-type"), text = new String(r.body(), 0, Math.min(r.body().length, 4000), java.nio.charset.StandardCharsets.UTF_8);
            boolean json = type.contains("json"), parsed = true;
            if (json) try { Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8)); } catch (RuntimeException e) { parsed = false; }
            out.put("status", (long) r.status());
            out.put("type", type);
            out.put("bytes", (long) r.body().length);
            out.put("preview", text.replaceAll("\\s+", " ").strip().substring(0, Math.min(300, text.replaceAll("\\s+", " ").strip().length())));
            out.put("ok", r.status() >= 200 && r.status() < 300 && parsed);
            if (r.status() >= 300 && r.status() < 400) out.put("error", "It answered with a redirect (" + r.status() + ") to " + r.header("location") + ": use that as its Test address.");
            else if (r.status() >= 400) out.put("error", "It answered " + r.status() + (r.status() == 429 ? " (too many requests: try again later)" : ""));
            else if (!parsed) out.put("error", "It said JSON, but what came back isn't JSON.");
        } catch (Net.PubError e) {
            out.put("ok", false);
            out.put("error", e.getMessage());
        }
        out.put("ms", (System.nanoTime() - t0) / 1_000_000);
        synchronized (Store.LOCK) {
            Map<String, Object> s = new LinkedHashMap<>(U.map(Store.SITE_SETTINGS.get(sid)));
            s.put("last_test", out);
            Sites.saveSettings(sid, s);
        }
        return Resp.ok(out);
    }

    @Override public Resp saveLimit(String id, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = settings(id);
        if (U.truthy(body, "reset")) s.remove("limit");
        else {
            String bad = SiteUsageValidator.limitError(body);
            if (bad != null) return Resp.err(400, bad);
            s.put("limit", U.obj("count", (long) U.num(body, "count"), "per", U.str(body, "per")));
        }
        Sites.saveSettings(id, s);
        return Resp.ok(U.obj("limit", Sites.limit(id), "used", Sites.used(id, U.str(Sites.limit(id), "per"))));
    }

    @Override public Resp saveUsage(String id, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(id)) return missing();
        if (body.containsKey("set")) {   // {set: n}: how many were used in the current period, as the owner counts them
            String bad = SiteUsageValidator.setError(body);
            if (bad != null) return Resp.err(400, bad);
            synchronized (Store.LOCK) { Sites.setUsed(id, (long) U.num(body, "set")); }
            return Resp.ok(U.obj("used", Sites.used(id, U.str(Sites.limit(id), "per"))));
        }
        int add = (int) U.num(body, "add");
        if (add != 1 && add != -1) return Resp.err(400, "add must be 1 or -1, or send {set: n}.");
        synchronized (Store.LOCK) { Sites.record(id, add); }
        return Resp.ok(U.obj("used", Sites.used(id, U.str(Sites.limit(id), "per"))));
    }

    @Override public Resp saveIcon(String id, Path upload, String filename) throws IOException {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = settings(id);
        if (upload == null || !Images.EXT.contains(FileTypes.ext(Path.of(filename)))) return Resp.err(400, "Choose a picture.");
        String saved = Images.saveTo(SiteData.iconsDir(), upload, filename, id, 256);
        Images.delete(U.str(s, "icon"));
        s.put("icon", saved);
        Sites.saveSettings(id, s);
        return Resp.ok(U.obj("icon", "/user-data/" + saved));
    }

    @Override public Resp removeIcon(String id) throws IOException {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = settings(id);
        Images.delete(U.str(s, "icon"));
        s.remove("icon");
        Sites.saveSettings(id, s);
        return Resp.ok(U.obj("ok", true));
    }

    @Override public Resp unanswered(String id) { return SiteData.allSites().containsKey(id) ? null : missing(); }

    /** A copy of the owner's own settings of a site, to change and save. */
    private static Map<String, Object> settings(String id) { return new LinkedHashMap<>(U.map(Store.SITE_SETTINGS.get(id))); }

    private static Resp missing() { return Resp.err(404, "No such site."); }
}
