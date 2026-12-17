package pixelstudios.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the built-in logger (2026-12-17). The terminal shows the message alone, as before; the file adds the
 *  time and level; the level words; a folder that can't be written leaves the terminal working. */
public final class LogTest {
    private LogTest() {}

    public static void run() throws IOException {
        eq(Log.level("debug", Level.INFO), Level.FINE);
        eq(Log.level(" Warn ", Level.INFO), Level.WARNING);
        eq(Log.level("error", Level.INFO), Level.SEVERE);
        eq(Log.level("loud", Level.INFO), Level.INFO, "an unknown word changes nothing");
        eq(Log.level(null, Level.WARNING), Level.WARNING);

        PrintStream out = System.out, err = System.err;
        ByteArrayOutputStream o = new ByteArrayOutputStream(), e = new ByteArrayOutputStream();
        Level before = Log.level();
        Path dir = Files.createTempDirectory("ps-log");
        try {
            System.setOut(new PrintStream(o, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(e, true, StandardCharsets.UTF_8));
            Log.toFolder(dir.resolve("logs"));
            Log.info("note one");
            Log.warn("problem two", new IllegalStateException("cause three"));
            Log.debug("detail four");   // info is the level: not written
            eq(o.toString(StandardCharsets.UTF_8).strip(), "note one", "the terminal shows the message alone, notes on standard output");
            String errText = e.toString(StandardCharsets.UTF_8);
            check(errText.startsWith("problem two"), "problems on the error output", errText);
            check(errText.contains("IllegalStateException: cause three"), "with their cause", errText);
            Log.terminalOnly();
            String file = Files.readString(dir.resolve("logs").resolve(Log.FILE), StandardCharsets.UTF_8);
            check(file.matches("(?s)\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3} INFO  note one\\R.*"), "the file stamps each line", file);
            check(file.contains("WARN  problem two") && file.contains("cause three"), file);
            check(!file.contains("detail four"), "debug lines only at level debug");
            if (!System.getProperty("os.name").startsWith("Windows"))
                eq(java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.resolve("logs"))), "rwx------", "only the owner reads the log");
            if (System.getenv(Log.LEVEL_ENV) == null) {
                Log.level("debug");
                check(Log.debugOn(), "level debug writes debug lines");
                Log.level("nonsense");
                check(Log.debugOn(), "an unknown word keeps the level");
            }
            Path notAFolder = Files.writeString(dir.resolve("plain-file"), "x");
            Log.toFolder(notAFolder.resolve("logs"));   // can't be made: a warning, and the terminal goes on
            check(e.toString(StandardCharsets.UTF_8).contains("The log can't be written to"), "a folder that can't be written is said");
        } finally {
            Log.terminalOnly();
            if (System.getenv(Log.LEVEL_ENV) == null) Log.level(before == Level.FINE ? "debug" : before == Level.WARNING ? "warn" : before == Level.SEVERE ? "error" : "info");
            System.setOut(out);
            System.setErr(err);
        }
    }
}
