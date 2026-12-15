package testsupport.helpers;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Temporary folders (owner, 2026-12-09: the disk filled up with old test folders). */
public final class TempDirs {
    private TempDirs() {}

    private static final List<Path> MINE = new ArrayList<>();
    private static final List<String> SWEPT = List.of("pixelstudios-test-", "pixelstudios-chrome-", "ps-bk-", "ps-heard-", "ps-vm3-", "ps-vs8-", "ps-vs-");

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(TempDirs::removeMine));   // even after Ctrl+C
    }

    /** A new folder, removed when the run ends. */
    public static synchronized Path make(String prefix) {
        try {
            Path d = Files.createTempDirectory(prefix).toRealPath();
            MINE.add(d);
            return d;
        } catch (IOException e) {
            throw new AssertionError("no temporary folder: " + e);
        }
    }

    public static synchronized void removeMine() {
        MINE.forEach(TempDirs::remove);
        MINE.clear();
    }

    /** Delete a folder and everything in it (links are not followed). */
    public static void remove(Path dir) {
        if (!Files.exists(dir)) return;
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    f.toFile().delete();
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path f, IOException e) { return FileVisitResult.CONTINUE; }
                @Override public FileVisitResult postVisitDirectory(Path d, IOException e) {
                    d.toFile().delete();
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
            // what is left is swept by a later run
        }
    }

    /**
     * Earlier runs' leftovers: test folders older than a day go, and of those kept after a failure (or --keep) only the
     * 3 newest stay; helper folders (Chrome profiles, ps-…) live only during a run, so they go after an hour. Nothing
     * touched in the last hour is removed (another run may be using it).
     */
    public static void sweepOld() {
        Path root = Path.of(System.getProperty("java.io.tmpdir"));
        long now = System.currentTimeMillis();
        List<Path> found;
        try (Stream<Path> s = Files.list(root)) {
            found = s.filter(p -> Files.isDirectory(p) && SWEPT.stream().anyMatch(x -> p.getFileName().toString().startsWith(x))).toList();
        } catch (IOException e) {
            return;
        }
        List<Path> kept = found.stream().filter(p -> {
            String n = p.getFileName().toString();
            return n.startsWith("pixelstudios-test-") && !n.startsWith("pixelstudios-test-classes-");
        }).sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed()).toList();
        List<String> gone = new ArrayList<>();
        for (Path p : found) {
            long age = (now - p.toFile().lastModified()) / 1000;
            boolean helper = !p.getFileName().toString().startsWith("pixelstudios-test-");
            if (age > 86400 || (age > 3600 && (helper || (kept.contains(p) && kept.indexOf(p) >= 3)))) {
                remove(p);
                gone.add(p.getFileName().toString());
            }
        }
        if (!gone.isEmpty())
            System.out.println("Removed " + gone.size() + " old test folder" + (gone.size() == 1 ? "" : "s") + " from " + root + ": " + String.join(", ", gone.stream().sorted().toList()));
    }
}
