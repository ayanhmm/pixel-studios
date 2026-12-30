package addontests.localmodels.unit;

import pixelstudios.addons.localmodels.service.LocalModels;
import pixelstudios.addons.localmodels.service.ModelRunner;
import testsupport.helpers.TestEnvironment;

import static testsupport.helpers.Check.eq;

/** Unit tests: a local model's start command gets its folder from $PS_FOLDER, quoted to fit where {folder} stands; and a
 *  saved command that names a host by its old place in the app is pointed at the new one (which has spaces). */
public final class ModelRunnerTest {
    private ModelRunnerTest() {}

    public static void run() {
        eq(ModelRunner.withFolderShell("python3 serve.py --port 9000"), "python3 serve.py --port 9000");
        eq(ModelRunner.withFolderShell("cd {folder} && ./run"), "cd \"${PS_FOLDER}\" && ./run");
        eq(ModelRunner.withFolderShell("\"{folder}/venv/bin/python\" serve.py"), "\"${PS_FOLDER}/venv/bin/python\" serve.py");
        eq(ModelRunner.withFolderShell("cd '{folder}'"), "cd ''\"${PS_FOLDER}\"''");
        // (2026-12-30) {hosts}: a program that runs from the app
        eq(ModelRunner.withFolderShell("{folder}/.venv/bin/python {hosts}/x/serve.py"), "\"${PS_FOLDER}\"/.venv/bin/python \"${PS_HOSTS}\"/x/serve.py");
        eq(ModelRunner.withFolderWindows("python \"{hosts}\\x\\serve.py\""), "python \"%PS_HOSTS%\\x\\serve.py\"");
        // (2026-12-24) Windows' command prompt: %PS_FOLDER%, in double quotes
        eq(ModelRunner.withFolderWindows("cd {folder} && run"), "cd \"%PS_FOLDER%\" && run");
        eq(ModelRunner.withFolderWindows("\"{folder}\\.venv\\Scripts\\python.exe\" serve.py"), "\"%PS_FOLDER%\\.venv\\Scripts\\python.exe\" serve.py");
        moves();
        if (TestEnvironment.WINDOWS) windows(); else shells();
    }

    /** The command prompt itself gets the command and the folder whole. */
    private static void windows() {
        for (String folder : new String[]{"C:\\My Models", "C:\\a & b\\it's (x86)"}) {
            eq(shell("echo {folder}", folder).strip(), "\"" + folder + "\"");
            eq(shell("\"%ComSpec%\" /c echo \"{folder}\\x\"", folder).strip(), "\"" + folder + "\\x\"");
        }
    }

    private static void shells() {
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
        eq(shell("printf %s " + LocalModels.moved("src/main/python/model-hosts/x", OLD, NEW), "/f"), NEW + "x");
    }

    private static final String OLD = "src/main/python/model-hosts/", NEW = "user-additional-features/locally hosted models/user-accessible-models/";

    private static void moves() {
        // (2026-12-13) the hosts moved from src/main/python/model-hosts/ to the add-on's user-accessible-models/
        String from = OLD, to = NEW;
        eq(LocalModels.moved("python3 serve.py --port {port}", from, to), "python3 serve.py --port {port}");
        eq(LocalModels.moved("sh src/main/python/model-hosts/x/start.sh --port 9", from, to), "sh \"" + to + "x/start.sh\" --port 9");
        eq(LocalModels.moved("cd src/main/python/model-hosts/x&&./run", from, to), "cd \"" + to + "x\"&&./run");
        eq(LocalModels.moved("sh \"src/main/python/model-hosts/x/start.sh\"", from, to), "sh \"" + to + "x/start.sh\"");
        eq(LocalModels.moved("sh 'src/main/python/model-hosts/x/a b.sh'", from, to), "sh '" + to + "x/a b.sh'");
        eq(LocalModels.moved("cd $HOME/src/main/python/model-hosts/x", from, to), "cd $HOME/" + to + "x");   // can't be quoted safely: as it was, but pointed there
        eq(LocalModels.moved("cd ~/app/src/main/python/model-hosts/x; ./run", from, to), "cd ~/\"app/" + to + "x\"; ./run");
    }

    /** Runs the start command the way ensure() does: placeholder replaced, folder in the environment. */
    private static String shell(String cmd, String folder) {
        try {
            ProcessBuilder pb = new ProcessBuilder(ModelRunner.shell(ModelRunner.withFolder(cmd), TestEnvironment.WINDOWS)).redirectErrorStream(true);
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
