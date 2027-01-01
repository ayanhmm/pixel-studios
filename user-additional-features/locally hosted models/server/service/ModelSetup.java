package pixelstudios.addons.localmodels.service;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Computer;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.ProgramFinder;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * The Set up button of a model that comes with the app (2026-12-30): runs the app's own user-accessible-models/setup.py,
 * which knows the steps and the exact versions, into user-data/models/&lt;name&gt;/, then adds the model to Connections. Nothing is
 * fetched until the owner has said yes to it ("agreed"), one is set up at a time, and only a model of the app's own can be.
 */
final class ModelSetup {
    private ModelSetup() {}

    static final String AGREED = "agreed", THERE = "there", CANNOT = "cannot", MISSING = "missing", DISK_GB = "disk_gb", FREE_GB = "free_gb", STEP = "step", STATE = "state";

    /** The one being set up, or the last one: its state is working, done, failed or stopped. */
    private static final class Job {
        final String name; final Path log; Process process; volatile String state = "working", said = "";
        Job(String name, Path log) { this.name = name; this.log = log; }
    }
    private static Job job;   // under ModelSetup.class

    /** GET /local-models/setup: {models: [what setup.py --json says, added, show_in], job: {name, state, step, said, log} or null}. */
    static Response list() {
        List<Object> all;
        try { all = about(null); } catch (IOException e) { return Response.err(500, e.getMessage()); }
        for (Object o : all) { Map<String, Object> m = Util.map(o); m.put("added", added(Util.str(m, Keys.NAME)) != null); m.put(AiKeys.SHOW_IN, LocalModels.defaultSection(Util.str(m, Keys.ROLE))); m.put(Keys.ICON, HostNotes.logoFile(m)); }
        return Response.ok(Util.obj("models", all, "job", now()));
    }

    /** POST /local-models/setup {name, agreed: true}. */
    static Response begin(Map<String, Object> body) {
        String name = Util.str(body, Keys.NAME);
        if (!name.matches("[\\w-]+(\\.[\\w-]+)*") || !Files.isRegularFile(LocalModels.hosts().resolve(name).resolve(HostNotes.FILE))) return Response.err(404, "No model called “" + name + "” comes with the app.");
        Map<String, Object> m;
        try { m = Util.map(about(name).get(0)); } catch (IOException e) { return Response.err(500, e.getMessage()); }
        if (!Util.str(m, CANNOT).isEmpty()) return Response.err(400, Util.str(m, CANNOT));
        List<Object> missing = Util.list(m.get(MISSING));
        if (!missing.isEmpty()) return Response.err(400, "Install this first, then press Set up again: " + String.join("; ", missing.stream().map(x -> Util.str(Util.map(x), Keys.NAME) + " (" + Util.str(Util.map(x), "how") + ")").toList()) + ".");
        boolean there = Boolean.TRUE.equals(m.get(THERE));
        if (!there && !Boolean.TRUE.equals(body.get(AGREED))) return Response.err(400, "Setting this up downloads files (about " + Util.num(m, DISK_GB) + " GB on the disk): the owner has to agree to it first.");
        if (!there && Util.num(m, FREE_GB) < Util.num(m, DISK_GB) + 1) return Response.err(400, "Not enough room: it needs about " + Util.num(m, DISK_GB) + " GB and 1 GB to spare, and " + Util.num(m, FREE_GB) + " GB is free.");
        synchronized (ModelSetup.class) {
            if (job != null && job.state.equals("working")) return Response.err(409, "“" + job.name + "” is being set up. One at a time.");
            Job j = new Job(name, LocalModels.logPath("setup-" + name));
            try {
                Files.createDirectories(j.log.getParent());
                ProcessBuilder b = program(name).redirectErrorStream(true).redirectOutput(j.log.toFile());
                b.environment().put("PYTHONUNBUFFERED", "1");
                j.process = b.start();
            } catch (IOException e) { return Response.err(500, "The setup didn't start: " + e.getMessage()); }
            job = j;
            Util.daemon(() -> follow(j));
        }
        return Response.ok(Util.obj("job", now()));
    }

