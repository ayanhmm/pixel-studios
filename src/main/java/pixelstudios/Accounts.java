package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Instagram accounts and YouTube channels: any number of each. One private file per account in
 * user-data/accounts/&lt;platform&gt;/&lt;account-id&gt;.json (tokens; readable only by the user, never versioned).
 * YouTube channels share one Google Cloud app (user-data/youtube-client.json): sign in once per channel.
 *
 * <p>Instagram account: id, name, ig_user_id, access_token, username, token_saved, checked, problem, created.
 * YouTube account: id, name, refresh_token, access_token, access_expires, channel_id, channel_title, checked, problem, created.
 */
final class Accounts {
    private Accounts() {}

    static Path dir(String platform) { return Config.UD.resolve("accounts").resolve(platform); }

    static Path path(String platform, String id) { return dir(platform).resolve(id + ".json"); }

    static Path clientPath() { return Config.UD.resolve("youtube-client.json"); }

    static String newId(String platform) { return U.newId(platform.equals("instagram") ? "ig" : "yt"); }

    static boolean validId(String id) { return id != null && id.matches("(ig|yt)-[0-9a-f]{6}"); }

    /** Read fresh from the file (null if there's no such account). */
    static Map<String, Object> get(String platform, String id) {
        if (!Store.PLATFORMS.contains(platform) || !validId(id)) return null;
        Map<String, Object> a = Store.readJson(path(platform, id));
        return a == null ? null : U.clean(a);
    }

