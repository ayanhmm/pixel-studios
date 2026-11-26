package reelstudio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The /api routes. Everything that changes the model runs under Store.LOCK; network calls run outside it. */
public final class Api {
    private Api() {}

    public record Resp(int status, Object body) {
        static Resp ok(Object b) { return new Resp(200, b); }
        static Resp err(int s, String m) { return new Resp(s, U.obj("error", m)); }
    }

    /** One request. body = parsed JSON (or empty), raw = the bytes, upload = a streamed file for clip uploads. */
    public record Req(String method, List<String> parts, Map<String, Object> body, byte[] raw, Path upload, String filename) {
        boolean is(String m, String... p) { return method.equals(m) && parts.equals(List.of(p)); }
    }

    public static Resp handle(Req q) throws IOException {
        Resp r;
        synchronized (Store.LOCK) { r = locked(q); }
        if (r != null) return r;
        return Resp.err(404, "No route " + q.method() + " /api/" + String.join("/", q.parts()));
    }

    // ------------------------------------------------------------ state
    public static Map<String, Object> publicState() {
        Map<String, Object> s = Store.loadSettings();
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : Config.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("match_domains", Config.sortedDomains(x));
            sites.add(o);
        }
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        projects.sort(Comparator.comparing(p -> U.str(p, "created")));
        List<Map<String, Object>> reels = new ArrayList<>(Store.REELS.values());
        reels.sort(Comparator.comparing((Map<String, Object> x) -> U.str(x, "created")).reversed());
        List<Object> reelsOut = new ArrayList<>();
        for (Map<String, Object> r : reels) reelsOut.add(Model.reelOut(r));
        return U.obj("sites", sites, "projects", projects, "reels", reelsOut, "connections", connectionsOut(),
                "config", U.obj("watch_folders", s.get("watch_folders"), "ffmpeg_threads", s.get("ffmpeg_threads"),
                        "accept_unknown_source", s.getOrDefault("accept_unknown_source", true),
                        "inbox", Store.downloadsDir(null).toString(), "user_data", Config.UD.toString(), "app_dir", Config.APP.toString()));
    }

    public static Map<String, Object> connectionsOut() {
        Map<String, Object> ig = Store.loadConnection("instagram"), yt = Store.loadConnection("youtube");
        return U.obj(
                "instagram", U.obj("connected", U.truthy(ig, "ig_user_id") && U.truthy(ig, "access_token"),
                        "ig_user_id", U.str(ig, "ig_user_id"), "username", U.str(ig, "username"), "checked", U.str(ig, "checked")),
                "youtube", U.obj("has_client", U.truthy(yt, "client_id"), "client_id", U.str(yt, "client_id"),
                        "connected", U.truthy(yt, "refresh_token"), "channel_title", U.str(yt, "channel_title"),
                        "channel_id", U.str(yt, "channel_id"), "checked", U.str(yt, "checked"), "redirect_uri", Config.redirectUri()));
    }

    // ------------------------------------------------------------ routes that need no network
    private static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(publicState());

        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("docs")) {   // the guides shown in Instructions
            String name = switch (q.parts().get(1)) { case "human" -> "README.md"; case "agents" -> "AGENTS.md"; default -> null; };
            if (name == null) return Resp.err(404, "No such guide");
            Path f = Config.APP.resolve(name);
            boolean exists = Files.exists(f);
            return Resp.ok(U.obj("name", name, "text", exists ? Files.readString(f) : "",
                    "updated", exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
        }

        if (q.is("POST", "settings")) {
            Map<String, Object> s = Store.loadSettings();
            if (body.containsKey("watch_folders")) {
                List<Object> folders = new ArrayList<>();
                for (Object x : U.list(body.get("watch_folders"))) if (x != null && !x.toString().isBlank()) folders.add(x.toString().strip());
                s.put("watch_folders", folders);
            }
            if (body.containsKey("ffmpeg_threads")) {
                long t = body.get("ffmpeg_threads") instanceof Number n ? n.longValue() : Long.parseLong(body.get("ffmpeg_threads").toString());
                s.put("ffmpeg_threads", Math.max(1, Math.min(8, t)));
            }
            if (body.containsKey("accept_unknown_source")) s.put("accept_unknown_source", U.truthy(body.get("accept_unknown_source")));
            Store.writeJson(Store.settingsPath(), s);
            return Resp.ok(U.map(publicState().get("config")));
        }
        if (q.is("POST", "reveal-data")) {
            U.run("open", Config.UD.toString());
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
