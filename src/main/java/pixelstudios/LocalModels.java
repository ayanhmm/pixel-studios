package pixelstudios;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
 * health path, languages, voices, idle minutes). The studio never writes into a model folder.
 *
 * <p>Entries are kept in user-data/catalog/local-models/&lt;id&gt;.json. "Page" entries are tools with a web page of their own
 * (opened in the browser); "service" entries are hosts that only answer the contract. The studio starts a host with its
 * start command when asked (Start or Test), waits for /health, stops it after its idle minutes, on Stop, and when the
 * studio quits. It only ever talks to 127.0.0.1, and only runs start commands the owner saved.
 */
final class LocalModels {
    private LocalModels() {}

    static final List<String> ROLES = List.of("voice", "timing", "render", "image", "music", "score", "cutout", "other");   // cutout: cuts a picture's subject out (Connections → Background removal)   // score: rates a generation against its prompt (shown in Connections → Scoring; not used by projects yet)
    static final List<String> TYPES = List.of("service", "page");
    static final Map<String, Map<String, Object>> ALL = new LinkedHashMap<>();   // guarded by Store.LOCK
    /** What's running: the process the studio started (or null when it was started elsewhere), when it was last used. */
    record Run(Process process, long started, long[] lastUsed) {}
    static final Map<String, Run> RUNNING = new ConcurrentHashMap<>();
    static final Map<String, String> STATUS = new ConcurrentHashMap<>(), ERROR = new ConcurrentHashMap<>();
    static final Map<String, Map<String, Object>> LAST_TEST = new ConcurrentHashMap<>();
    private static final Object JOB = new Object();   // one test (heavy job) at a time
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    static Path dir() { return Layout.dir("local-models"); }
    static Path modelsDir() { return Config.UD.resolve("models"); }
    static Path path(String id) { return dir().resolve(id + ".json"); }
    static Path logPath(String id) { return dir().resolve("logs").resolve(id + ".log"); }
    static Path testsDir() { return dir().resolve("tests"); }

    /** Read every entry (at start). */
    static void load() {
        try { Files.createDirectories(modelsDir()); } catch (IOException ignored) { /* best effort */ }
        synchronized (Store.LOCK) {
            ALL.clear();
            Store.loadDir(dir(), ALL);
        }
    }

    /** A folder as typed: absolute, ~/…, or relative to user-data/models/. */
    static Path folderOf(String f) {
        if (f == null || f.isBlank()) return null;
        String s = f.strip();
        if (s.startsWith("~/")) s = System.getProperty("user.home") + s.substring(1);
        Path p = Path.of(s);
        return (p.isAbsolute() ? p : modelsDir().resolve(p)).normalize();
    }

    static String base(Map<String, Object> e) { return "http://127.0.0.1:" + (long) U.num(e, "port"); }

    static Map<String, Object> out(Map<String, Object> e) {
        Map<String, Object> o = new LinkedHashMap<>(e);
        String id = U.str(e, "id");
        Path f = folderOf(U.str(e, "folder"));
        o.put("folder_path", f == null ? "" : f.toString());
        o.put("folder_missing", f != null && !Files.isDirectory(f));
        o.put("status", STATUS.getOrDefault(id, "stopped"));
        o.put("started_here", RUNNING.containsKey(id) && RUNNING.get(id).process() != null);
        o.put("error", ERROR.getOrDefault(id, ""));
        o.put("last_test", LAST_TEST.get(id));
        o.put("address", base(e) + (U.str(e, "type").equals("page") ? U.str(e, "page_path") : ""));
        o.put("show_in", defaultSection(U.str(e, "role")));   // always from its role (entries saved before the 2026-11-29 renames said "generation" or "caption")
        return o;
    }

