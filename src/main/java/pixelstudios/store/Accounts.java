package pixelstudios.store;

import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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

    static Path dir(String platform) { return Config.ud().resolve("accounts").resolve(platform); }

    static Path path(String platform, String id) { return dir(platform).resolve(id + ".json"); }

    public static Path clientPath() { return Config.ud().resolve("youtube-client.json"); }

    public static String name(String platform) { return platform.equals("instagram") ? "Instagram" : "YouTube"; }

    /** "YouTube (Nature channel)", or just the platform's name when there's no such account. */
    public static String label(String platform, String accountId) {
        Map<String, Object> a = get(platform, accountId);
        return a == null ? name(platform) : name(platform) + " (" + Util.str(out(platform, a), Keys.LABEL) + ")";
    }

    public static String newId(String platform) { return Util.newId(platform.equals("instagram") ? "ig" : "yt"); }

    public static boolean validId(String id) { return id != null && id.matches("(ig|yt)-" + Util.ID_TAIL); }

    /** Read fresh from the file (null if there's no such account). */
    public static Map<String, Object> get(String platform, String id) {
        if (!Store.PLATFORMS.contains(platform) || !validId(id)) return null;
        Map<String, Object> a = StoreFiles.readJson(path(platform, id));
        return a == null ? null : Util.clean(a);
    }

    public static List<Map<String, Object>> list(String platform) {
        List<Map<String, Object>> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(platform), "*.json")) {
            for (Path f : ds) {
                Map<String, Object> a = StoreFiles.readJson(f);
                if (a != null && Util.truthy(a, Keys.ID)) out.add(Util.clean(a));
            }
        } catch (IOException ignored) { /* none yet */ }
        out.sort(Comparator.comparing((Map<String, Object> a) -> Util.str(a, Keys.CREATED)).thenComparing(a -> Util.str(a, Keys.ID)));
        return out;
    }

    public static void save(String platform, Map<String, Object> account) { StoreFiles.writeJson(path(platform, Util.str(account, Keys.ID)), account, true); }

    public static void delete(String platform, String id) {
        Util.deleteQuietly(path(platform, id));   // already gone: fine
    }

    /** What the page may see: never tokens or secrets. The names posting history is shown with, and what the platform's
     *  add-on adds (whether it's connected, a sign-in problem…). */
    public static Map<String, Object> out(String platform, Map<String, Object> a) {
        boolean ig = platform.equals("instagram");
        String handle = ig ? (Util.truthy(a, Keys.USERNAME) ? "@" + Util.str(a, Keys.USERNAME) : "") : Util.str(a, Keys.CHANNEL_TITLE);
        String label = Util.truthy(a, Keys.NAME) ? Util.str(a, Keys.NAME) : !handle.isEmpty() ? handle : (ig ? "Instagram account" : "YouTube channel");
        Map<String, Object> o = Util.obj(Keys.ID, a.get(Keys.ID), Keys.PLATFORM, platform, Keys.NAME, Util.str(a, Keys.NAME), Keys.LABEL, label, Keys.HANDLE, handle,
                Keys.CREATED, Util.str(a, Keys.CREATED));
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
            Path old = Config.ud().resolve(p + ".json");
            Map<String, Object> c = Util.clean(StoreFiles.readJson(old, Map.of()));
            if (!Files.exists(old)) continue;
            if (p.equals("youtube") && Util.truthy(c, Keys.CLIENT_ID) && !Util.truthy(Util.clean(StoreFiles.readJson(clientPath(), Map.of())), Keys.CLIENT_ID)) {
                Map<String, Object> cl = Util.obj(Keys.CLIENT_ID, c.get(Keys.CLIENT_ID));
                if (Util.truthy(c, Keys.CLIENT_SECRET)) cl.put(Keys.CLIENT_SECRET, c.get(Keys.CLIENT_SECRET));
                StoreFiles.writeJson(clientPath(), cl, true);
            }
            if (Util.truthy(c, Keys.REFRESH_TOKEN) || Util.truthy(c, Keys.CHANNEL_ID) || Util.truthy(c, Keys.IG_USER_ID)) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put(Keys.ID, newId(p));
                a.put(Keys.NAME, "");
                c.forEach((k, v) -> { if (!List.of("client_id", "client_secret").contains(k)) a.put(k, v); });
                a.put(Keys.CREATED, Util.stamp());
                save(p, a);
                LEGACY.put(p, Util.str(a, Keys.ID));
                MIGRATED.put(p, Util.str(a, Keys.ID));
            }
            Util.deleteQuietly(old);
        }
    }

    /** The old single connection applied to every project, so the account it became is linked to every project. Call under the lock. */
    public static void linkMigrated() {
        MIGRATED.forEach((p, id) -> {
            for (Map<String, Object> proj : Store.PROJECTS.values()) {
                Map<String, Object> links = Util.map(proj.get(Keys.ACCOUNTS));
                List<Object> l = Util.list(links.get(p));
                if (!l.contains(id)) {
                    l.add(id);
                    links.put(p, l);
                    proj.put(Keys.ACCOUNTS, links);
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
        if (!all.isEmpty()) id = Util.str(all.get(0), Keys.ID);
        else {
            Map<String, Object> a = Util.obj(Keys.ID, newId(platform), Keys.NAME, "Earlier posts", Keys.CREATED, Util.stamp());
            save(platform, a);
            id = Util.str(a, Keys.ID);
        }
        LEGACY.put(platform, id);
        return id;
    }
}
