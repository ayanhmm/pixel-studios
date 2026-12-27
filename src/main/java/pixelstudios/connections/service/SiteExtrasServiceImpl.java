package pixelstudios.connections.service;

import pixelstudios.config.Config;
import pixelstudios.connections.SiteSettings;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Images;
import pixelstudios.connections.Sites;
import pixelstudios.connections.api.SiteExtrasService;
import pixelstudios.connections.validation.SiteUsageValidator;
import pixelstudios.http.Response;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.util.FileTypes;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** A site's limit, usage, usage notes and icon, and an open API's Test. */
public final class SiteExtrasServiceImpl implements SiteExtrasService {
    private static final String UA = "PixelStudios/1.0 (local video studio app)";

    /** POST /sites/&lt;id&gt;/test: asks an open API its Test address (its config file's "testUrl", or the address the owner
     *  gave, else its address; with a "testBody", a JSON text, it's a POST) and keeps what came back: {at, ok, status, ms, type, bytes, address, preview, error?}.
     *  Called outside the studio's lock (a slow answer must not hold it up); only the result is saved under it. */
    @Override public Response test(String sid) {
        Map<String, Object> site;
        synchronized (Store.LOCK) { site = SiteData.allSites().get(sid); }
        if (site == null) return missing();
        if (!"api".equals(Util.str(site, Keys.TYPE))) return Response.err(400, "Only open APIs have a Test: a website is tried by opening it.");
        String address = Util.truthy(site, Keys.TEST) ? Util.str(site, Keys.TEST) : Util.str(site, Keys.URL);
        Map<String, Object> out = Util.obj(Keys.AT, Util.stamp(), Keys.ADDRESS, address);
        long t0 = System.nanoTime();
        try {
            String sent = Util.str(site, Keys.TEST_BODY);   // a JSON body (a GraphQL API): sent as a POST
            Net.Res r = sent.isEmpty() ? Net.request("GET", address, Map.of("Accept", "application/json, */*", "User-Agent", UA), null, 20)
                    : Net.request("POST", address, Map.of("Accept", "application/json", "Content-Type", "application/json", "User-Agent", UA), Net.bytes(sent.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 20);
            String type = r.header("content-type"), text = new String(r.body(), 0, Math.min(r.body().length, 4000), java.nio.charset.StandardCharsets.UTF_8);
            boolean json = type.contains("json"), parsed = true;
            if (json) try { Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8)); } catch (RuntimeException e) { parsed = false; }
            out.put(Keys.STATUS, (long) r.status());
            out.put(Keys.TYPE, type);
            out.put(Keys.BYTES, (long) r.body().length);
            out.put(Keys.PREVIEW, text.replaceAll("\\s+", " ").strip().substring(0, Math.min(300, text.replaceAll("\\s+", " ").strip().length())));
            out.put(Keys.OK, r.status() >= 200 && r.status() < 300 && parsed);
            if (r.status() >= 300 && r.status() < 400) out.put(Keys.ERROR, "It answered with a redirect (" + r.status() + ") to " + r.header("location") + ": use that as its Test address.");
            else if (r.status() >= 400) out.put(Keys.ERROR, "It answered " + r.status() + (r.status() == 429 ? " (too many requests: try again later)" : ""));
            else if (!parsed) out.put(Keys.ERROR, "It said JSON, but what came back isn't JSON.");
        } catch (Net.PubError e) {
            out.put(Keys.OK, false);
            out.put(Keys.ERROR, e.getMessage());
        }
        out.put(Keys.MS, (System.nanoTime() - t0) / 1_000_000);
        synchronized (Store.LOCK) {
            Map<String, Object> s = SiteSettings.copy(sid);
            s.put(Keys.LAST_TEST, out);
            Sites.saveSettings(sid, s);
        }
        return Response.ok(out);
    }

    @Override public Response saveLimit(String id, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = SiteSettings.copy(id);
        if (Util.truthy(body, Keys.RESET)) s.remove(ConnectionKeys.LIMIT);
        else {
            String bad = SiteUsageValidator.limitError(body);
            if (bad != null) return Response.err(400, bad);
            s.put(ConnectionKeys.LIMIT, Util.obj(Keys.COUNT, (long) Util.num(body, Keys.COUNT), ConnectionKeys.PER, Util.str(body, ConnectionKeys.PER)));
        }
        Sites.saveSettings(id, s);
        return Response.ok(Util.obj(ConnectionKeys.LIMIT, Sites.limit(id), Keys.USED, Sites.used(id, Util.str(Sites.limit(id), ConnectionKeys.PER))));
    }

    @Override public Response saveUsage(String id, Map<String, Object> body) {
        if (!SiteData.allSites().containsKey(id)) return missing();
        if (body.containsKey(Keys.SET)) {   // {set: n}: how many were used in the current period, as the owner counts them
            String bad = SiteUsageValidator.setError(body);
            if (bad != null) return Response.err(400, bad);
            synchronized (Store.LOCK) { Sites.setUsed(id, (long) Util.num(body, Keys.SET)); }
            return Response.ok(Util.obj(Keys.USED, Sites.used(id, Util.str(Sites.limit(id), ConnectionKeys.PER))));
        }
        int add = (int) Util.num(body, Keys.ADD);
        if (add != 1 && add != -1) return Response.err(400, "add must be 1 or -1, or send {set: n}.");
        synchronized (Store.LOCK) { Sites.record(id, add); }
        return Response.ok(Util.obj(Keys.USED, Sites.used(id, Util.str(Sites.limit(id), ConnectionKeys.PER))));
    }

    @Override public Response saveUsageNotes(String id, Map<String, Object> body) {
        Map<String, Object> site = SiteData.allSites().get(id);
        if (site == null) return missing();
        if (Util.truthy(site, Keys.LOCAL)) return Response.err(400, "A model on this computer keeps its notes with it: POST /local-models {id, usage_notes}.");
        String bad = UsageNotes.error(body);
        if (bad != null) return Response.err(400, bad);
        String builtIn = Config.siteUsageNotes().getOrDefault(id, "");
        Map<String, Object> s = SiteSettings.copy(id), out = new LinkedHashMap<>();
        UsageNotes.keep(s, body, builtIn);
        Sites.saveSettings(id, s);
        UsageNotes.addOut(out, SiteSettings.usageNotes(id), builtIn);
        return Response.ok(out);
    }

    @Override public Response saveIcon(String id, Path upload, String filename) throws IOException {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = SiteSettings.copy(id);
        if (upload == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(filename)))) return Response.err(400, "Choose a picture.");
        String saved = Images.saveTo(SiteData.iconsDir(), upload, filename, id, 256);
        Images.delete(Util.str(s, Keys.ICON));
        s.put(Keys.ICON, saved);
        Sites.saveSettings(id, s);
        return Response.ok(Util.obj(Keys.ICON, "/user-data/" + saved));
    }

    @Override public Response removeIcon(String id) throws IOException {
        if (!SiteData.allSites().containsKey(id)) return missing();
        Map<String, Object> s = SiteSettings.copy(id);
        Images.delete(Util.str(s, Keys.ICON));
        s.remove(Keys.ICON);
        Sites.saveSettings(id, s);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response unanswered(String id) { return SiteData.allSites().containsKey(id) ? null : missing(); }

    private static Response missing() { return Response.err(404, "No such site."); }
}
