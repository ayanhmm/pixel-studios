package pixelstudios.util;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Where programs are on this computer (2026-12-24): the usual places of a Mac and of Windows, and the PATH. */
public final class ProgramFinder {
    private ProgramFinder() {}

    private static final String MAC_CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";

    /**
     * Google Chrome, for the pages drawn out of sight: PIXEL_STUDIOS_CHROME, else its usual place. On Windows, Microsoft
     * Edge (always there, the same engine) stands in when Chrome isn't installed. A path that isn't there when none is.
     */
    public static Path chrome() {
        String own = System.getenv("PIXEL_STUDIOS_CHROME");
        if (own != null && !own.isBlank()) return Path.of(own);
        if (!Computer.WINDOWS) return Path.of(MAC_CHROME);
        List<Path> tries = new ArrayList<>();
        for (String program : List.of("Google/Chrome/Application/chrome.exe", "Microsoft/Edge/Application/msedge.exe"))
            for (String root : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
                String at = System.getenv(root);
                if (at != null && !at.isBlank()) tries.add(Path.of(at).resolve(program));
            }
        for (Path p : tries) if (Files.isRegularFile(p)) return p;
        return tries.isEmpty() ? Path.of("chrome.exe") : tries.get(0);
    }

    /** A program by its name: on a Mac Homebrew's and the system's folders first, then the PATH; null when it isn't there. */
    public static Path find(String name) {
        if (!Computer.WINDOWS) for (String dir : List.of("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin")) if (Files.isExecutable(Path.of(dir, name))) return Path.of(dir, name);
        String path = System.getenv("PATH");
        return path == null ? null : on(path.split(File.pathSeparator), Computer.WINDOWS ? List.of(name + ".exe") : List.of(name));
    }

    static Path on(String[] folders, List<String> names) {
        for (String dir : folders) {
            if (dir.isBlank()) continue;
            try { for (String n : names) if (Files.isRegularFile(Path.of(unquoted(dir), n)) && Files.isExecutable(Path.of(unquoted(dir), n))) return Path.of(unquoted(dir), n); }
            catch (InvalidPathException odd) { /* a PATH entry that isn't a folder's name */ }
        }
        return null;
    }

    private static String unquoted(String dir) { return dir.strip().replace("\"", ""); }

    /** What Python 3 is started with here, likeliest first ("python3" on a Mac; Windows installs "python" and "py"). */
    public static List<String> pythons() { return Computer.WINDOWS ? List.of("python", "py", "python3") : List.of("python3"); }

    /** The Python inside a virtual environment's folder: Scripts/python.exe on Windows, bin/python elsewhere. */
    public static Path venvPython(Path venv) {
        Path win = venv.resolve("Scripts").resolve("python.exe");
        return Computer.WINDOWS || Files.isRegularFile(win) ? win : venv.resolve("bin").resolve("python");
    }
}
