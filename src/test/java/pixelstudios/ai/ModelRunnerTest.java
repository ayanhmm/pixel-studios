package pixelstudios.ai;

import static testsupport.helpers.Check.eq;

/** Unit tests: a local model's start command gets its folder from $PS_FOLDER, quoted to fit where {folder} stands. */
public final class ModelRunnerTest {
    private ModelRunnerTest() {}

    public static void run() {
        eq(ModelRunner.withFolder("python3 serve.py --port 9000"), "python3 serve.py --port 9000");
        eq(ModelRunner.withFolder("cd {folder} && ./run"), "cd \"${PS_FOLDER}\" && ./run");
        eq(ModelRunner.withFolder("\"{folder}/venv/bin/python\" serve.py"), "\"${PS_FOLDER}/venv/bin/python\" serve.py");
        eq(ModelRunner.withFolder("cd '{folder}'"), "cd ''\"${PS_FOLDER}\"''");
        // the shell gets the folder back exactly, wherever the placeholder stands, and runs nothing in it
        for (String folder : new String[]{"/m/My Models", "/m/a b/it's \"$HOME\" `id` $(echo hi);x"}) {
            eq(shell("printf %s {folder}", folder), folder);
            eq(shell("printf %s \"{folder}\"", folder), folder);
            eq(shell("printf %s '{folder}'", folder), folder);
            eq(shell("printf %s \"{folder}/venv/bin/python\"", folder), folder + "/venv/bin/python");
            eq(shell("printf %s '{folder}/x'", folder), folder + "/x");
            eq(shell("printf %s {folder}/x", folder), folder + "/x");
            eq(shell("printf '%s|' \"{port} {folder}\" '$PS_FOLDER'", folder), "{port} " + folder + "|$PS_FOLDER|");
        }
    }

    /** Runs the start command the way ensure() does: placeholder replaced, folder in the environment. */
    private static String shell(String cmd, String folder) {
        try {
            ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", ModelRunner.withFolder(cmd)).redirectErrorStream(true);
            pb.environment().put(ModelRunner.FOLDER_ENV, folder);
            Process p = pb.start();
            String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            p.waitFor();
            return out;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
