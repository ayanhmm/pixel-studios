package pixelstudios.voices;

import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

/**
 * Each spoken line of a scene, kept as soon as the model has made it (2027-01-01, the owner: "Keep each finished line as
 * soon as it is made. Reuse a kept line only while everything sent for it is the same. A changed line is made again alone.
 * Clear out kept lines nobody needs."). A line is kept under the scene, named by what was sent for it (the model and the
 * whole request), so a line whose words, voice or anything else sent changed is a new name and is made again. After the
 * scene's voice is saved, the lines it didn't use are cleared; a scene or video that is gone has its lines cleared at start.
 * The lines are read again only by work from the voice line (Make all voices), so a scene's own Make voice still asks anew.
 */
public final class VoicePieces {
    private VoicePieces() {}

    static Path dir() { return pixelstudios.store.dao.UserData.workFolder("voice-pieces"); }
    static Path scene(String rid, String cid) { return dir().resolve((rid + "--" + cid).replaceAll("[^A-Za-z0-9._-]", "_")); }

    /** The name of a line: what was sent for it, with the model. */
    static String key(String model, byte[] request) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(model.getBytes(StandardCharsets.UTF_8));
            d.update((byte) 0);
            d.update(request);
            return HexFormat.of().formatHex(d.digest()).substring(0, 32);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** A kept line, or null. */
    static byte[] get(String rid, String cid, String key) { return get(rid, cid, key, 0); }

    /** The same, only when kept at or after since (ms; a Needs remake asks for new takes, and keeps those it has made). */
    static byte[] get(String rid, String cid, String key, long since) {
        Path f = scene(rid, cid).resolve(key + ".audio");
        try {
            if (!Files.isRegularFile(f) || (since > 0 && Files.getLastModifiedTime(f).toMillis() < since)) return null;
            return Files.readAllBytes(f);
        } catch (IOException e) { return null; }
    }

    /** Keeps a line the model just made (never fails the voice: a line not kept is made again later). */
    static void put(String rid, String cid, String key, byte[] sound) {
        try {
            Path d = scene(rid, cid);
            Files.createDirectories(d);
            Path tmp = d.resolve(key + ".part");
            Files.write(tmp, sound);
            Files.move(tmp, d.resolve(key + ".audio"), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { /* made again next time */ }
    }

    /** After the scene's voice was saved: only the lines it used stay. */
    static void keepOnly(String rid, String cid, Set<String> used) {
        Path d = scene(rid, cid);
        if (!Files.isDirectory(d)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) {
            for (Path f : ds) if (!used.contains(f.getFileName().toString().replaceFirst("\\.(audio|part)$", ""))) Util.deleteQuietly(f);
        } catch (IOException ignored) { /* next time */ }
        if (used.isEmpty()) Util.deleteQuietly(d);
    }

    /** At start: the kept lines of scenes and videos that are gone. Under the lock. */
    public static void sweep() {
        Path d = dir();
        if (!Files.isDirectory(d)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) {
            for (Path s : ds) {
                String[] ids = s.getFileName().toString().split("--", 2);
                if (ids.length == 2 && Store.sceneNow(ids[0], ids[1]) != null) continue;
                try (var w = Files.walk(s)) { w.sorted(java.util.Comparator.reverseOrder()).forEach(Util::deleteQuietly); }
            }
        } catch (IOException ignored) { /* next start */ }
    }
}
