package testsupport.helpers;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Running other programs: ffmpeg, curl, node, a second studio… */
public final class Programs {
    private Programs() {}

    /** How a program ended: its exit code and what it printed. */
    public record Out(int code, byte[] stdoutBytes, String stderr) {
        public String stdout() { return new String(stdoutBytes, StandardCharsets.UTF_8); }
        public String all() { return stdout() + stderr; }
    }

    /** A process ready to start, in the app folder, with the tests' environment. */
    public static ProcessBuilder builder(Object... cmd) {
        List<String> c = new ArrayList<>();
        for (Object o : cmd) {
            if (o instanceof List<?> l) l.forEach(x -> c.add(String.valueOf(x)));
            else c.add(String.valueOf(o));
        }
        if (TestEnvironment.WINDOWS) forWindows(c);
        ProcessBuilder b = new ProcessBuilder(c).directory(TestEnvironment.ROOT.toFile());
        b.environment().putAll(TestEnvironment.EXTRA);
        return b;
    }

    /** The same program on Windows: run.bat for run.sh, through its command prompt, and Python by the name it has there. */
    private static void forWindows(List<String> c) {
        String first = c.get(0);
        if (first.endsWith("run.sh")) {
            c.set(0, first.substring(0, first.length() - 6).replace('/', '\\') + "run.bat");
            c.addAll(0, List.of("cmd.exe", "/d", "/c", "call"));   // "call": else quotes round a path with spaces are taken off
        } else if (first.equals("python3")) c.set(0, "python");
    }

    /** Run to the end and keep what it printed. */
    public static Out run(Object... cmd) { return run(builder(cmd), 600); }

    public static Out run(ProcessBuilder b, int seconds) {
        try {
            Path out = Files.createTempFile("ps-run-", ".out"), err = Files.createTempFile("ps-run-", ".err");
            try {
                b.redirectOutput(out.toFile());
                if (!b.redirectErrorStream()) b.redirectError(err.toFile());
                Process p = b.start();
                p.getOutputStream().close();
                if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
                    kill(p);
                    throw new AssertionError("took more than " + seconds + " s: " + b.command());
                }
                return new Out(p.exitValue(), Files.readAllBytes(out), Files.readString(err, StandardCharsets.ISO_8859_1));
            } finally {
                drop(out);
                drop(err);
            }
        } catch (IOException e) {
            throw new AssertionError("could not run " + b.command() + ": " + e);
        } catch (InterruptedException e) {
            throw new AssertionError("interrupted: " + b.command());
        }
    }

    /** Delete an output file. On Windows one that a helper of Chrome's still has open can't go yet: tried for a second, then left for the system's temp clean-up. */
    private static void drop(Path f) throws IOException, InterruptedException {
        for (int k = 0; ; k++) {
            try {
                Files.deleteIfExists(f);
                return;
            } catch (IOException e) {
                if (!TestEnvironment.WINDOWS) throw e;
                if (k == 5) { f.toFile().deleteOnExit(); return; }
                Thread.sleep(200);
            }
        }
    }

    /** Run and require success. */
    public static Out must(Object... cmd) {
        Out o = run(cmd);
        if (o.code() != 0) throw new AssertionError("failed (" + o.code() + "): " + Arrays.toString(cmd) + "\n" + o.all());
        return o;
    }

    /** Start something that keeps running, its output going to a log file. */
    public static Process start(Path log, Map<String, String> env, Object... cmd) {
        ProcessBuilder b = builder(cmd);
        b.environment().putAll(env);
        b.redirectErrorStream(true);
        b.redirectOutput(log == null ? ProcessBuilder.Redirect.DISCARD : ProcessBuilder.Redirect.to(new File(log.toString())));
        try {
            return b.start();
        } catch (IOException e) {
            throw new AssertionError("could not start " + b.command() + ": " + e);
        }
    }

    /** Stop a process and everything it started, politely first. */
    public static void kill(Process p) {
        if (p == null) return;
        List<ProcessHandle> all = new ArrayList<>(p.descendants().toList());
        p.destroy();
        all.forEach(ProcessHandle::destroy);
        try {
            if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            p.destroyForcibly();
        }
        all.forEach(h -> { if (h.isAlive()) h.destroyForcibly(); });
    }

    /** A port nothing listens on now (the system picks it), for a second studio a test starts beside its own. */
    public static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new AssertionError("no free port: " + e);
        }
    }

    public static boolean listening(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