    static List<Map<String, Object>> list(String platform) {
        List<Map<String, Object>> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(platform), "*.json")) {
            for (Path f : ds) {
                Map<String, Object> a = Store.readJson(f);
                if (a != null && U.truthy(a, "id")) out.add(U.clean(a));
            }
        } catch (IOException ignored) { /* none yet */ }
        out.sort(Comparator.comparing((Map<String, Object> a) -> U.str(a, "created")).thenComparing(a -> U.str(a, "id")));
        return out;
    }

    static void save(String platform, Map<String, Object> account) { Store.writeJson(path(platform, U.str(account, "id")), account, true); }

    static void delete(String platform, String id) {
        try { Files.deleteIfExists(path(platform, id)); } catch (IOException ignored) { /* already gone */ }
    }

    static Map<String, Object> client() { return U.clean(Store.readJson(clientPath(), Map.of())); }

    static void saveClient(Map<String, Object> c) { Store.writeJson(clientPath(), c, true); }

    static boolean connected(String platform, Map<String, Object> a) {
        if (a == null) return false;
        return platform.equals("instagram") ? U.truthy(a, "ig_user_id") && U.truthy(a, "access_token") : U.truthy(a, "refresh_token");
    }

    /** What the page may see: never tokens or secrets. */
    static Map<String, Object> out(String platform, Map<String, Object> a) {
        boolean ig = platform.equals("instagram");
        String handle = ig ? (U.truthy(a, "username") ? "@" + U.str(a, "username") : "") : U.str(a, "channel_title");
        String label = U.truthy(a, "name") ? U.str(a, "name") : !handle.isEmpty() ? handle : (ig ? "Instagram account" : "YouTube channel");
        Map<String, Object> o = U.obj("id", a.get("id"), "platform", platform, "name", U.str(a, "name"), "label", label, "handle", handle,
                "connected", connected(platform, a), "checked", U.str(a, "checked"), "problem", a.get("problem"), "created", U.str(a, "created"));
        if (ig) {
            long age = Connections.tokenAgeDays(a);
            o.put("ig_user_id", U.str(a, "ig_user_id"));
            o.put("username", U.str(a, "username"));
            o.put("token_saved", U.str(a, "token_saved"));
            o.put("token_age_days", age);
            o.put("token_lifetime_days", (long) Connections.IG_LIFETIME_DAYS);
            o.put("expires_soon", U.truthy(a, "access_token") && age >= Connections.IG_WARN_DAYS);
        } else {
            o.put("channel_id", U.str(a, "channel_id"));
            o.put("channel_title", U.str(a, "channel_title"));
        }
        return o;
    }

    static Map<String, Object> allOut() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            List<Object> l = new ArrayList<>();
            for (Map<String, Object> a : list(p)) l.add(out(p, a));
            out.put(p, l);
        }
        return out;
    }

    /** A new account is linked to every project that isn't linked to any account of that platform yet. Call under the lock. */
    static void linkToUnlinkedProjects(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = U.map(p.get("accounts"));
            if (U.list(links.get(platform)).isEmpty()) {
                List<Object> l = new ArrayList<>(List.of(id));
                links.put(platform, l);
                p.put("accounts", links);
                Store.saveProject(p);
            }
        }
    }

    /** Remove an account from every project's links. Call under the lock. */
    static void unlinkEverywhere(String platform, String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) {
            Map<String, Object> links = U.map(p.get("accounts"));
            List<Object> l = U.list(links.get(platform));
            if (l.remove(id)) {
                p.put("accounts", links);
                Store.saveProject(p);
            }
        }
    }

    // ------------------------------------------------------------ moving older data (one connection per platform) over
    private static final Map<String, String> LEGACY = new LinkedHashMap<>();
    /** Accounts made from an old single connection in this run: linked to every project once projects are loaded. */
    private static final Map<String, String> MIGRATED = new LinkedHashMap<>();

    /** user-data/instagram.json and youtube.json (one connection each) become accounts; the Google app moves to youtube-client.json. */
    static void migrateSingleConnections() {
        for (String p : Store.PLATFORMS) {
            Path old = Config.UD.resolve(p + ".json");
            Map<String, Object> c = U.clean(Store.readJson(old, Map.of()));
            if (!Files.exists(old)) continue;
            if (p.equals("youtube") && U.truthy(c, "client_id") && !U.truthy(client(), "client_id")) {
                Map<String, Object> cl = U.obj("client_id", c.get("client_id"));
                if (U.truthy(c, "client_secret")) cl.put("client_secret", c.get("client_secret"));
                saveClient(cl);
            }
            if (connected(p, c) || U.truthy(c, "channel_id") || U.truthy(c, "ig_user_id")) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("id", newId(p));
                a.put("name", "");
                c.forEach((k, v) -> { if (!List.of("client_id", "client_secret").contains(k)) a.put(k, v); });
                a.put("created", U.stamp());
                save(p, a);
                LEGACY.put(p, U.str(a, "id"));
                MIGRATED.put(p, U.str(a, "id"));
            }
            try { Files.deleteIfExists(old); } catch (IOException ignored) { /* tried */ }
        }
    }

    /** The old single connection applied to every project, so the account it became is linked to every project. Call under the lock. */
    static void linkMigrated() {
        MIGRATED.forEach((p, id) -> {
            for (Map<String, Object> proj : Store.PROJECTS.values()) {
                Map<String, Object> links = U.map(proj.get("accounts"));
                List<Object> l = U.list(links.get(p));
                if (!l.contains(id)) {
                    l.add(id);
                    links.put(p, l);
                    proj.put("accounts", links);
                    Store.saveProject(proj);
                }
            }
        });
        MIGRATED.clear();
    }

    /** Where an older single-account publish record goes: the moved-over account, else an "earlier posts" placeholder. */
    static String legacyTarget(String platform) {
        String id = LEGACY.get(platform);
        if (id != null && get(platform, id) != null) return id;
        List<Map<String, Object>> all = list(platform);
        if (!all.isEmpty()) id = U.str(all.get(0), "id");
        else {
            Map<String, Object> a = U.obj("id", newId(platform), "name", "Earlier posts", "created", U.stamp());
            save(platform, a);
            id = U.str(a, "id");
        }
        LEGACY.put(platform, id);
        return id;
    }
}
