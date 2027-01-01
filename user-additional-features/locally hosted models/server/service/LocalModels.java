package pixelstudios.addons.localmodels.service;

import pixelstudios.util.Computer;
import java.util.Collections;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <b>Locally hosted</b> entries in Connections: tools and models running on this Mac, reached at 127.0.0.1:&lt;port&gt;.
 * The studio knows no particular model. It knows <b>roles</b> (voice, word timing, renderer, image, music, other) and the
 * <b>contract</b> each role's endpoint follows, so anything that follows it can be added by the owner:
 *
 * <pre>
 *   GET  /health                         → 200 {ok: true, ...}                 (every host)
 *   POST /speak    {text, language?, voice?, speed?}  → audio (wav or mp3)       (voice)
 *   POST /timings  raw audio, header X-Language        → {words: [{word, start, end}], text}   (word timing)
 *   POST /render   {html, width, height, fps, duration} → video/mp4              (renderer)
 * </pre>
 *
 * A model usually lives in its own folder (user-data/models/&lt;name&gt;/ by default) with its files, its own packages, a
 * small host that exposes those endpoints, and a <b>pixel-host.json</b> describing it (name, role, start command, port,
 * health path, languages, voices, idle minutes). The studio never writes into a model folder. (2026-12-30) Or its folder holds
 * only the download and its packages, and its program is run from the app: a start command with {hosts} (user-accessible-models/).
 *
 * <p>Entries are kept in user-data/catalog/local-models/&lt;id&gt;.json. "Page" entries are tools with a web page of their own
 * (opened in the browser); "service" entries are hosts that only answer the contract. The studio starts a host with its
 * start command when asked (Start or Test), waits for /health, stops it after its idle minutes, on Stop, and when the
 * studio quits. It only ever talks to 127.0.0.1, and only runs start commands the owner saved.
 */
public final class LocalModels {
    private LocalModels() {}

    static final List<String> ROLES = ModelRole.ids();   // the studio's roles (pixelstudios.ai.ModelRole): cutout cuts a picture's subject out (Connections → Background removal), score rates a generation against its prompt (Connections → Scoring)
    static final List<String> TYPES = List.of("service", "page");
    private static final Map<String, Map<String, Object>> entries = new LinkedHashMap<>();   // guarded by Store.LOCK
    /** The entries by id. Read-only: changed with put and remove. Guarded by Store.LOCK. */
    public static final Map<String, Map<String, Object>> ALL = Collections.unmodifiableMap(entries);
    /** What's running: the process the studio started (or null when it was started elsewhere), when it was last used. */
    public record Run(Process process, long started, long[] lastUsed) {}
    static final Map<String, Run> running = new ConcurrentHashMap<>();   // this package starts and stops them
    /** What is running, by id. Read-only. */
    public static final Map<String, Run> RUNNING = Collections.unmodifiableMap(running);
    static final Map<String, String> STATUS = new ConcurrentHashMap<>(), ERROR = new ConcurrentHashMap<>();
    static final Map<String, Map<String, Object>> LAST_TEST = new ConcurrentHashMap<>();
    public static final Object JOB = new Object();   // one test (heavy job) at a time
    static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    static Path dir() { return Models.dir(); }
    static Path modelsDir() { return Config.ud().resolve("models"); }
    public static Path path(String id) { return dir().resolve(id + ".json"); }
    static Path logPath(String id) { return dir().resolve("logs").resolve(id + ".log"); }
    public static Path testsDir() { return Models.tests(); }

    /** Read every entry (at start). */
    public static void load() {
        try { Files.createDirectories(modelsDir()); } catch (IOException ignored) { /* best effort */ }
        synchronized (Store.LOCK) {
            entries.clear();
            StoreLoader.loadDir(dir(), entries);
        }
    }

    /** A folder as typed: absolute, ~/…, or relative to user-data/models/. */
    static Path folderOf(String f) {
        if (f == null || f.isBlank()) return null;
        String s = f.strip();
        if (s.startsWith("~/") || s.startsWith("~\\")) s = System.getProperty("user.home") + s.substring(1);
        Path p = Path.of(s);
        p = (p.isAbsolute() ? p : modelsDir().resolve(p)).normalize();
        for (String was : OLD_HOSTS) {   // an entry saved while the app's hosts were somewhere else still finds them
            Path old = Config.app().resolve(was);
            if (p.startsWith(old) && !Files.exists(p)) return hosts().resolve(old.relativize(p)).normalize();
        }
        return p;
    }

