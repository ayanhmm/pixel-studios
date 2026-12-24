package pixelstudios.util;

import java.nio.file.Path;
import java.util.List;

/** Opening things on the owner's own desktop (2026-12-24): a page in the browser, a folder, or a file shown in its folder. */
public final class Desktop {
    private Desktop() {}

    /** Opens an address in the usual browser. */
    public static void page(String url) { Util.run(pageCommand(url, Computer.WINDOWS), null); }

    /** Opens a folder in Finder or File Explorer. */
    public static void folder(Path folder) { Util.run(folderCommand(folder, Computer.WINDOWS), null); }

    /** Shows a file, picked, in Finder or File Explorer. */
    public static void show(Path file) { Util.run(showCommand(file, Computer.WINDOWS), null); }

    static List<String> pageCommand(String url, boolean windows) { return windows ? List.of("rundll32", "url.dll,FileProtocolHandler", url) : List.of("open", url); }

    static List<String> folderCommand(Path folder, boolean windows) { return List.of(windows ? "explorer.exe" : "open", folder.toString()); }

    static List<String> showCommand(Path file, boolean windows) { return windows ? List.of("explorer.exe", "/select,", file.toString()) : List.of("open", "-R", file.toString()); }
}
