package pixelstudios.ai;

import static testsupport.helpers.Check.eq;

/** Unit tests: a local model's start command gets its folder as one quoted shell word. */
public final class ModelRunnerTest {
    private ModelRunnerTest() {}

    public static void run() {
        eq(ModelRunner.withFolder("python3 serve.py --port 9000", "/a b"), "python3 serve.py --port 9000");
        eq(ModelRunner.withFolder("cd {folder} && ./run", "/Users/me/My Models"), "cd '/Users/me/My Models' && ./run");
        eq(ModelRunner.withFolder("cd \"{folder}\" && ./run", "/m/x"), "cd '/m/x' && ./run");
        eq(ModelRunner.withFolder("cd '{folder}'", "/m/x"), "cd '/m/x'");
        eq(ModelRunner.withFolder("ls {folder}", "/m/it's $(rm -rf ~)"), "ls '/m/it'\\''s $(rm -rf ~)'");
        // the shell gets the folder back exactly, and runs nothing in it
        String odd = "/m/a b/it's \"$HOME\" `id` $(echo hi);x";
        eq(shell(ModelRunner.withFolder("printf %s {folder}", odd)), odd);
        eq(shell(ModelRunner.withFolder("printf %s \"{folder}\"", odd)), odd);
    }

    private static String shell(String cmd) {
        try {
            Process p = new ProcessBuilder("/bin/sh", "-c", cmd).redirectErrorStream(true).start();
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