    /** Where the hosts that come with the app are: this add-on's user-accessible-models/ (2026-12-13). */
    public static Path hosts() { return AddOns.folder(Models.ADDON).resolve("user-accessible-models"); }

    /** Where they were: defaults/local-model-hosts until 2026-12-11, src/main/python/model-hosts until 2026-12-13. */
    static final List<String> OLD_HOSTS = List.of("defaults/local-model-hosts", "src/main/python/model-hosts");

    /** The small files a Test sends (a sound, a picture, a scene). */
    static Path samples() { return AddOns.folder(Models.ADDON).resolve("samples"); }

    /** A saved start command that names a host by an old place in the app, pointed at its new one. The new place has
     *  spaces in it, so where the old one stood outside quotes, its whole word gets double quotes. */
    static String movedHosts(String command) {
        String to = Config.app().relativize(hosts()).toString().replace('\\', '/') + "/";
        for (String was : OLD_HOSTS) if (!Files.exists(Config.app().resolve(was))) command = moved(command, was + "/", to);
        return command;
    }

    /** command with each from turned into to; a bare word holding it is put in double quotes when to has a space. */
    public static String moved(String command, String from, String to) {
        StringBuilder out = new StringBuilder(command.length() + 16);
        char quote = 0;
        int i = 0;
        while (i < command.length()) {
            char c = command.charAt(i);
            if (quote == 0 && !Character.isWhitespace(c) && c != '"' && c != '\'' && wordHas(command, i, from)) {
                int end = i;
                while (end < command.length() && !Character.isWhitespace(command.charAt(end)) && command.charAt(end) != ';' && command.charAt(end) != '&' && command.charAt(end) != '|') end++;
                String word = command.substring(i, end);
                boolean plain = word.chars().noneMatch(ch -> ch == '"' || ch == '\'' || ch == '\\' || ch == '$' || ch == '`');
                String home = word.startsWith("~/") ? "~/" : "";   // ~ stays outside the quotes, so it's still the home folder
                String rest = word.substring(home.length()).replace(from, to);
                out.append(plain && to.contains(" ") ? home + "\"" + rest + "\"" : home + rest);
                i = end;
                continue;
            }
            if (quote != 0 && command.startsWith(from, i)) { out.append(to); i += from.length(); continue; }
            out.append(c);
            if (c == '\\' && quote != '\'' && i + 1 < command.length()) { out.append(command.charAt(i + 1)); i += 2; continue; }
            if (quote == 0 && (c == '"' || c == '\'')) quote = c;
            else if (c == quote) quote = 0;
            i++;
        }
        return out.toString();
    }

    /** Whether the bare word starting at i holds from. */
    private static boolean wordHas(String command, int i, String from) {
        if (i > 0 && !Character.isWhitespace(command.charAt(i - 1)) && ";&|".indexOf(command.charAt(i - 1)) < 0) return false;
        int end = i;
        while (end < command.length() && !Character.isWhitespace(command.charAt(end)) && ";&|".indexOf(command.charAt(end)) < 0) end++;
        return command.substring(i, end).contains(from);
    }

    static String base(Map<String, Object> e) { return "http://127.0.0.1:" + (long) Util.num(e, Keys.PORT); }

    public static Map<String, Object> out(Map<String, Object> e) {
        Map<String, Object> o = new LinkedHashMap<>(e);
        String id = Util.str(e, Keys.ID);
        Path f = folderOf(Util.str(e, Keys.FOLDER));
        o.put(AiKeys.FOLDER_PATH, f == null ? "" : f.toString());
        o.put(AiKeys.FOLDER_MISSING, f != null && !Files.isDirectory(f));
        o.put(Keys.STATUS, STATUS.getOrDefault(id, "stopped"));
        o.put(AiKeys.STARTED_HERE, RUNNING.containsKey(id) && RUNNING.get(id).process() != null);
        o.put(Keys.ERROR, ERROR.getOrDefault(id, ""));
        o.put(Keys.LAST_TEST, LAST_TEST.get(id));
        o.put(Keys.ADDRESS, base(e) + (Util.str(e, Keys.TYPE).equals("page") ? Util.str(e, AiKeys.PAGE_PATH) : ""));
        UsageNotes.addOut(o, e.get(ConnectionKeys.USAGE_NOTES), HostNotes.builtIn(e));
        o.put(Keys.ICON, HostNotes.logo(e));
        HostNotes.addActing(o);   // (2026-12-29) the page shows a voice card's description or sample only for a model that uses it
        o.put(HostSettings.OFFERED, HostSettings.of(e));   // (2026-12-30) the model's own settings, as its pixel-host.json lists them
        o.put(AiKeys.SHOW_IN, defaultSection(Util.str(e, Keys.ROLE)));   // always from its role (entries saved before the 2026-11-29 renames said "generation" or "caption")
        return o;
    }