    /** POST /local-models/setup/stop: what is downloaded so far stays, and setting it up again goes on from there. */
    static Response stop() {
        Job j;
        synchronized (ModelSetup.class) { j = job; if (j == null || !j.state.equals("working")) return Response.err(400, "Nothing is being set up."); j.state = "stopped"; }
        end(j);
        return Response.ok(Util.obj("job", now()));
    }

    /** When the studio quits. */
    static synchronized void quit() { if (job != null && job.state.equals("working")) end(job); }

    private static void end(Job j) { j.process.descendants().forEach(ProcessHandle::destroy); j.process.destroy(); }

    private static void follow(Job j) {
        int code;
        try { code = j.process.waitFor(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        String said = "", state = code == 0 ? "done" : "failed";
        try { if (code == 0) said = add(j.name); }
        catch (RuntimeException e) { Log.warn("model setup: " + e); said = "It is set up, but couldn't be added to Connections: add it with ＋."; }
        synchronized (ModelSetup.class) { if (j.state.equals("working")) { j.said = said; j.state = state; } }
    }

    /** Puts it in Connections, as Autofill and Add would, unless it's there already. Why it couldn't be, or an empty text. */
    private static String add(String name) {
        synchronized (Store.LOCK) {
            if (added(name) != null) return "";
            Response read = LocalModels.readFolder(Util.obj(Keys.FOLDER, name));
            Response saved = read.status() == 200 ? new LocalModelServiceImpl().save(new LinkedHashMap<>(Util.map(read.body()))) : read;
            return saved.status() == 200 ? "" : "It is set up, but couldn't be added to Connections: " + Util.str(Util.map(saved.body()), Keys.ERROR);
        }
    }

    /** The Connections entry whose folder this model's is, or null. */
    private static String added(String name) {
        Path folder = LocalModels.folderOf(name);
        synchronized (Store.LOCK) { for (Map<String, Object> e : LocalModels.ALL.values()) if (folder.equals(LocalModels.folderOf(Util.str(e, Keys.FOLDER)))) return Util.str(e, Keys.ID); }
        return null;
    }

    private static Map<String, Object> now() {
        Job j;
        synchronized (ModelSetup.class) { j = job; }
        if (j == null) return null;
        List<String> lines;
        try { lines = new String(Files.readAllBytes(j.log), StandardCharsets.UTF_8).lines().toList(); } catch (IOException e) { lines = List.of(); }
        String step = lines.stream().filter(l -> l.startsWith("STEP ")).reduce((a, b) -> b).orElse("").replaceFirst("^STEP ", "Step ");
        return Util.obj(Keys.NAME, j.name, STATE, j.state, STEP, step, "said", j.said, Keys.LOG, String.join("\n", lines.subList(Math.max(0, lines.size() - 40), lines.size())));
    }

    private static ProcessBuilder program(String... args) throws IOException {
        for (String python : ProgramFinder.pythons()) {
            Path p = ProgramFinder.find(python);
            if (p == null) continue;
            List<String> cmd = new ArrayList<>(List.of(p.toString(), LocalModels.hosts().resolve("setup.py").toString()));
            cmd.addAll(List.of(args));
            ProcessBuilder b = new ProcessBuilder(cmd);
            b.environment().put("PS_MODELS", LocalModels.modelsDir().toString());
            b.environment().put("PYTHONDONTWRITEBYTECODE", "1");
            if (Computer.WINDOWS) b.environment().put("PYTHONUTF8", "1");
            return b;
        }
        throw new IOException("Setting a model up needs Python 3: " + (Computer.WINDOWS ? "winget install Python.Python.3.12" : "xcode-select --install") + ".");
    }

    private static List<Object> about(String name) throws IOException {
        Process p = (name == null ? program("--json") : program(name, "--json")).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try { if (!p.waitFor(30, TimeUnit.SECONDS)) p.destroy(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        try { return Util.list(pixelstudios.util.Json.parse(out)); } catch (RuntimeException e) { throw new IOException("The app's setup program gave no list: " + out.strip()); }
    }
}
