package pixelstudios.store.backup;

import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Backups: projects (with their videos, pictures and, if wanted, the extras and the sign-ins) as one zip in
 * user-data/work/exports/, and bringing such a zip back without ever replacing what is already here.
 *
 * <pre>
 *   backup.json        the manifest: what is inside and which project / video / extra each file belongs to
 *   projects/…, reels/…, downloads/…, images/…, watermarks/…, sites/…   the files at their own paths in user-data/
 *   connections.enc    only when asked: accounts

/** Looking at a backup before importing it. */
public final class BackupInspect {
    // ------------------------------------------------------------ inspect: the zip arrives, nothing changes yet
    public static Response inspect(Path upload) throws IOException {
        if (upload == null) return Response.err(400, "Send the backup file's bytes.");
        Files.createDirectories(Backup.incomingDir());
        String token = Util.hex(8);
        Path kept = Backup.incomingDir().resolve(token + ".zip");
        Files.move(upload, kept, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> man;
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            man = manifest(zip);
            if (man == null) throw new IOException("no manifest");
            List<Object> projects = new ArrayList<>();
            Map<String, Object> names = Util.map(man.get(Keys.NAMES));
            synchronized (Store.LOCK) {   // (2026-12-02) inspect runs outside the lock; only this reads the studio
                Map<String, Object> vp = Util.map(man.get(Keys.VIDEO_PROJECTS));
                for (Object id : Util.list(man.get(Keys.PROJECTS))) {
                    String pid = String.valueOf(id);
                    long nv = 0, fresh = 0;   // (2026-12-09) its videos in the file, and those not here: a project already here takes only those
                    for (Object v : Util.list(man.get(Keys.VIDEOS))) if (pid.equals(Util.str(vp, String.valueOf(v)))) { nv++; if (!Store.REELS.containsKey(String.valueOf(v))) fresh++; }
                    projects.add(Util.obj(Keys.ID, pid, Keys.NAME, Util.str(names, pid), Keys.EXISTS, Store.PROJECTS.containsKey(pid), Keys.VIDEOS, nv, Keys.NEW_VIDEOS, fresh));
                }
            }
            return Response.ok(Util.obj(Keys.TOKEN, token, Keys.MADE, Util.str(man, Keys.MADE), Keys.SCOPE, Util.truthy(man, Keys.SCOPE) ? Util.str(man, Keys.SCOPE) : "projects", Keys.PROJECTS, projects, Keys.VIDEOS, (long) Util.list(man.get(Keys.VIDEOS)).size(),
                    Keys.MEDIA, Util.truthy(man, Keys.MEDIA), Keys.EXTRAS, Util.truthy(man, Keys.EXTRAS), Keys.CONNECTIONS, Util.truthy(man, Keys.CONNECTIONS),
                    Keys.CONNECTIONS_COUNT, Util.truthy(man, Keys.CONNECTIONS) ? Util.map(man.get(Keys.CONNECTIONS_COUNT)) : Util.obj()));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(kept);
            return Response.err(400, "That isn't a Pixel Studios backup (a .zip made by Back up).");
        }
    }

    static Map<String, Object> manifest(ZipFile zip) throws IOException {
        ZipEntry e = zip.getEntry("backup.json");
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            Object v = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, Object> m = Util.map(v);
            return "Pixel Studios".equals(m.get(Keys.APP)) && Util.num(m, Keys._V) == 1 ? m : null;
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }

    /** Waiting backups are kept for an hour. */
    public static void cleanIncoming() {
        long old = System.currentTimeMillis() - 3600_000L;
        try (Stream<Path> s = Files.list(Backup.incomingDir())) {
            for (Path f : s.toList()) if (Files.getLastModifiedTime(f).toMillis() < old) Files.deleteIfExists(f);
        } catch (IOException ignored) { /* none waiting */ }
    }
}