    public static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> e : ALL.values()) out.add(out(e));
        return out;
    }

    // ------------------------------------------------------------ pixel-host.json
    /** pixel-host.json's start command for Windows, where "start" is a Mac's (./.venv/bin/python …). Optional. */
    static final String START_WINDOWS = "start_windows";

    /** The start command to run here: an entry that still has its folder's own Mac command (saved on a Mac, then moved
     *  over in a backup) runs the folder's Windows one instead. A command the owner wrote is run as written. */
    static String startHere(Map<String, Object> e, Path folder, boolean windows) {
        String start = Util.str(e, Keys.START);
        if (!windows || folder == null) return start;
        Map<String, Object> m = HostNotes.appHost(e) != null ? HostNotes.description(e) : StoreFiles.readJson(folder.resolve("pixel-host.json"));   // one run from the app has its file there
        return m != null && !Util.str(m, START_WINDOWS).isBlank() && start.equals(Util.str(m, Keys.START).strip()) ? Util.str(m, START_WINDOWS) : start;
    }

    /** A model folder's pixel-host.json, as the fields of an entry (to fill the Add form). */
    public static Response readFolder(Map<String, Object> body) {
        Path f = folderOf(Util.str(body, Keys.FOLDER));
        if (f == null) return Response.err(400, "Say which folder.");
        if (!Files.isDirectory(f)) return Response.err(400, "There's no folder at " + f + ".");
        Map<String, Object> m = HostNotes.toAdd(f);
        if (m == null) return Response.err(400, "No pixel-host.json in " + f + ". Write one (see How to use → Local models), or fill the fields in yourself.");
        Map<String, Object> o = Util.obj(Keys.FOLDER, Util.str(body, Keys.FOLDER).strip(), AiKeys.FOLDER_PATH, f.toString());
        for (String k : List.of("name", "role", "type", "start", "port", "health", "page_path", "idle_minutes", "start_timeout", "languages", "voices", "note", "media"))
            if (m.containsKey(k)) o.put(k, m.get(k));
        if (Computer.WINDOWS && !Util.str(m, START_WINDOWS).isBlank()) o.put(Keys.START, Util.str(m, START_WINDOWS));
        return Response.ok(o);
    }

    // ------------------------------------------------------------ saving
    public static String error(Map<String, Object> e, String id) {
        String name = Util.str(e, Keys.NAME).strip();
        if (name.isEmpty() || name.length() > 60) return "Give it a name of at most 60 characters.";
        if (!ROLES.contains(Util.str(e, Keys.ROLE))) return "role must be one of " + ROLES + ".";
        if (!TYPES.contains(Util.str(e, Keys.TYPE))) return "type must be service (answers the endpoints) or page (has a web page).";
        if (!(e.get(Keys.PORT) instanceof Number) || Util.num(e, Keys.PORT) != Math.floor(Util.num(e, Keys.PORT)) || Util.num(e, Keys.PORT) < 1024 || Util.num(e, Keys.PORT) > 65535)
            return "port must be a whole number from 1024 to 65535 (the studio uses 127.0.0.1 only).";
        if ((long) Util.num(e, Keys.PORT) == Config.port()) return "That's the studio's own port.";
        for (Map<String, Object> o : ALL.values())
            if (!Util.str(o, Keys.ID).equals(id) && (long) Util.num(o, Keys.PORT) == (long) Util.num(e, Keys.PORT)) return "“" + Util.str(o, Keys.NAME) + "” already uses port " + (long) Util.num(e, Keys.PORT) + ".";
        Path f = folderOf(Util.str(e, Keys.FOLDER));
        if (f != null && !Files.isDirectory(f)) return "There's no folder at " + f + ".";
        if (Util.str(e, Keys.START).length() > 2000) return "The start command is too long.";
        if (!Util.str(e, Keys.START).isBlank() && f == null) return "A start command needs the model's folder (it's run there).";
        if (!Util.str(e, AiKeys.HEALTH).startsWith("/")) return "health must be a path like /health.";
        if (Util.str(e, Keys.TYPE).equals("page") && !Util.str(e, AiKeys.PAGE_PATH).startsWith("/")) return "page_path must be a path like /.";
        if (Util.num(e, AiKeys.IDLE_MINUTES) < 0 || Util.num(e, AiKeys.IDLE_MINUTES) > 1440) return "idle_minutes is 0 (never) to 1440.";
        if (Util.num(e, AiKeys.START_TIMEOUT) < 5 || Util.num(e, AiKeys.START_TIMEOUT) > 900) return "start_timeout is 5 to 900 seconds.";
        if (Util.str(e, Keys.NOTE).length() > 500) return "The note is at most 500 characters.";
        return null;
    }

    /** Each locally hosted entry with a role that makes something, as a site of its Connections kind, so every place that
     *  picks a site (a project's site, who makes scenes, caption, audio and image sites) can pick it too. The id is the
     *  entry's id; "local": true marks it. Roles "other" and "embedder" aren't offered anywhere. */
    public static Map<String, Map<String, Object>> asSites() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : ALL.values()) {
                if (List.of(ModelRole.OTHER.id, ModelRole.EMBEDDER.id).contains(Util.str(e, Keys.ROLE))) continue;   // an embedder makes nothing: the studio asks it to search by meaning
                String id = Util.str(e, Keys.ID);
                String page = Util.str(e, Keys.TYPE).equals("page") ? Util.str(e, AiKeys.PAGE_PATH) : "/";
                out.put(id, Util.obj(Keys.ID, id, Keys.NAME, Util.str(e, Keys.NAME), Keys.URL, "http://127.0.0.1:" + (long) Util.num(e, Keys.PORT) + (page.isEmpty() ? "/" : page),
                        Keys.NOTE, Util.str(e, Keys.NOTE), Keys.DOMAINS, List.of(), Keys.PLAN, "on " + Computer.THIS, Keys.CUSTOM, false, Keys.LOCAL, true,
                        Keys.ROLE, Util.str(e, Keys.ROLE), Keys.KIND, defaultSection(Util.str(e, Keys.ROLE)), Keys.ICON, HostNotes.logo(e)));
                UsageNotes.addOut(out.get(id), e.get(ConnectionKeys.USAGE_NOTES), HostNotes.builtIn(e));
                if (e.get(Keys.MEDIA) != null) out.get(id).put(Keys.MEDIA, e.get(Keys.MEDIA));
            }
        }
        return out;
    }

    /** The project that uses this entry as its site, if any. */
    public static String usedBy(String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Util.str(p, Keys.SITE).equals(id)) return Util.str(p, Keys.NAME);
        return null;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean PICKING = new java.util.concurrent.atomic.AtomicBoolean();

    /** POST /local-models/pick-folder {folder?}: the computer's own "choose a folder" window (FolderWindow), opening at the
     *  typed folder or user-data/models/. Answers {folder} (a name inside user-data/models/ when it's there, else the
     *  full path), {cancelled: true}, or an error. Waits while the window is open; one at a time. */
    public static Response pickFolder(Map<String, Object> body) {
        if (!FolderWindow.here()) return Response.err(400, "Choosing a folder in a window works on a Mac and on Windows: type its path instead.");
        if (!PICKING.compareAndSet(false, true)) return Response.err(409, "A folder window is already open: look for it behind this one.");
        try {
            Path start = folderOf(Util.str(body, Keys.FOLDER));
            if (start == null || !Files.isDirectory(start)) start = modelsDir();
            try { Files.createDirectories(start); } catch (IOException ignored) { /* the window opens elsewhere */ }
            FolderWindow.Picked got = FolderWindow.open(start);
            if (got.cancelled()) return Response.ok(Util.obj(AiKeys.CANCELLED, true));
            if (got.folder() == null) return Response.err(500, "The folder window didn't open: " + got.problem());
            Path chosen = got.folder();
            Path models = modelsDir().normalize();
            String folder = chosen.startsWith(models) && !chosen.equals(models) ? models.relativize(chosen).toString().replace('\\', '/') : chosen.toString();
            return Response.ok(Util.obj(Keys.FOLDER, folder, AiKeys.FOLDER_PATH, chosen.toString(), AiKeys.HAS_MANIFEST, HostNotes.toAdd(chosen) != null));
        } finally {
            PICKING.set(false);
        }
    }

    /** Connections section a role is shown in: voices and music in Audio, word timing in Captions, image makers in Images, scorers in Scoring, the rest in Video. */
    public static String defaultSection(String role) { return ModelRole.sectionOf(role); }

    public static void put(String id, Map<String, Object> entry) { entries.put(id, entry); }

    public static void remove(String id) { entries.remove(id); }

    /** Found answering at its address, though not started here (nothing changes if it is already known). */
    public static void seenRunning(String id, Run run) { running.putIfAbsent(id, run); }

    public static void notRunning(String id) { running.remove(id); }
}
