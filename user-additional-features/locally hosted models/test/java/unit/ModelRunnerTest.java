package addontests.localmodels.unit;

import pixelstudios.addons.localmodels.service.LocalModels;
import pixelstudios.addons.localmodels.service.ModelRunner;

import static testsupport.helpers.Check.eq;

/** Unit tests: a local model's start command gets its folder from $PS_FOLDER, quoted to fit where {folder} stands; and a
 *  saved command that names a host by its old place in the app is pointed at the new one (which has spaces). */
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
        // (2026-12-13) the hosts moved from src/main/python/model-hosts/ to the add-on's user-accessible-models/
        String from = "src/main/python/model-hosts/", to = "user-additional-features/locally hosted models/user-accessible-models/";
        eq(LocalModels.moved("python3 serve.py --port {port}", from, to), "python3 serve.py --port {port}");
        eq(LocalModels.moved("sh src/main/python/model-hosts/x/start.sh --port 9", from, to), "sh \"" + to + "x/start.sh\" --port 9");
        eq(LocalModels.moved("cd src/main/python/model-hosts/x&&./run", from, to), "cd \"" + to + "x\"&&./run");
        eq(LocalModels.moved("sh \"src/main/python/model-hosts/x/start.sh\"", from, to), "sh \"" + to + "x/start.sh\"");
        eq(LocalModels.moved("sh 'src/main/python/model-hosts/x/a b.sh'", from, to), "sh '" + to + "x/a b.sh'");
        eq(LocalModels.moved("cd $HOME/src/main/python/model-hosts/x", from, to), "cd $HOME/" + to + "x");   // can't be quoted safely: as it was, but pointed there
        eq(LocalModels.moved("cd ~/app/src/main/python/model-hosts/x; ./run", from, to), "cd ~/\"app/" + to + "x\"; ./run");
        eq(shell("printf %s " + LocalModels.moved("src/main/python/model-hosts/x", from, to), "/f"), to + "x");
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
