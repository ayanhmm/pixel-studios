package pixelstudios.store.backup;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.U;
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
final class BackupInspect {
    // ------------------------------------------------------------ inspect: the zip arrives, nothing changes yet
    static Resp inspect(Req q) throws IOException {
        if (q.upload() == null) return Resp.err(400, "Send the backup file's bytes.");
        Files.createDirectories(Backup.incomingDir());
        String token = U.hex(8);
        Path kept = Backup.incomingDir().resolve(token + ".zip");
        Files.move(q.upload(), kept, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> man;
        try (ZipFile zip = new ZipFile(kept.toFile())) {
            man = manifest(zip);
            if (man == null) throw new IOException("no manifest");
            List<Object> projects = new ArrayList<>();
            Map<String, Object> names = U.map(man.get("names"));
            synchronized (Store.LOCK) {   // (2026-12-02) inspect runs outside the lock; only this reads the studio
                Map<String, Object> vp = U.map(man.get("video_projects"));
                for (Object id : U.list(man.get("projects"))) {
                    String pid = String.valueOf(id);
                    long nv = 0, fresh = 0;   // (2026-12-09) its videos in the file, and those not here: a project already here takes only those
                    for (Object v : U.list(man.get("videos"))) if (pid.equals(U.str(vp, String.valueOf(v)))) { nv++; if (!Store.REELS.containsKey(String.valueOf(v))) fresh++; }
                    projects.add(U.obj("id", pid, "name", U.str(names, pid), "exists", Store.PROJECTS.containsKey(pid), "videos", nv, "new_videos", fresh));
                }
            }
            return Resp.ok(U.obj("token", token, "made", U.str(man, "made"), "scope", U.truthy(man, "scope") ? U.str(man, "scope") : "projects", "projects", projects, "videos", (long) U.list(man.get("videos")).size(),
                    "media", U.truthy(man, "media"), "extras", U.truthy(man, "extras"), "connections", U.truthy(man, "connections"),
                    "connections_count", U.truthy(man, "connections") ? U.map(man.get("connections_count")) : U.obj()));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(kept);
            return Resp.err(400, "That isn't a Pixel Studios backup (a .zip made by Back up).");
        }
    }

    static Map<String, Object> manifest(ZipFile zip) throws IOException {
        ZipEntry e = zip.getEntry("backup.json");
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            Object v = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, Object> m = U.map(v);
            return "Pixel Studios".equals(m.get("app")) && U.num(m, "_v") == 1 ? m : null;
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }

    /** Waiting backups are kept for an hour. */
    static void cleanIncoming() {
        long old = System.currentTimeMillis() - 3600_000L;
        try (Stream<Path> s = Files.list(Backup.incomingDir())) {
            for (Path f : s.toList()) if (Files.getLastModifiedTime(f).toMillis() < old) Files.deleteIfExists(f);
        } catch (IOException ignored) { /* none waiting */ }
    }
}
