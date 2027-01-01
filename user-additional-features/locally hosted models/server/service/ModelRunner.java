package pixelstudios.addons.localmodels.service;

import pixelstudios.util.Computer;
import pixelstudios.util.Log;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Starting, stopping and checking a model. */
public final class ModelRunner {
    // ------------------------------------------------------------ running (outside the lock)
    public static Map<String, Object> entry(String id) {
        Map<String, Object> e;
        synchronized (Store.LOCK) { e = LocalModels.ALL.get(id) == null ? null : new LinkedHashMap<>(LocalModels.ALL.get(id)); }
        if (e != null) HostNotes.addActing(e);   // (2026-12-29) what it does itself, read from its folder
        return e;
    }

    public static boolean healthy(Map<String, Object> e) {
        try {
            String path = Util.str(e, Keys.TYPE).equals("page") ? Util.str(e, AiKeys.PAGE_PATH) : Util.str(e, AiKeys.HEALTH);
            HttpResponse<Void> r = LocalModels.CLIENT.send(HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(4)).GET().build(), HttpResponse.BodyHandlers.discarding());
            return r.statusCode() >= 200 && r.statusCode() < 400;
        } catch (IOException | IllegalArgumentException e2) { return false; }
        catch (InterruptedException e2) { Thread.currentThread().interrupt(); return false; }
    }

    static boolean portTaken(long port) {
        try (Socket s = new Socket()) { s.connect(new InetSocketAddress("127.0.0.1", (int) port), 300); return true; }
        catch (IOException e) { return false; }
    }

    public static void setStatus(String id, String status, String error) {
        String was = LocalModels.STATUS.put(id, status), werr = error == null ? LocalModels.ERROR.remove(id) : LocalModels.ERROR.put(id, error);
        if (!status.equals(was) || (error != null && !error.equals(werr))) StoreChanges.bump();
    }

    public static void used(String id) { LocalModels.Run r = LocalModels.RUNNING.get(id); if (r != null) r.lastUsed()[0] = System.currentTimeMillis(); }

    /** The environment variable that holds a local model's folder while its start command runs. */
    public static final String FOLDER_ENV = "PS_FOLDER";
    /** (2026-12-30) The one that holds the folder of the hosts that come with the app: {hosts} in a start command. */
    public static final String HOSTS_ENV = "PS_HOSTS";
    private static final Map<String, String> PLACES = Map.of("{folder}", FOLDER_ENV, "{hosts}", HOSTS_ENV);

    /** The placeholder standing at i, or null. */
    private static String placeAt(String cmd, int i) {
        for (String ph : PLACES.keySet()) if (cmd.startsWith(ph, i)) return ph;
        return null;
    }

    /**
     * The start command with each {folder} (and {hosts}: $PS_HOSTS) turned into a reference to $PS_FOLDER, which ensure() puts in the
     * command's environment, so a folder whose name has spaces, quotes or $ in it is passed whole and never run.
     * The reference fits where the placeholder stands: "${PS_FOLDER}" in a bare word, ${PS_FOLDER} inside double
     * quotes (so "{folder}/venv/bin/python" stays one path) and '"${PS_FOLDER}"' inside single quotes.
     */
    public static String withFolder(String cmd) { return Computer.WINDOWS ? withFolderWindows(cmd) : withFolderShell(cmd); }

    /** The same for Windows' command prompt: %PS_FOLDER%, in double quotes unless it already stands inside them. */
    public static String withFolderWindows(String cmd) {
        StringBuilder out = new StringBuilder(cmd.length() + 16);
        boolean quoted = false;
        for (int i = 0; i < cmd.length(); ) {
            String ph = placeAt(cmd, i);
            if (ph != null) { String ref = "%" + PLACES.get(ph) + "%"; out.append(quoted ? ref : "\"" + ref + "\""); i += ph.length(); continue; }
            if (cmd.charAt(i) == '"') quoted = !quoted;
            out.append(cmd.charAt(i++));
        }
        return out.toString();
    }

    /** What runs a start command: the shell, or on Windows the command prompt. (/s: it takes off just the outer quotes Java
     *  puts round the command; the space at the end makes sure Java puts them.) */
    public static List<String> shell(String cmd, boolean windows) { return windows ? List.of("cmd.exe", "/d", "/s", "/c", cmd + " ") : List.of("/bin/sh", "-c", cmd); }

    public static String withFolderShell(String cmd) {
        StringBuilder out = new StringBuilder(cmd.length() + 16);
        char quote = 0;
        for (int i = 0; i < cmd.length(); ) {
            String ph = placeAt(cmd, i);
            if (ph != null) {
                String ref = "${" + PLACES.get(ph) + "}";
                out.append(quote == '"' ? ref : quote == '\'' ? "'\"" + ref + "\"'" : "\"" + ref + "\"");
                i += ph.length();
                continue;
            }
            char c = cmd.charAt(i);
            out.append(c);
            if (c == '\\' && quote != '\'' && i + 1 < cmd.length()) { out.append(cmd.charAt(i + 1)); i += 2; continue; }
            if (quote == 0 && (c == '"' || c == '\'')) quote = c;
            else if (c == quote) quote = 0;
            i++;
        }
        return out.toString();
    }

    /** (2026-12-30) How many questions each model is answering now, and the settings each was started with. */
    private static final Map<String, java.util.concurrent.atomic.AtomicInteger> ASKED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> STARTED_WITH = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long QUIET_MS = 5000;

    /** Held while a question is being answered, so the model isn't stopped for a changed setting meanwhile. */
    interface Asking extends AutoCloseable { @Override void close(); }

    static Asking asking(String id) {
        var n = ASKED.computeIfAbsent(id, k -> new java.util.concurrent.atomic.AtomicInteger());
        n.incrementAndGet();
        return () -> { used(id); n.decrementAndGet(); };
    }

    /** Started here with other settings than it has now, and free: not answering, and not between a scene's lines. */
    private static boolean settingsChanged(String id, Map<String, Object> e) {
        LocalModels.Run r = LocalModels.RUNNING.get(id);
        if (r == null || r.process() == null || !STARTED_WITH.containsKey(id) || STARTED_WITH.get(id).equals(HostSettings.environment(e))) return false;
        var n = ASKED.get(id);
        return (n == null || n.get() == 0) && !"busy".equals(LocalModels.STATUS.get(id)) && System.currentTimeMillis() - r.lastUsed()[0] > QUIET_MS;
    }

    /** Start it (if it isn't answering already) and wait for its health check. Null when it's up, else why not. */
    public static synchronized String ensure(String id) {
        Map<String, Object> e = entry(id);
        if (e == null) return "No such entry.";
        if (settingsChanged(id, e)) stop(id);   // its settings go with its start: a change is taken up the next time it's asked
        if (healthy(e)) {
            LocalModels.running.putIfAbsent(id, new LocalModels.Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()}));
            used(id);
            setStatus(id, "running", null);
            return null;
        }
        String start = Util.str(e, Keys.START);
        if (start.isBlank()) { setStatus(id, "stopped", "It isn't answering on port " + (long) Util.num(e, Keys.PORT) + ", and it has no start command: start it yourself, then press Check."); return LocalModels.ERROR.get(id); }
        if (portTaken((long) Util.num(e, Keys.PORT))) { setStatus(id, "error", "Port " + (long) Util.num(e, Keys.PORT) + " is in use by something else that doesn't answer " + Util.str(e, AiKeys.HEALTH) + "."); return LocalModels.ERROR.get(id); }
        Path folder = LocalModels.folderOf(Util.str(e, Keys.FOLDER));
        if (folder == null || !Files.isDirectory(folder)) { setStatus(id, "error", "Its folder isn't there: " + folder); return LocalModels.ERROR.get(id); }
        Path host = HostNotes.appHost(e);
        if (host != null && !Files.isDirectory(host)) { setStatus(id, "error", "Its program isn't in the app: " + host); return LocalModels.ERROR.get(id); }
        String cmd = withFolder(LocalModels.movedHosts(LocalModels.startHere(e, folder, Computer.WINDOWS)).replace("{port}", String.valueOf((long) Util.num(e, Keys.PORT))));
        try {
            Files.createDirectories(LocalModels.logPath(id).getParent());
            ProcessBuilder pb = new ProcessBuilder(shell(cmd, Computer.WINDOWS)).directory(folder.toFile()).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(LocalModels.logPath(id).toFile()));
            pb.environment().put(AiKeys.PORT, String.valueOf((long) Util.num(e, Keys.PORT)));
            pb.environment().put(AiKeys.PIXEL_STUDIOS_MODEL, "1");
            if (Computer.WINDOWS) pb.environment().put("PYTHONUTF8", "1");   // Python there reads and prints Hindi only when told to use UTF-8
            pb.environment().put(FOLDER_ENV, folder.toString());
            if (host != null) { pb.environment().put(HOSTS_ENV, LocalModels.hosts().toString()); pb.environment().put("PYTHONDONTWRITEBYTECODE", "1"); }   // nothing written beside the app's own program
            Map<String, String> settings = HostSettings.environment(e);
            pb.environment().putAll(settings);
            STARTED_WITH.put(id, settings);
            Files.writeString(LocalModels.logPath(id), "\n--- " + Util.stamp() + " starting: " + cmd + " (" + FOLDER_ENV + "=" + folder + ")\n", StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            Process proc = pb.start();
            LocalModels.running.put(id, new LocalModels.Run(proc, System.currentTimeMillis(), new long[]{System.currentTimeMillis()}));
            setStatus(id, "starting", null);
            long until = System.currentTimeMillis() + (long) (Util.num(e, AiKeys.START_TIMEOUT) * 1000);
            while (System.currentTimeMillis() < until) {
                if (!proc.isAlive()) { LocalModels.running.remove(id); setStatus(id, "error", "It stopped while starting (exit " + proc.exitValue() + "). Last lines of its log:\n" + logTail(id, 15)); return LocalModels.ERROR.get(id); }
                if (healthy(e)) { used(id); setStatus(id, "running", null); return null; }
                Util.sleep(0.5);
            }
            stop(id);
            setStatus(id, "error", "It didn't answer " + Util.str(e, AiKeys.HEALTH) + " within " + (long) Util.num(e, AiKeys.START_TIMEOUT) + " s. Last lines of its log:\n" + logTail(id, 15));
            return LocalModels.ERROR.get(id);
        } catch (IOException ex) {
            setStatus(id, "error", "Couldn't start it: " + ex.getMessage());
            return LocalModels.ERROR.get(id);
        }
    }

    public static String logTail(String id, int n) {
        try { List<String> lines = Files.readAllLines(LocalModels.logPath(id)); return String.join("\n", lines.subList(Math.max(0, lines.size() - n), lines.size())); }
        catch (IOException e) { return ""; }
    }

    /** (2027-01-01) Stop it to free its memory, unless it is answering something. */
    public static synchronized void rest(String id) {
        var n = ASKED.get(id);
        if ((n == null || n.get() == 0) && !"busy".equals(LocalModels.STATUS.get(id)) && LocalModels.RUNNING.get(id) != null && LocalModels.RUNNING.get(id).process() != null) stop(id);
    }

    /** Stop it if the studio started it (its whole process tree). Something started elsewhere is left running. */
    public static String stop(String id) {
        LocalModels.Run r = LocalModels.running.remove(id);
        if (r == null) { setStatus(id, "stopped", null); return null; }
        if (r.process() == null) { setStatus(id, "running", null); LocalModels.running.put(id, r); return "It was started outside the studio: stop it where it was started."; }
        r.process().descendants().forEach(ProcessHandle::destroy);
        r.process().destroy();
        try { if (!r.process().waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) { r.process().descendants().forEach(ProcessHandle::destroyForcibly); r.process().destroyForcibly(); } }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        setStatus(id, "stopped", null);
        return null;
    }

    /** Every 15 s: hosts the studio started are stopped after their idle minutes; statuses follow what's answering. */
    public static void startWatching() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { for (String id : new ArrayList<>(LocalModels.RUNNING.keySet())) stop(id); ModelSetup.quit(); }));   // quitting stops them all
        Util.daemon(() -> {
            while (true) {
                Util.sleep(15);
                try {
                    List<Map<String, Object>> es;
                    synchronized (Store.LOCK) { es = new ArrayList<>(LocalModels.ALL.values()); }
                    for (Map<String, Object> e : es) {
                        String id = Util.str(e, Keys.ID);
                        LocalModels.Run r = LocalModels.RUNNING.get(id);
                        if (r != null && r.process() != null) {
                            if (!r.process().isAlive()) { LocalModels.running.remove(id); setStatus(id, "stopped", "It stopped by itself. Last lines of its log:\n" + logTail(id, 10)); continue; }
                            double idle = Util.num(e, AiKeys.IDLE_MINUTES);
                            if (idle > 0 && System.currentTimeMillis() - r.lastUsed()[0] > idle * 60_000 && !"busy".equals(LocalModels.STATUS.get(id))) { stop(id); continue; }
                        }
                        if (!"starting".equals(LocalModels.STATUS.get(id)) && !"busy".equals(LocalModels.STATUS.get(id))) {
                            boolean up = healthy(e);
                            if (up && !"running".equals(LocalModels.STATUS.get(id))) { LocalModels.running.putIfAbsent(id, new LocalModels.Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); setStatus(id, "running", null); }
                            if (!up && "running".equals(LocalModels.STATUS.get(id))) { LocalModels.running.remove(id); setStatus(id, "stopped", null); }
                        }
                    }
                } catch (RuntimeException ex) { Log.warn("local models: " + ex); }
            }
        });
    }
}
