package pixelstudios.addons.explainerblocks.manim.service;

import pixelstudios.util.Computer;
import pixelstudios.util.ProgramFinder;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Making a Manim clip (2026-12-13, the owner; its routes are web/ManimRoutes): a short maths or diagram clip made by Manim Community Edition on
 * this Mac from one of the recipes in host/pixel_manim.py and its numbers, then kept in Catalog → Videos (tagged manim)
 * for the block to play. Manim and its Python are the owner's, set up once by the guide's steps in
 * user-data/explainer-blocks/manim/.venv (and BasicTeX for equations); the studio installs and downloads nothing.
 * One clip at a time, each stopped after {@link #MOST_SECONDS}.
 */
public final class ManimClips {
    public static final String ID = "explainer-manim-clips";
    public static final long MOST_SECONDS = 300, STATUS_SECONDS = 180;
    static final ReentrantLock MAKING = new ReentrantLock();
    static volatile Map<String, Object> status;
    static volatile long statusAt;

    private ManimClips() {}

    /** user-data/explainer-blocks/manim/ (its .venv, made by the guide's steps). */
    public static Path home() { return Config.ud().resolve("explainer-blocks").resolve("manim"); }
    public static Path python() {
        return ProgramFinder.venvPython(home().resolve(".venv"));
    }
    public static Path host() { return AddOns.folder(ID).resolve("host").resolve("pixel_manim.py"); }

    /** {ready, latex, version?, why?}: whether a clip can be made here (looked at again after a minute). */
    public static Map<String, Object> status(boolean again) {
        if (!again && status != null && System.currentTimeMillis() - statusAt < 60_000) return status;
        Map<String, Object> s;
        if (!Files.isRegularFile(python()))
            s = Util.obj("ready", false, "latex", false, "why", "Manim isn't set up on " + Computer.THIS + " yet: the guide's Manim clips steps make user-data/explainer-blocks/manim/.venv.");
        else {
            // (2026-12-18) Manim's first start on a Mac builds its caches and can take minutes: wait up to 3 (it was 1, and then
            // every clip was refused as "didn't answer"); a slow start is said as one
            Out o = run(List.of(python().toString(), "-X", "utf8", "-I", host().toString(), "--status"), STATUS_SECONDS);
            Map<String, Object> a = o.json();
            if (a == null && o.timedOut) s = Util.obj("ready", false, "latex", false, "why", "Manim took more than " + STATUS_SECONDS / 60 + " minutes to start (its first start builds its caches): try again in a minute.");
            else if (a == null) s = Util.obj("ready", false, "latex", false, "why", "Manim's Python didn't answer" + (o.err.isBlank() ? "." : ": " + Util.head(lastLines(o.err, 3), 300)));
            else if (!Boolean.TRUE.equals(a.get("manim"))) s = Util.obj("ready", false, "latex", Boolean.TRUE.equals(a.get("latex")), "why", Util.str(a, "why").isBlank() ? "Manim isn't installed in user-data/explainer-blocks/manim/.venv: see the guide's Manim clips steps."
                    : "Manim couldn't start in user-data/explainer-blocks/manim/.venv (" + Util.head(Util.str(a, "why"), 200) + "): see the guide's Manim clips steps.");   // (2026-12-18) what Python said, e.g. a missing Cairo or Pango
            else s = Util.obj("ready", true, "latex", Boolean.TRUE.equals(a.get("latex")), "version", Util.str(a, "version"));
        }
        status = s; statusAt = System.currentTimeMillis();
        return s;
    }

    public static Response render(Map<String, Object> body) throws IOException {
        Map<String, Object> spec = Util.obj("recipe", Util.str(body, "recipe"), "params", Util.map(body.get("params")), "shape", body.get("shape") == null ? "wide" : Util.str(body, "shape"));
        if (Json.write(spec).length() > 4000) return Response.err(400, "That clip's recipe is too long.");
        Map<String, Object> st = status(true);
        if (!Boolean.TRUE.equals(st.get("ready"))) return Response.err(409, Util.str(st, "why"));
        if (!MAKING.tryLock()) return Response.err(409, "A Manim clip is being made already: try again once it's done.");
        Path work = null;
        try {
            work = Files.createTempDirectory("pixel-manim-");
            Path specFile = work.resolve("spec.json");
            Files.writeString(specFile, Json.write(spec), StandardCharsets.UTF_8);
            Out o = run(List.of(python().toString(), "-X", "utf8", "-I", host().toString(), specFile.toString(), work.resolve("out").toString()), MOST_SECONDS);
            Map<String, Object> a = o.json();
            if (o.timedOut) return Response.err(504, "Manim took more than " + MOST_SECONDS / 60 + " minutes, so it was stopped: try fewer lines or shapes.");
            if (a != null && a.get("error") != null) return Response.err(400, Util.str(a, "error"));
            Path made = a == null ? null : Path.of(Util.str(a, "file")).toAbsolutePath().normalize();
            if (made == null || !made.startsWith(work.toAbsolutePath().normalize()) || !Files.isRegularFile(made))
                return Response.err(502, "Manim didn't make the clip" + (o.err.isBlank() ? "." : ": " + Util.head(lastLines(o.err, 3), 400)));
            String name = name(spec);
            Map<String, Object> v = Videos.convert(made, name, "720", 0, 0);
            synchronized (Store.LOCK) { return Response.ok(Videos.out(Videos.add(name, v, "manim", new ArrayList<>(List.of("manim", "explainer"))))); }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } finally {
            MAKING.unlock();
            if (work != null) StoreFiles.deleteTree(work);
        }
    }

    /** The clip's name in Catalog → Videos: what it shows, shortly. */
    static String name(Map<String, Object> spec) {
        Map<String, Object> p = Util.map(spec.get("params"));
        String what = switch (Util.str(spec, "recipe")) {
            case "equation" -> "Equation " + Util.list(p.get("lines")).stream().findFirst().map(String::valueOf).orElse("");
            case "graph" -> "Graph y = " + Util.str(p, "expression");
            case "shapes" -> "Shapes " + String.join(" → ", Util.list(p.get("shapes")).stream().map(String::valueOf).toList());
            default -> "Number line " + Util.str(p, "min") + " to " + Util.str(p, "max");
        };
        what = "Manim: " + what.strip();
        return what.length() > 70 ? Util.head(what, 70).strip() + "…" : what;
    }

    record Out(int code, String out, String err, boolean timedOut) {
        Map<String, Object> json() {
            String last = out.strip().lines().reduce((a, b) -> b).orElse("");
            try { return last.startsWith("{") ? Json.parseObject(last) : null; } catch (RuntimeException e) { return null; }
        }
    }

    /** Runs Manim's Python with a time limit (LaTeX's folder on a Mac added to its PATH). */
    static Out run(List<String> cmd, long seconds) {
        Path errFile = null, outFile = null;
        try {
            errFile = Files.createTempFile("pixel-manim-", ".err");
            outFile = Files.createTempFile("pixel-manim-", ".out");
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(errFile.toFile()).redirectOutput(outFile.toFile()).directory(home().toFile());
            String path = System.getenv().getOrDefault("PATH", "");
            if (!Computer.WINDOWS) for (String extra : List.of("/Library/TeX/texbin", "/opt/homebrew/bin", "/usr/local/bin")) if (Files.isDirectory(Path.of(extra)) && !(":" + path + ":").contains(":" + extra + ":")) path = path + ":" + extra;
            pb.environment().put("PATH", path);
            pb.environment().put("PYTHONNOUSERSITE", "1");
            Process p = pb.start();
            boolean done = p.waitFor(seconds, TimeUnit.SECONDS);
            if (!done) { p.descendants().forEach(ProcessHandle::destroyForcibly); p.destroyForcibly(); p.waitFor(5, TimeUnit.SECONDS); }
            return new Out(done ? p.exitValue() : -1, Files.readString(outFile, StandardCharsets.UTF_8), Files.readString(errFile, StandardCharsets.UTF_8), !done);
        } catch (IOException e) {
            return new Out(-1, "", e.getMessage() == null ? "it couldn't start" : e.getMessage(), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Out(-1, "", "stopped", false);
        } finally {
            if (errFile != null) Util.deleteQuietly(errFile);
            if (outFile != null) Util.deleteQuietly(outFile);
        }
    }

    static String lastLines(String s, int n) {
        List<String> l = s.strip().lines().filter(x -> !x.isBlank()).toList();
        return String.join(" ", l.subList(Math.max(0, l.size() - n), l.size()));
    }
}
