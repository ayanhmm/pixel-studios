package pixelstudios.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import testsupport.helpers.FileModes;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: what differs between a Mac and Windows ({@link Computer}, {@link Desktop}, {@link ProgramFinder}, {@link PrivateFile}). */
public final class ComputerTest {
    private ComputerTest() {}

    public static void run() throws Exception {
        eq(Computer.kind(null, "Mac OS X"), "mac");
        eq(Computer.kind("", "Windows 11"), "windows");
        eq(Computer.kind(null, "Linux"), "linux");
        eq(Computer.kind("windows", "Mac OS X"), "windows");
        words();
        eq(Desktop.pageCommand("http://a/b?c=1&d=2", true), List.of("rundll32", "url.dll,FileProtocolHandler", "http://a/b?c=1&d=2"));
        eq(Desktop.pageCommand("http://a/", false), List.of("open", "http://a/"));
        Path f = Path.of("My Videos", "a b.mp4");
        eq(Desktop.showCommand(f, true), List.of("explorer.exe", "/select,", f.toString()));
        eq(Desktop.showCommand(f, false), List.of("open", "-R", f.toString()));
        eq(Desktop.folderCommand(f, true), List.of("explorer.exe", f.toString()));
        Path dir = Files.createTempDirectory("computer-test-");
        Path program = Files.writeString(dir.resolve("tool.exe"), "x");
        check(program.toFile().setExecutable(true), "made it a program");
        eq(ProgramFinder.on(new String[] {"", dir.resolve("none").toString(), "\"" + dir + "\""}, List.of("tool.exe")), program);
        eq(ProgramFinder.on(new String[] {dir.toString()}, List.of("other.exe")), null);
        Path secret = dir.resolve("secret.json");
        PrivateFile.create(secret);
        check(FileModes.ownerOnly(secret), "a private file is the owner's alone from the start");
        Files.writeString(secret, "{}");
        Path place = Files.writeString(dir.resolve("place.json"), "old");
        PrivateFile.replace(secret, place);
        check(Files.readString(place).equals("{}") && !Files.exists(secret) && FileModes.ownerOnly(place), "it took the old file's place and stayed private");
        for (Path p : List.of(program, place, dir)) Files.deleteIfExists(p);
    }

    private static void words() {
        eq(Computer.forWindows("Made on this Mac. This Mac's fonts, your Mac, your own Mac"), "Made on this PC. This PC's fonts, your PC, your own PC");
        eq(Computer.forWindows("(shown in Finder)"), "(shown in File Explorer)");
        eq(Computer.forWindows("MacBook, macOS and a Mac"), "MacBook, macOS and a Mac");   // names of things stay
        eq(Computer.forWindows("Save (\u2318S) \u00b7 \u21e7\u2318Z redo \u00b7 \u2318\u21e7E"), "Save (Ctrl+S) \u00b7 Ctrl+Shift+Z redo \u00b7 Ctrl+Shift+E");
        eq(Computer.forWindows("{ mod: \"\u2318\", alt: \"\u2325\", shift: \"\u21e7\" }"), "{ mod: \"Ctrl+\", alt: \"Alt+\", shift: \"Shift+\" }");
        eq(Computer.forWindows("On Windows, \u2318 is Ctrl"), "On Windows, Ctrl is Ctrl");
    }
}