    static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> e : ALL.values()) out.add(out(e));
        return out;
    }

    // ------------------------------------------------------------ pixel-host.json
    /** A model folder's pixel-host.json, as the fields of an entry (to fill the Add form). */
    static Api.Resp readFolder(Map<String, Object> body) {
        Path f = folderOf(U.str(body, "folder"));
        if (f == null) return Api.Resp.err(400, "Say which folder.");
        if (!Files.isDirectory(f)) return Api.Resp.err(400, "There's no folder at " + f + ".");
        Map<String, Object> m = Store.readJson(f.resolve("pixel-host.json"));
        if (m == null) return Api.Resp.err(400, "No pixel-host.json in " + f + ". Write one (see How to use → Local models), or fill the fields in yourself.");
        Map<String, Object> o = U.obj("folder", U.str(body, "folder").strip(), "folder_path", f.toString());
        for (String k : List.of("name", "role", "type", "start", "port", "health", "page_path", "idle_minutes", "start_timeout", "languages", "voices", "note", "media"))
            if (m.containsKey(k)) o.put(k, m.get(k));
        return Api.Resp.ok(o);
    }

    // ------------------------------------------------------------ saving
    static String error(Map<String, Object> e, String id) {
        String name = U.str(e, "name").strip();
        if (name.isEmpty() || name.length() > 60) return "Give it a name of at most 60 characters.";
        if (!ROLES.contains(U.str(e, "role"))) return "role must be one of " + ROLES + ".";
        if (!TYPES.contains(U.str(e, "type"))) return "type must be service (answers the endpoints) or page (has a web page).";
        if (!(e.get("port") instanceof Number) || U.num(e, "port") != Math.floor(U.num(e, "port")) || U.num(e, "port") < 1024 || U.num(e, "port") > 65535)
            return "port must be a whole number from 1024 to 65535 (the studio uses 127.0.0.1 only).";
        if ((long) U.num(e, "port") == Config.PORT) return "That's the studio's own port.";
        for (Map<String, Object> o : ALL.values())
            if (!U.str(o, "id").equals(id) && (long) U.num(o, "port") == (long) U.num(e, "port")) return "“" + U.str(o, "name") + "” already uses port " + (long) U.num(e, "port") + ".";
        Path f = folderOf(U.str(e, "folder"));
        if (f != null && !Files.isDirectory(f)) return "There's no folder at " + f + ".";
        if (U.str(e, "start").length() > 2000) return "The start command is too long.";
        if (!U.str(e, "start").isBlank() && f == null) return "A start command needs the model's folder (it's run there).";
        if (!U.str(e, "health").startsWith("/")) return "health must be a path like /health.";
        if (U.str(e, "type").equals("page") && !U.str(e, "page_path").startsWith("/")) return "page_path must be a path like /.";
        if (U.num(e, "idle_minutes") < 0 || U.num(e, "idle_minutes") > 1440) return "idle_minutes is 0 (never) to 1440.";
        if (U.num(e, "start_timeout") < 5 || U.num(e, "start_timeout") > 900) return "start_timeout is 5 to 900 seconds.";
        if (U.str(e, "note").length() > 500) return "The note is at most 500 characters.";
        return null;
    }

    /** POST /local-models {id?, name, role, type, folder?, port, start?, health?, page_path?, idle_minutes?,
     *  start_timeout?, languages?, voices?, note?}; DELETE /local-models/&lt;id&gt;; POST /local-models/read-folder {folder}. */
    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("local-models")) return null;
        Map<String, Object> body = q.body();
        if (q.is("POST", "local-models", "read-folder")) return readFolder(body);
        if (p.size() == 3 && p.get(2).equals("log") && q.method().equals("GET")) {   // the last lines its host printed
            if (!ALL.containsKey(p.get(1))) return Api.Resp.err(404, "No such entry.");
            return Api.Resp.ok(U.obj("log", logTail(p.get(1), 200)));
        }
        if (p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            Map<String, Object> was = id.isEmpty() ? null : ALL.get(id);
            if (!id.isEmpty() && was == null) return Api.Resp.err(404, "No such entry.");
            Map<String, Object> e = new LinkedHashMap<>(was == null ? U.obj("type", "service", "health", "/health", "page_path", "/", "idle_minutes", 10L, "start_timeout", 120L,
                    "folder", "", "start", "", "note", "", "languages", List.of(), "voices", List.of()) : was);
            for (String k : List.of("name", "role", "type", "folder", "port", "start", "health", "page_path", "idle_minutes", "start_timeout", "note"))
                if (body.containsKey(k)) e.put(k, body.get(k) instanceof String s ? s.strip() : body.get(k));
            if (body.containsKey("media")) {   // a scorer or remover: which media it works on (pictures when not said)
                List<Object> media = Config.mediaList(body.get("media"));
                if (media == null) return Api.Resp.err(400, "media must be image, video or audio (or a list of them).");
                if (media.isEmpty()) e.remove("media"); else e.put("media", media);
            }
            for (String k : List.of("languages", "voices")) if (body.containsKey(k)) {
                List<Object> xs = new ArrayList<>();
                for (Object o : body.get(k) instanceof String s ? List.of((Object[]) s.split(",")) : U.list(body.get(k))) { String v = String.valueOf(o).strip(); if (!v.isEmpty()) xs.add(v); }
                e.put(k, xs);
            }
            e.put("show_in", defaultSection(U.str(e, "role")));   // the role decides Connections section
            if (was != null && !U.str(was, "role").equals(U.str(e, "role")) && usedBy(id) != null)
                return Api.Resp.err(400, "The project “" + usedBy(id) + "” makes its videos with this, so its role can't change. Change that project's site first.");
            String bad = error(e, id);
            if (bad != null) return Api.Resp.err(400, bad);
            if (was == null) { e.put("id", U.newId("lm")); e.put("created", U.stamp()); }
            ALL.put(U.str(e, "id"), e);
            Store.writeJson(path(U.str(e, "id")), e);
            return Api.Resp.ok(out(e));
        }
        if (p.size() == 2 && q.method().equals("DELETE")) {
            Map<String, Object> e = ALL.get(p.get(1));
            if (e == null) return Api.Resp.err(404, "No such entry.");
            if (usedBy(p.get(1)) != null) return Api.Resp.err(400, "The project “" + usedBy(p.get(1)) + "” makes its videos with this. Change that project's site first.");
            stop(p.get(1));
            ALL.remove(p.get(1));
            Bin.put("local-model", U.str(e, "name"), List.of(path(p.get(1))), U.obj("id", p.get(1)));   // into Recently deleted (2026-12-02)
            Store.touch(path(p.get(1)));
            return Api.Resp.ok(U.obj("ok", true));   // its model folder is the owner's: left as it is
        }
        return null;
    }

    /** Each locally hosted entry with a role that makes something, as a site of its Connections kind, so every place that
     *  picks a site (a project's site, who makes scenes, caption, audio and image sites) can pick it too. The id is the
     *  entry's id; "local": true marks it. Role "other" isn't offered anywhere. */
    static Map<String, Map<String, Object>> asSites() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            for (Map<String, Object> e : ALL.values()) {
                if (U.str(e, "role").equals("other")) continue;
                String id = U.str(e, "id");
                String page = U.str(e, "type").equals("page") ? U.str(e, "page_path") : "/";
                out.put(id, U.obj("id", id, "name", U.str(e, "name"), "url", "http://127.0.0.1:" + (long) U.num(e, "port") + (page.isEmpty() ? "/" : page),
                        "note", U.str(e, "note"), "domains", List.of(), "plan", "on this Mac", "custom", false, "local", true,
                        "role", U.str(e, "role"), "kind", defaultSection(U.str(e, "role"))));
                if (e.get("media") != null) out.get(id).put("media", e.get("media"));
            }
        }
        return out;
    }

    /** The project that uses this entry as its site, if any. */
    static String usedBy(String id) {
        for (Map<String, Object> p : Store.PROJECTS.values()) if (U.str(p, "site").equals(id)) return U.str(p, "name");
        return null;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean PICKING = new java.util.concurrent.atomic.AtomicBoolean();

    /** POST /local-models/pick-folder {folder?}: the Mac's own "choose a folder" window (Finder's), opening at the
     *  typed folder or user-data/models/. Answers {folder} (a name inside user-data/models/ when it's there, else the
     *  full path), {cancelled: true}, or an error. Waits while the window is open; one at a time. */
    static Api.Resp pickFolder(Map<String, Object> body) {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) return Api.Resp.err(400, "Choosing a folder in Finder works only on a Mac: type its path instead.");
        if (!PICKING.compareAndSet(false, true)) return Api.Resp.err(409, "A folder window is already open: look for it behind this one.");
        try {
            Path start = folderOf(U.str(body, "folder"));
            if (start == null || !Files.isDirectory(start)) start = modelsDir();
            try { Files.createDirectories(start); } catch (IOException ignored) { /* the window opens elsewhere */ }
            String esc = start.toString().replace("\\", "\\\\").replace("\"", "\\\"");
            U.Run r = U.run("osascript", "-e", "activate",
                    "-e", "POSIX path of (choose folder with prompt \"Choose the model's folder\" default location (POSIX file \"" + esc + "\"))");
            if (r.code() != 0) return r.err().contains("-128") || r.err().toLowerCase(Locale.ROOT).contains("cancel")
                    ? Api.Resp.ok(U.obj("cancelled", true)) : Api.Resp.err(500, "The folder window didn't open: " + r.err());
            Path chosen = Path.of(new String(r.out()).strip()).normalize();
            Path models = modelsDir().normalize();
            String folder = chosen.startsWith(models) && !chosen.equals(models) ? models.relativize(chosen).toString() : chosen.toString();
            return Api.Resp.ok(U.obj("folder", folder, "folder_path", chosen.toString(), "has_manifest", Files.isRegularFile(chosen.resolve("pixel-host.json"))));
        } finally {
            PICKING.set(false);
        }
    }

    /** Connections section a role is shown in: voices and music in Audio, word timing in Captions, image makers in Images, scorers in Scoring, the rest in Video. */
    static String defaultSection(String role) {
        return switch (role) { case "voice", "music" -> "audio"; case "timing" -> "captions"; case "image" -> "images"; case "score" -> "scoring"; case "cutout" -> "background-removal"; case "render" -> "render"; default -> "video"; };
    }

    // ------------------------------------------------------------ running (outside the lock)
    static Map<String, Object> entry(String id) { synchronized (Store.LOCK) { return ALL.get(id) == null ? null : new LinkedHashMap<>(ALL.get(id)); } }

    static boolean healthy(Map<String, Object> e) {
        try {
            String path = U.str(e, "type").equals("page") ? U.str(e, "page_path") : U.str(e, "health");
            HttpResponse<Void> r = CLIENT.send(HttpRequest.newBuilder(URI.create(base(e) + path)).timeout(Duration.ofSeconds(4)).GET().build(), HttpResponse.BodyHandlers.discarding());
            return r.statusCode() >= 200 && r.statusCode() < 400;
        } catch (IOException | IllegalArgumentException e2) { return false; }
        catch (InterruptedException e2) { Thread.currentThread().interrupt(); return false; }
    }

    static boolean portTaken(long port) {
        try (Socket s = new Socket()) { s.connect(new InetSocketAddress("127.0.0.1", (int) port), 300); return true; }
        catch (IOException e) { return false; }
    }

    static void setStatus(String id, String status, String error) {
        String was = STATUS.put(id, status), werr = error == null ? ERROR.remove(id) : ERROR.put(id, error);
        if (!status.equals(was) || (error != null && !error.equals(werr))) Store.REV.incrementAndGet();
    }

    static void used(String id) { Run r = RUNNING.get(id); if (r != null) r.lastUsed()[0] = System.currentTimeMillis(); }

    /** Start it (if it isn't answering already) and wait for its health check. Null when it's up, else why not. */
    static synchronized String ensure(String id) {
        Map<String, Object> e = entry(id);
        if (e == null) return "No such entry.";
        if (healthy(e)) {
            RUNNING.putIfAbsent(id, new Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()}));
            used(id);
            setStatus(id, "running", null);
            return null;
        }
        String start = U.str(e, "start");
        if (start.isBlank()) { setStatus(id, "stopped", "It isn't answering on port " + (long) U.num(e, "port") + ", and it has no start command: start it yourself, then press Check."); return ERROR.get(id); }
        if (portTaken((long) U.num(e, "port"))) { setStatus(id, "error", "Port " + (long) U.num(e, "port") + " is in use by something else that doesn't answer " + U.str(e, "health") + "."); return ERROR.get(id); }
        Path folder = folderOf(U.str(e, "folder"));
        if (folder == null || !Files.isDirectory(folder)) { setStatus(id, "error", "Its folder isn't there: " + folder); return ERROR.get(id); }
        String cmd = start.replace("{port}", String.valueOf((long) U.num(e, "port"))).replace("{folder}", folder.toString());
        try {
            Files.createDirectories(logPath(id).getParent());
            ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", cmd).directory(folder.toFile()).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(logPath(id).toFile()));
            pb.environment().put("PORT", String.valueOf((long) U.num(e, "port")));
            pb.environment().put("PIXEL_STUDIOS_MODEL", "1");
            Files.writeString(logPath(id), "\n--- " + U.stamp() + " starting: " + cmd + "\n", StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            Process proc = pb.start();
            RUNNING.put(id, new Run(proc, System.currentTimeMillis(), new long[]{System.currentTimeMillis()}));
            setStatus(id, "starting", null);
            long until = System.currentTimeMillis() + (long) (U.num(e, "start_timeout") * 1000);
            while (System.currentTimeMillis() < until) {
                if (!proc.isAlive()) { RUNNING.remove(id); setStatus(id, "error", "It stopped while starting (exit " + proc.exitValue() + "). Last lines of its log:\n" + logTail(id, 15)); return ERROR.get(id); }
                if (healthy(e)) { used(id); setStatus(id, "running", null); return null; }
                U.sleep(0.5);
            }
            stop(id);
            setStatus(id, "error", "It didn't answer " + U.str(e, "health") + " within " + (long) U.num(e, "start_timeout") + " s. Last lines of its log:\n" + logTail(id, 15));
            return ERROR.get(id);
        } catch (IOException ex) {
            setStatus(id, "error", "Couldn't start it: " + ex.getMessage());
            return ERROR.get(id);
        }
    }

    static String logTail(String id, int n) {
        try { List<String> lines = Files.readAllLines(logPath(id)); return String.join("\n", lines.subList(Math.max(0, lines.size() - n), lines.size())); }
        catch (IOException e) { return ""; }
    }

    /** Stop it if the studio started it (its whole process tree). Something started elsewhere is left running. */
    static String stop(String id) {
        Run r = RUNNING.remove(id);
        if (r == null) { setStatus(id, "stopped", null); return null; }
        if (r.process() == null) { setStatus(id, "running", null); RUNNING.put(id, r); return "It was started outside the studio: stop it where it was started."; }
        r.process().descendants().forEach(ProcessHandle::destroy);
        r.process().destroy();
        try { if (!r.process().waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) { r.process().descendants().forEach(ProcessHandle::destroyForcibly); r.process().destroyForcibly(); } }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        setStatus(id, "stopped", null);
        return null;
    }

    /** Every 15 s: hosts the studio started are stopped after their idle minutes; statuses follow what's answering. */
    static void startWatching() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { for (String id : new ArrayList<>(RUNNING.keySet())) stop(id); }));   // quitting stops them all
        U.daemon(() -> {
            while (true) {
                U.sleep(15);
                try {
                    List<Map<String, Object>> es;
                    synchronized (Store.LOCK) { es = new ArrayList<>(ALL.values()); }
                    for (Map<String, Object> e : es) {
                        String id = U.str(e, "id");
                        Run r = RUNNING.get(id);
                        if (r != null && r.process() != null) {
                            if (!r.process().isAlive()) { RUNNING.remove(id); setStatus(id, "stopped", "It stopped by itself. Last lines of its log:\n" + logTail(id, 10)); continue; }
                            double idle = U.num(e, "idle_minutes");
                            if (idle > 0 && System.currentTimeMillis() - r.lastUsed()[0] > idle * 60_000 && !"busy".equals(STATUS.get(id))) { stop(id); continue; }
                        }
                        if (!"starting".equals(STATUS.get(id)) && !"busy".equals(STATUS.get(id))) {
                            boolean up = healthy(e);
                            if (up && !"running".equals(STATUS.get(id))) { RUNNING.putIfAbsent(id, new Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); setStatus(id, "running", null); }
                            if (!up && "running".equals(STATUS.get(id))) { RUNNING.remove(id); setStatus(id, "stopped", null); }
                        }
                    }
                } catch (RuntimeException ex) { System.err.println("local models: " + ex); }
            }
        });
    }

    // ------------------------------------------------------------ testing an entry: a tiny sample for its role
    static Api.Resp test(String id, Map<String, Object> body) {
        synchronized (JOB) { return testNow(id, body); }
    }

    private static Api.Resp testNow(String id, Map<String, Object> body) {
        Map<String, Object> e = entry(id);
        if (e == null) return Api.Resp.err(404, "No such entry.");
        String bad = ensure(id);
        if (bad != null) return Api.Resp.err(502, bad);
        setStatus(id, "busy", null);
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            Files.createDirectories(testsDir());
            res = switch (U.str(e, "type").equals("page") ? "page" : U.str(e, "role")) {
                case "voice" -> testVoice(e, body);
                case "timing" -> testTiming(e, body);
                case "render" -> testRender(e);
                case "cutout" -> testCutout(e);
                default -> U.obj("ok", true, "message", "It answers " + (U.str(e, "type").equals("page") ? U.str(e, "page_path") : U.str(e, "health")) + ".");
            };
        } catch (Exception ex) {
            res = U.obj("ok", false, "message", ex.getMessage() == null ? ex.toString() : ex.getMessage());
        }
        res.put("ms", System.currentTimeMillis() - t0);
        res.put("at", U.stamp());
        LAST_TEST.put(id, res);
        used(id);
        setStatus(id, "running", U.truthy(res, "ok") ? null : U.str(res, "message"));
        return U.truthy(res, "ok") ? Api.Resp.ok(res) : Api.Resp.err(502, "The test didn't work: " + U.str(res, "message"));
    }

    private static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        return CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /** (2026-12-08) post, broken off (null) as soon as stop says so: the host then stops its work (the renderer kills its job). */
    private static HttpResponse<byte[]> postStoppable(Map<String, Object> e, String path, byte[] data, int timeout, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        var f = CLIENT.sendAsync(rq, HttpResponse.BodyHandlers.ofByteArray());
        while (true) {
            try { return f.get(300, java.util.concurrent.TimeUnit.MILLISECONDS); }
            catch (java.util.concurrent.TimeoutException te) { if (stop.getAsBoolean()) { f.cancel(true); return null; } }
            catch (java.util.concurrent.ExecutionException ee) { throw ee.getCause() instanceof IOException io ? io : new IOException(String.valueOf(ee.getCause())); }
        }
    }

    /** Calls a locally hosted model of a role (started if needed; one heavy job at a time): POST path with data; its answer's
     *  bytes, or an IOException saying why not. Outside the lock. */
    static byte[] callRole(String id, String role, String path, byte[] data, String type, int timeout) throws IOException, InterruptedException {
        Map<String, Object> e = entry(id);
        if (e == null || !role.equals(U.str(e, "role"))) throw new IllegalArgumentException("That isn't a locally hosted " + role + " model.");
        synchronized (JOB) {
            String bad = ensure(id);
            if (bad != null) throw new IOException(bad);
            setStatus(id, "busy", null);
            try {
                HttpResponse<byte[]> r = post(e, path, data, type, Map.of(), timeout);
                used(id);
                if (r.statusCode() != 200) throw new IOException(U.str(e, "name") + ": " + errorText(r));
                return r.body();
            } finally {
                setStatus(id, "running", null);
            }
        }
    }

    private static String errorText(HttpResponse<byte[]> r) { String t = new String(r.body(), StandardCharsets.UTF_8); return "it answered " + r.statusCode() + (t.isBlank() ? "" : ": " + t.substring(0, Math.min(300, t.length()))); }

    static Map<String, Object> testVoice(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        List<Object> langs = U.list(e.get("languages"));
        String lang = U.truthy(body, "language") ? U.str(body, "language") : langs.contains("hinglish") ? "hinglish" : langs.contains("hi") ? "hi" : "en";
        String text = U.truthy(body, "text") ? U.str(body, "text") : switch (lang) {
            case "hi" -> "नमस्ते! यह Pixel Studios की आवाज़ की जाँच है।";
            case "hinglish" -> "नमस्ते! This is Pixel Studios, आवाज़ की जाँच.";
            default -> "Hello! This is a voice test from Pixel Studios.";
        };
        String voice = U.truthy(body, "voice") ? U.str(body, "voice") : U.list(e.get("voices")).isEmpty() ? "" : String.valueOf(U.list(e.get("voices")).get(0));
        byte[] req = Json.write(U.obj("text", text, "language", lang, "voice", voice, "speed", 1.0)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/speak", req, "application/json", Map.of(), 300);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/speak: " + errorText(r));
        String ct = r.headers().firstValue("Content-Type").orElse("audio/wav").toLowerCase(Locale.ROOT);
        String ext = ct.contains("mpeg") || ct.contains("mp3") ? ".mp3" : ct.contains("ogg") ? ".ogg" : ".wav";
        Path f = testsDir().resolve(U.str(e, "id") + "-voice" + ext);
        Files.write(f, r.body());
        double d = Media.duration(f);
        if (d <= 0) return U.obj("ok", false, "message", "/speak sent something that isn't audio (" + r.body().length + " bytes, " + ct + ").");
        return U.obj("ok", true, "kind", "audio", "file", Store.udRel(f), "duration", U.round3(d), "text", text, "language", lang, "voice", voice,
                "message", "Spoke " + U.round3(d) + " s of " + lang + (voice.isEmpty() ? "" : " with " + voice) + ".");
    }

    static Map<String, Object> testTiming(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        Path sample = Config.DEFAULTS.resolve("local-model-samples").resolve("hello.wav");
        HttpResponse<byte[]> r = post(e, "/timings", Files.readAllBytes(sample), "audio/wav", Map.of("X-Language", "en"), 300);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/timings: " + errorText(r));
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        List<Object> words = U.list(U.map(v).get("words"));
        if (words.isEmpty()) return U.obj("ok", false, "message", "/timings answered with no words.");
        for (Object o : words) { Map<String, Object> w = U.map(o); if (!(w.get("start") instanceof Number) || !(w.get("end") instanceof Number)) return U.obj("ok", false, "message", "/timings: each word needs start and end in seconds."); }
        return U.obj("ok", true, "kind", "words", "words", words.subList(0, Math.min(words.size(), 40)), "text", U.str(U.map(v), "text"),
                "message", "Found " + words.size() + " words in the sample (\"Hello from Pixel Studios…\").");
    }

    /** A cut-out host's Test: the sample picture (a drawn apple on a soft background) sent to POST /cutout; a PNG with
     *  a see-through background must come back. */
    static Map<String, Object> testCutout(Map<String, Object> e) throws IOException, InterruptedException {
        byte[] pic = Files.readAllBytes(Config.DEFAULTS.resolve("local-model-samples").resolve("cutout-sample.jpg"));
        HttpResponse<byte[]> r = post(e, "/cutout", pic, "image/jpeg", Map.of(), 120);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/cutout: " + errorText(r));
        Path f = testsDir().resolve(U.str(e, "id") + "-cutout.png");
        Files.write(f, r.body());
        Boolean bare = Transparency.ofBytes(r.body());
        if (!Boolean.TRUE.equals(bare)) return U.obj("ok", false, "kind", "image", "file", Store.udRel(f), "message", "/cutout answered, but what came back " + (bare == null ? "isn't a picture" : "still has its background") + ".");
        return U.obj("ok", true, "kind", "image", "file", Store.udRel(f), "message", "Cut the sample apple out of its background (a see-through PNG).");
    }

    static Map<String, Object> testRender(Map<String, Object> e) throws IOException, InterruptedException {
        String html = Files.readString(Config.DEFAULTS.resolve("local-model-samples").resolve("scene.html"));
        byte[] req = Json.write(U.obj("html", html, "width", 540L, "height", 960L, "fps", 24L, "duration", 2L)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/render", req, "application/json", Map.of(), 600);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/render: " + errorText(r));
        Path f = testsDir().resolve(U.str(e, "id") + "-render.mp4");
        Files.write(f, r.body());
        double d = Media.duration(f);
        if (d <= 0) return U.obj("ok", false, "message", "/render sent something that isn't a video (" + r.body().length + " bytes).");
        return U.obj("ok", true, "kind", "video", "file", Store.udRel(f), "duration", U.round3(d), "message", "Rendered a " + U.round3(d) + " s sample scene.");
    }

    // ------------------------------------------------------------ making a scene on this Mac (role "render")

    /** The local renderer that makes this clip, or null: the scene's own maker when it names a local renderer
     *  (site:&lt;id&gt;), else the project's site when that's one; for scenes the studio makes (render, custom), the project's
     *  renderer or the first renderer in Connections. Chosen by role, never by name. */
    static Map<String, Object> rendererFor(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> eff = new LinkedHashMap<>();
        Scenes.addEffective(eff, reel, clip);
        String mk = U.str(eff, "maker_effective");
        if (mk.isEmpty()) mk = "site";
        String sid = mk.startsWith("site:") ? mk.substring(5) : U.str(Model.project(reel), "site");
        Map<String, Object> e = ALL.get(sid);
        if (e != null && U.str(e, "role").equals("render")) return new LinkedHashMap<>(e);
        if (mk.equals("render") || mk.equals("custom"))
            for (Map<String, Object> x : ALL.values()) if (U.str(x, "role").equals("render")) return new LinkedHashMap<>(x);
        return null;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/render {html, duration, fps?, quality?}: the scene (HTML and CSS animations,
     *  as the page builds it from its template, or any scene an agent wrote) is sent to the clip's local renderer at the
     *  project's frame size, and the MP4 it gives back becomes the clip's video (cropped and probed like any other).
     *  Pictures it points at inside the studio (/user-data/…, /template-samples/…) are put inside the HTML first, so a
     *  renderer never needs to reach the studio. One heavy job at a time. */
    static Api.Resp renderClip(String rid, String cid, Map<String, Object> body) {
        Map<String, Object> reel, clip, e;
        long w, h;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Model.findClip(reel, cid);
            if (clip == null) return Api.Resp.err(404, "Clip not found");
            e = rendererFor(reel, clip);
            if (e == null) return Api.Resp.err(400, "No renderer makes this scene: its maker is an online site. Pick a renderer from Connections → Video → Locally hosted in Scene → Made, or as the project's site.");
            boolean wide = "landscape".equals(Model.projectFormat(Model.project(reel)));
            w = wide ? 1920 : 1080; h = wide ? 1080 : 1920;
        }
        String html = U.str(body, "html");
        double duration = U.num(body, "duration");
        long fps = body.get("fps") instanceof Number n ? n.longValue() : 30;
        if (html.isBlank()) return Api.Resp.err(400, "html is needed: the scene as HTML and CSS animations.");
        if (html.length() > 5_000_000) return Api.Resp.err(400, "The scene's HTML is too big (over 5 MB before pictures).");
        if (!(duration >= 0.5 && duration <= 600)) return Api.Resp.err(400, "duration is 0.5 to 600 seconds.");
        if (fps < 1 || fps > 60) return Api.Resp.err(400, "fps is 1 to 60.");
        String quality = List.of("draft", "standard", "high").contains(U.str(body, "quality")) ? U.str(body, "quality") : "standard";
        String id = U.str(e, "id");
        // (2026-12-03, Ayan) it waits its turn in the build queue (Builds): never rendered while a video builds
        String title, scene;
        synchronized (Store.LOCK) {
            title = U.str(reel, "title");
            List<Map<String, Object>> cs = U.maps(reel.get("clips"));
            scene = U.truthy(clip, "name") ? "“" + U.str(clip, "name") + "”" : "scene " + (cs.indexOf(clip) + 1);
        }
        String wait = Builds.sceneTurn(rid, cid, title, scene, duration * 4 + 10, 60L * 60 * 1000);
        if (wait != null) return Api.Resp.err(409, wait);
        try {
            synchronized (Store.LOCK) {   // as it is now: it may have been deleted while it waited
                reel = Store.REELS.get(rid);
                clip = reel == null ? null : Model.findClip(reel, cid);
                if (clip == null) return Api.Resp.err(409, "The scene was deleted while it waited in the build queue, so it wasn't made.");
            }
            return renderTurn(rid, cid, reel, clip, e, body, html, duration, fps, quality, w, h);
        } finally { Builds.sceneDone(rid, cid); }
    }

    private static Api.Resp renderTurn(String rid, String cid, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> e,
                                       Map<String, Object> body, String html, double duration, long fps, String quality, long w, long h) {
        String id = U.str(e, "id");
        synchronized (JOB) {
            String bad = ensure(id);
            if (bad != null) return Api.Resp.err(502, bad);
            setStatus(id, "busy", null);
            synchronized (Store.LOCK) { clip.put("rendering", U.obj("by", U.str(e, "name"), "since", U.stamp())); Store.touchReel(reel); }
            long t0 = System.currentTimeMillis();
            Path tmp = null;
            Map<String, Object> files = new LinkedHashMap<>();   // background videos, as files the renderer copies into its job folder
            try {
                String full = inlinePictures(withVideoFiles(html, duration, files));
                AddOns.SceneHtml threeD = AddOns.as("3d-player", AddOns.SceneHtml.class);   // 3D characters (the 3D player add-on): its runtime and their models go inside the scene
                if (threeD != null) full = threeD.expand(full);
                Map<String, Object> ask = U.obj("html", full, "width", w, "height", h, "fps", fps, "duration", duration, "quality", quality);
                if (!files.isEmpty()) ask.put("files", files);
                byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
                if (req.length > 20_000_000)   // (code review 2026-12-08 #35) the renderer hangs up on more, which only said "Connection reset"
                    return Api.Resp.err(413, String.format(java.util.Locale.ROOT, "This scene is %.1f MB to send, and %s takes at most 20 MB: use smaller pictures or 3D models in it.", req.length / 1e6, U.str(e, "name")));
                HttpResponse<byte[]> r = postStoppable(e, "/render", req, 900, () -> Builds.sceneStopped(rid, cid));
                if (r == null) return Api.Resp.err(409, "Cancelled: you stopped making this scene, so nothing was saved. Its video is as it was.");
                used(id);
                if (r.statusCode() != 200) return Api.Resp.err(502, U.str(e, "name") + " couldn't render it: " + errorText(r));
                tmp = Files.createTempFile("pixel-render-", ".mp4");
                Files.write(tmp, r.body());
                if (Media.duration(tmp) <= 0) return Api.Resp.err(502, U.str(e, "name") + " sent something that isn't a video (" + r.body().length + " bytes).");
                long ms = System.currentTimeMillis() - t0;
                synchronized (Store.LOCK) {
                    Map<String, Object> now = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                    if (now == null) return Api.Resp.err(409, "The scene was deleted while it was being rendered, so nothing was saved.");
                    clip = now;
                    reel = Store.REELS.get(rid);
                    clip.remove("rendering");
                    clip.put("source_name", "Made on this Mac by " + U.str(e, "name") + ".mp4");
                    clip.put("source_site", id);
                    clip.put("rendered", U.obj("by", U.str(e, "name"), "renderer", id, "at", U.stamp(), "ms", ms, "duration", duration, "width", w, "height", h, "fps", fps));
                    String sig = U.str(body, "sig");   // what the scene was drawn from (template, pictures, morphs, words, subtitles, length): Compile makes it again when that changes
                    if (sig.matches("[a-z0-9]{1,40}")) U.map(clip.get("rendered")).put("sig", sig);
                    Media.attachFile(reel, clip, tmp, true);
                    tmp = null;
                    // (2026-12-04) its watermarks were drawn into this very file (a template's watermark layer): not stamped again
                    if (U.truthy(body, "watermarks_drawn") && clip.get("rendered") != null) {
                        U.map(clip.get("rendered")).put("marked_file", U.str(clip, "original"));
                        if (U.str(body, "sig_plain").matches("[a-z0-9]{1,40}")) U.map(clip.get("rendered")).put("sig_plain", U.str(body, "sig_plain"));
                        Store.saveReel(reel);
                    }
                    return Api.Resp.ok(Model.clipOut(reel, clip));
                }
            } catch (Exception ex) {
                return Api.Resp.err(502, "Rendering didn't work: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
            } finally {
                synchronized (Store.LOCK) { if (clip.remove("rendering") != null) Store.touchReel(reel); }
                setStatus(id, "running", null);
                U.deleteQuietly(tmp);
                for (Object f : files.values()) U.deleteQuietly(Path.of(String.valueOf(f)));
            }
        }
    }

    private static final java.util.regex.Pattern VIDEO_REF = java.util.regex.Pattern.compile("src=\"/user-data/([^\"#?]+\\.mp4)(?:#t=([0-9.]+))?\"");

    /** Background videos the scene plays (src="/user-data/media/videos/files/….mp4#t=start", Catalog → Videos): each
     *  is cut from its start, looped to the scene's length, into a file of its own, and the scene points at it by name
     *  (bg-0.mp4…). The renderer is sent {files: {name: path on this Mac}} and copies them next to the scene: a video
     *  can't be put inside the HTML as a picture can. */
    static String withVideoFiles(String html, double duration, Map<String, Object> files) throws IOException {
        java.util.regex.Matcher m = VIDEO_REF.matcher(html);
        StringBuilder out = new StringBuilder();
        Map<String, String> done = new java.util.HashMap<>();
        while (m.find()) {
            Path f = Config.UD.resolve(java.net.URLDecoder.decode(m.group(1).replace("+", "%2B"), StandardCharsets.UTF_8)).normalize();
            String rep = m.group();
            if (f.startsWith(Videos.filesDir().normalize()) && Files.isRegularFile(f)) {
                double start = m.group(2) == null ? 0 : Double.parseDouble(m.group(2));
                String key = f + "#" + start, name = done.get(key);
                if (name == null) {
                    name = "bg-" + files.size() + ".mp4";
                    files.put(name, Videos.renderCut(f, start, duration).toString());
                    done.put(key, name);
                }
                rep = "src=\"" + name + "\"";
            }
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static final java.util.regex.Pattern PICTURE_REF = java.util.regex.Pattern.compile("(?<=[\"'(])/(user-data|template-samples)/([^\"')?#\s]+)(?:[?#][^\"')\s]*)?");

    /** Pictures the scene points at inside the studio, put inside it as data: addresses. */
    static String inlinePictures(String html) throws IOException {
        java.util.regex.Matcher m = PICTURE_REF.matcher(html);
        StringBuilder out = new StringBuilder();
        Map<String, String> done = new java.util.HashMap<>();
        while (m.find()) {
            String rel = java.net.URLDecoder.decode(m.group(2).replace("+", "%2B"), StandardCharsets.UTF_8);
            Path root = m.group(1).equals("user-data") ? Config.UD : Config.STATIC.resolve("template-samples");
            Path f = root.resolve(rel).normalize();
            String type = switch (Main.ext(f)) { case ".png" -> "image/png"; case ".jpg", ".jpeg" -> "image/jpeg"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; case ".svg" -> "image/svg+xml"; default -> ""; };
            String rep = m.group();
            if (f.startsWith(root) && !type.isEmpty() && Files.isRegularFile(f) && !f.startsWith(Config.UD.resolve("accounts")))
                rep = done.computeIfAbsent(f.toString(), k -> { try { return "data:" + type + ";base64," + java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(f)); } catch (IOException x) { return m.group(); } });
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** The network routes: POST /local-models/&lt;id&gt;/start | stop | check | test {text?, language?, voice?}. */
    static Api.Resp network(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() == 2 && p.get(0).equals("local-models") && p.get(1).equals("pick-folder") && q.method().equals("POST")) return pickFolder(q.body());
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("render") && q.method().equals("POST"))
            return renderClip(p.get(1), p.get(3), q.body());
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && q.method().equals("POST"))
            return Voice.make(p.get(1), p.get(3), q.body());   // the scene's voice, plain or expressive
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("upload") && q.method().equals("POST")) {
            try { return Voice.upload(p.get(1), p.get(3), q); }   // (2026-12-02) a voice from the Mac
            catch (IOException e) { return Api.Resp.err(502, "The voice couldn't be read: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Api.Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice-more") && q.method().equals("POST")) {
            try { return VoiceMore.set(p.get(1), p.get(3), q.body()); }   // (2026-12-08) its voice pieces after the first
            catch (IOException e) { return Api.Resp.err(502, "Its words couldn't be timed: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Api.Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice-more") && p.get(5).equals("speak") && q.method().equals("POST")) {
            try { return VoiceMore.speak(p.get(1), p.get(3), q.body()); }   // (2026-12-08) a voice piece's words, spoken
            catch (IOException e) { return Api.Resp.err(502, "Making the voice didn't work: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Api.Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("use-heard") && q.method().equals("POST"))
            return Voice.useHeard(p.get(1), p.get(3), q.body());   // (2026-12-02) the narration made what its voice says
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("retime") && q.method().equals("POST")) {
            try { return Voice.retime(p.get(1), p.get(3)); }   // (2026-12-02) its words timed again
            catch (IOException e) { return Api.Resp.err(502, "Timing didn't work: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Api.Resp.err(500, "Interrupted"); }
        }
        try {   // (2026-12-03) the add-ons' routes (the voice studio: voice-studio/…), when they're installed
            Api.Resp ar = AddOns.route(q);
            if (ar != null) return ar;
        } catch (Exception e) { return Api.Resp.err(500, "An add-on failed: " + e.getMessage()); }
        if (q.parts().size() >= 1 && q.parts().get(0).equals("voice-studio") && !AddOns.has("voice-studio"))
            return Api.Resp.err(404, "The voice studio isn't installed. Contact the app administrator to get it.");
        if (p.size() != 3 || !p.get(0).equals("local-models") || !q.method().equals("POST")) return null;
        String id = p.get(1);
        if (entry(id) == null) return Api.Resp.err(404, "No such entry.");
        return switch (p.get(2)) {
            case "start" -> { String bad = ensure(id); yield bad == null ? Api.Resp.ok(out(entry(id))) : Api.Resp.err(502, bad); }
            case "stop" -> { String bad = stop(id); yield bad == null ? Api.Resp.ok(out(entry(id))) : Api.Resp.err(400, bad); }
            case "check" -> {
                Map<String, Object> e = entry(id);
                boolean up = healthy(e);
                if (up) { RUNNING.putIfAbsent(id, new Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); setStatus(id, "running", null); }
                else if (RUNNING.get(id) == null || RUNNING.get(id).process() == null) { RUNNING.remove(id); setStatus(id, "stopped", null); }
                yield Api.Resp.ok(out(e));
            }
            case "test" -> test(id, q.body());
            default -> null;
        };
    }
}
