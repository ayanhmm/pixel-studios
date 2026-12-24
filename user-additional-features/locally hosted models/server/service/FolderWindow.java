package pixelstudios.addons.localmodels.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import pixelstudios.util.Computer;
import pixelstudios.util.Util;

/** The computer's own "choose a folder" window: Finder's on a Mac, Windows' on a PC (2026-12-24). It waits while the window is open. */
final class FolderWindow {
    private FolderWindow() {}

    /** What came of it: the folder, or cancelled, or why it didn't open. */
    record Picked(Path folder, boolean cancelled, String problem) {}

    static boolean here() { return Computer.MAC || Computer.WINDOWS; }

    static Picked open(Path start) { return Computer.WINDOWS ? windows(start) : mac(start); }

    private static Picked mac(Path start) {
        String esc = start.toString().replace("\\", "\\\\").replace("\"", "\\\"");
        Util.Run r = Util.run("osascript", "-e", "activate",
                "-e", "POSIX path of (choose folder with prompt \"Choose the model's folder\" default location (POSIX file \"" + esc + "\"))");
        if (r.code() != 0) return new Picked(null, r.err().contains("-128") || r.err().toLowerCase(Locale.ROOT).contains("cancel"), r.err());
        return picked(r.out());
    }

    /** The starting folder goes in the environment, so its name is never read as a command. */
    private static final String WINDOWS = "[Console]::OutputEncoding = [Text.Encoding]::UTF8; Add-Type -AssemblyName System.Windows.Forms; "
            + "$top = New-Object System.Windows.Forms.Form -Property @{TopMost = $true}; "
            + "$w = New-Object System.Windows.Forms.FolderBrowserDialog; $w.Description = 'Choose the model''s folder'; $w.SelectedPath = $env:PS_START; "
            + "if ($w.ShowDialog($top) -eq 'OK') { [Console]::Write($w.SelectedPath) }";

    private static Picked windows(Path start) {
        ProcessBuilder b = new ProcessBuilder(List.of("powershell.exe", "-NoProfile", "-STA", "-Command", WINDOWS)).redirectError(ProcessBuilder.Redirect.DISCARD);
        b.environment().put("PS_START", start.toString());
        try {
            Process p = b.start();
            byte[] said = p.getInputStream().readAllBytes();
            int code = p.waitFor();
            if (code != 0) return new Picked(null, false, "PowerShell ended with " + code);
            return said.length == 0 ? new Picked(null, true, "") : picked(said);
        } catch (IOException e) {
            return new Picked(null, false, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Picked(null, true, "");
        }
    }

    private static Picked picked(byte[] said) { return new Picked(Path.of(new String(said, StandardCharsets.UTF_8).strip()).normalize(), false, ""); }
}
