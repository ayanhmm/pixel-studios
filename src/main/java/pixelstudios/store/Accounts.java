package pixelstudios.store;

import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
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
 * YouTube channels share one Google Cloud app (user-data/youtube-client.json). Here are the files and the names, which
 * posting history is shown with; connecting, signing in and posting are the publishing add-on's
 * (user-additional-features/publishing/), which is why the files stay in user-data/ (agreed with the owner).
 *
 * <p>Instagram account: id, name, ig_user_id, access_token, username, token_saved, checked, problem, created.
 * YouTube account: id, name, refresh_token, access_token, access_expires, channel_id, channel_title, checked, problem, created.
 */
public final class Accounts {
    private Accounts() {}

    static Path dir(String platform) { return Config.UD.resolve("accounts").resolve(platform); }

    static Path path(String platform, String id) { return dir(platform).resolve(id + ".json"); }

    public static Path clientPath() { return Config.UD.resolve("youtube-client.json"); }

    public static String name(String platform) { return platform.equals("instagram") ? "Instagram" : "YouTube"; }

    /** "YouTube (Nature channel)", or just the platform's name when there's no such account. */
    public static String label(String platform, String accountId) {
        Map<String, Object> a = get(platform, accountId);
        return a == null ? name(platform) : name(platform) + " (" + U.str(out(platform, a), "label") + ")";
    }

    public static String newId(String platform) { return U.newId(platform.equals("instagram") ? "ig" : "yt"); }

    public static boolean validId(String id) { return id != null && id.matches("(ig|yt)-[0-9a-f]{6}"); }

    /** Read fresh from the file (null if there's no such account). */
    public static Map<String, Object> get(String platform, String id) {
        if (!Store.PLATFORMS.contains(platform) || !validId(id)) return null;
        Map<String, Object> a = StoreFiles.readJson(path(platform, id));
        return a == null ? null : U.clean(a);
    }

    public static List<Map<String, Object>> list(String platform) {
        List<Map<String, Object>> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(platform), "*.json")) {
            for (Path f : ds) {
                Map<String, Object> a = StoreFiles.readJson(f);
                if (a != null && U.truthy(a, "id")) out.add(U.clean(a));
            }
        } catch (IOException ignored) { /* none yet */ }
        out.sort(Comparator.comparing((Map<String, Object> a) -> U.str(a, "created")).thenComparing(a -> U.str(a, "id")));
        return out;
    }

    public static void save(String platform, Map<String, Object> account) { StoreFiles.writeJson(path(platform, U.str(account, "id")), account, true); }

    public static void delete(String platform, String id) {
        U.deleteQuietly(path(platform, id));   // already gone: fine
    }

    /** What the page may see: never tokens or secrets. The names posting history is shown with, and what the platform's
     *  add-on adds (whether it's connected, a sign-in problem…). */
    public static Map<String, Object> out(String platform, Map<String, Object> a) {
        boolean ig = platform.equals("instagram");
        String handle = ig ? (U.truthy(a, "username") ? "@" + U.str(a, "username") : "") : U.str(a, "channel_title");
        String label = U.truthy(a, "name") ? U.str(a, "name") : !handle.isEmpty() ? handle : (ig ? "Instagram account" : "YouTube channel");
        Map<String, Object> o = U.obj("id", a.get("id"), "platform", platform, "name", U.str(a, "name"), "label", label, "handle", handle,
                "created", U.str(a, "created"));
        AddOns.Platform p = AddOns.platform(platform);
        if (p != null) p.account(a, o);
        return o;
    }

    public static Map<String, Object> allOut() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String p : Store.PLATFORMS) {
            List<Object> l = new ArrayList<>();
            for (Map<String, Object> a : list(p)) l.add(out(p, a));
            out.put(p, l);
        }
        return out;
    }

    // ------------------------------------------------------------ moving older data (one connection per platform) over
    private static final Map<String, String> LEGACY = new LinkedHashMap<>();
    /** Accounts made from an old single connection in this run: linked to every project once projects are loaded. */
    private static final Map<String, String> MIGRATED = new LinkedHashMap<>();

    /** user-data/instagram.json and youtube.json (one connection each) become accounts; the Google app moves to youtube-client.json. */
    public static void migrateSingleConnections() {
        for (String p : Store.PLATFORMS) {
            Path old = Config.UD.resolve(p + ".json");
            Map<String, Object> c = U.clean(StoreFiles.readJson(old, Map.of()));
            if (!Files.exists(old)) continue;
            if (p.equals("youtube") && U.truthy(c, "client_id") && !U.truthy(U.clean(StoreFiles.readJson(clientPath(), Map.of())), "client_id")) {
                Map<String, Object> cl = U.obj("client_id", c.get("client_id"));
                if (U.truthy(c, "client_secret")) cl.put("client_secret", c.get("client_secret"));
                StoreFiles.writeJson(clientPath(), cl, true);
            }
            if (U.truthy(c, "refresh_token") || U.truthy(c, "channel_id") || U.truthy(c, "ig_user_id")) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("id", newId(p));
                a.put("name", "");
                c.forEach((k, v) -> { if (!List.of("client_id", "client_secret").contains(k)) a.put(k, v); });
                a.put("created", U.stamp());
                save(p, a);
                LEGACY.put(p, U.str(a, "id"));
                MIGRATED.put(p, U.str(a, "id"));
            }
            U.deleteQuietly(old);
        }
    }

    /** The old single connection applied to every project, so the account it became is linked to every project. Call under the lock. */
    public static void linkMigrated() {
        MIGRATED.forEach((p, id) -> {
            for (Map<String, Object> proj : Store.PROJECTS.values()) {
                Map<String, Object> links = U.map(proj.get("accounts"));
                List<Object> l = U.list(links.get(p));
                if (!l.contains(id)) {
                    l.add(id);
                    links.put(p, l);
                    proj.put("accounts", links);
                    StoreSaves.saveProject(proj);
                }
            }
        });
        MIGRATED.clear();
    }

    /** Where an older single-account publish record goes: the moved-over account, else an "earlier posts" placeholder. */
    public static String legacyTarget(String platform) {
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
