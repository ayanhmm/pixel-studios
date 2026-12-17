package pixelstudios.store;

import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Reading and writing the JSON files. */
public final class StoreFiles {
    // ------------------------------------------------------------ reading
    public static Map<String, Object> readJson(Path p) {
        try {
            if (!Files.isRegularFile(p)) return null;
            ReadCounter.count();
            Object v = Json.parse(Files.readString(p));
            return v instanceof Map ? Util.map(v) : null;
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    public static Map<String, Object> readJson(Path p, Map<String, Object> dflt) {
        Map<String, Object> m = readJson(p);
        return m == null ? dflt : m;
    }

    /** Saved versions oldest first: by their stamp (to the second), then by when their content was written (kept by the
     *  copy). Names alone put two versions of one second in a random order (their suffix is random). */
    static final java.util.Comparator<Path> VERSION_ORDER = java.util.Comparator
            .comparing((Path f) -> f.getFileName().toString().substring(0, Math.min(15, f.getFileName().toString().length())))
            .thenComparing(f -> { try { return Files.getLastModifiedTime(f).toInstant(); } catch (IOException e) { return java.time.Instant.EPOCH; } })
            .thenComparing(f -> f.getFileName().toString());

    /** The newest saved version of a file that reads as JSON, or null. */
    static Map<String, Object> latestVersion(Path p) {
        Path vdir = Store.ud().resolve("versions").resolve(Store.udRel(p));
        if (!Files.isDirectory(vdir)) return null;
        List<Path> all;
        try (Stream<Path> s = Files.list(vdir)) { all = new ArrayList<>(s.sorted(VERSION_ORDER).toList()); } catch (IOException e) { return null; }
        for (int i = all.size() - 1; i >= 0; i--) { Map<String, Object> m = readJson(all.get(i)); if (m != null) return m; }
        return null;
    }

    private static void keepVersion(Path p, String suffix) throws IOException {
        Path vdir = Store.ud().resolve("versions").resolve(Store.udRel(p));
        Files.createDirectories(vdir);
        Files.copy(p, vdir.resolve(LocalDateTime.now().format(Store.VERSION_NAME) + "-" + Util.hex(2) + suffix),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        List<Path> all;
        try (Stream<Path> s = Files.list(vdir)) { all = new ArrayList<>(s.sorted(VERSION_ORDER).toList()); }
        for (int i = 0; i < all.size() - Store.KEEP_VERSIONS; i++) Files.deleteIfExists(all.get(i));
    }

    /** Atomic write with a stamp; the previous version goes to user-data/versions/ (never for private files). */
    public static void writeJson(Path p, Map<String, Object> obj, boolean priv) {
        synchronized (Store.LOCK) {
            Map<String, Object> body = Util.clean(obj);
            StoreChanges.touch(p);
            if (StoreChanges.DEFER.get() && !priv) {   // wait for Save: keep a copy as it is now
                StoreChanges.Pending old = StoreChanges.PENDING.get(p);
                StoreChanges.PENDING.put(p, new StoreChanges.Pending(true, Json.parse(Json.write(body)), old == null ? System.currentTimeMillis() : old.since()));
                return;
            }
            StoreChanges.PENDING.remove(p);   // this write already holds everything the waiting copy had
            try {
                writeJsonNow(p, body, priv);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    static void writeJsonNow(Path p, Map<String, Object> body, boolean priv) throws IOException {
        String text = Json.write(body);
        String last = StoreChanges.LAST.get(p);
        boolean exists = Files.isRegularFile(p);
        if (last == null && exists) { Map<String, Object> old = readJson(p); if (old != null) last = Json.write(Util.clean(old)); }
        if (exists && text.equals(last)) return;   // nothing changed
        if (exists && !priv) keepVersion(p, ".json");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(Keys._V, (long) Store.FORMAT);
        out.put(Keys._AT, Util.stamp());
        out.putAll(body);
        atomicWrite(p, Json.pretty(out), priv);
        StoreChanges.LAST.put(p, text);
    }

    public static void writeJson(Path p, Map<String, Object> obj) { writeJson(p, obj, false); }

    /** Plain-text twin of writeJson: atomic, previous version kept in user-data/versions/. */
    public static void writeText(Path p, String text) {
        synchronized (Store.LOCK) {
            StoreChanges.touch(p);
            if (StoreChanges.DEFER.get()) {
                StoreChanges.Pending old = StoreChanges.PENDING.get(p);
                StoreChanges.PENDING.put(p, new StoreChanges.Pending(false, text, old == null ? System.currentTimeMillis() : old.since()));
                return;
            }
            StoreChanges.PENDING.remove(p);
            try {
                writeTextNow(p, text);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    static void writeTextNow(Path p, String text) throws IOException {
        boolean exists = Files.isRegularFile(p);
        String last = StoreChanges.LAST.get(p);
        if (last == null && exists) { ReadCounter.count(); last = Files.readString(p); }
        if (exists && text.equals(last)) return;
        if (exists) {
            String name = p.getFileName().toString();
            keepVersion(p, name.contains(".") ? name.substring(name.lastIndexOf('.')) : "");
        }
        atomicWrite(p, text, false);
        StoreChanges.LAST.put(p, text);
    }

    /** A whole file written at once (to a .tmp beside it, then moved over it), its folder made if needed. Not versioned. */
    public static void writeFileNow(Path p, String text) throws IOException { atomicWrite(p, text, false); }

    private static void atomicWrite(Path p, String text, boolean priv) throws IOException {
        Files.createDirectories(p.getParent());
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        java.util.Set<java.nio.file.OpenOption> how = java.util.Set.of(java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE);
        java.nio.file.attribute.FileAttribute<?>[] made = {};
        if (priv) {   // (review 2026-12-11) owner-only from the moment it exists, not only once it's written
            Files.deleteIfExists(tmp);   // a leftover from a crash would keep its own permissions
            how = java.util.Set.of(java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
            if (tmp.getFileSystem().supportedFileAttributeViews().contains("posix"))
                made = new java.nio.file.attribute.FileAttribute<?>[] { PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")) };
        }
        try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(tmp, how, made)) {
            ch.write(java.nio.ByteBuffer.wrap(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            ch.force(true);   // (code review 2026-12-02 #15) on the disk before it replaces the file
        }
        if (priv) Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
        try {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Forget what's waiting to be saved under this path (it's being deleted or moved away). */
    public static void forget(Path p) {
        synchronized (Store.LOCK) {   // nothing waiting may bring a deleted file back
            StoreChanges.PENDING.keySet().removeIf(k -> k.startsWith(p));
            StoreChanges.LAST.keySet().removeIf(k -> k.startsWith(p));
            StoreChanges.bump();
        }
    }

    public static void deleteTree(Path p) {
        forget(p);
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(Util::deleteQuietly);
        } catch (IOException ignored) { /* best effort */ }
    }
}
