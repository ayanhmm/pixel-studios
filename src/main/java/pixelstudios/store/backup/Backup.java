package pixelstudios.store.backup;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.store.Layout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/**
 * Backups: projects (with their videos, pictures and, if wanted, the extras and the sign-ins) as one zip in
 * user-data/work/exports/, and bringing such a zip back without ever replacing what is already here.
 *
 * <pre>
 *   backup.json        the manifest: what is inside and which project / video / extra each file belongs to
 *   projects/…, reels/…, downloads/…, images/…, watermarks/…, sites/…   the files at their own paths in user-data/
 *   connections.enc    only when asked: accounts

/** and youtube-client.json, zipped and sealed with AES-256-GCM
 *                      (key from the owner's passphrase, PBKDF2-HMAC-SHA256). Their bytes are copied, never read.
 * </pre>
 */
public final class Backup {
    private Backup() {}

    static final int ITERATIONS = 210_000;
    static final byte[] AAD = "Pixel Studios connections v1".getBytes(StandardCharsets.UTF_8);
    static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm");
    /** Top-level names a backup may hold (anything else, or any "..", refuses the whole backup). */
    static final Set<String> ROOTS = Set.of("projects", "reels", "downloads", "images", "watermarks", "watermark-folders.json",
            "sites", "site-marks", "site-settings", "site-icons", "library", "templates", "project-layout.json", "settings.json",
            "audio", "videos", "image-library");   // (code review 2026-12-08 #1) the Catalog entries a project uses
    /** Where files a project or video points at may live (its picture, story pictures, thumbnails, clip originals). */
    static final Set<String> REF_ROOTS = Set.of("images", "downloads", "reels", "watermarks", "site-icons", "audio", "videos", "image-library");
    /** Never written back: the owner's own choices stay as they are. */
    static final Set<String> NEVER_RESTORE = Set.of("settings.json", "project-layout.json", "watermark-folders.json");

    static Path exportsDir() { return Layout.dir("exports"); }

    static Path incomingDir() { return exportsDir().resolve(".incoming"); }

    public static Resp route(Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() != 2 || !p.get(0).equals("backup") || !q.method().equals("POST")) return null;
        BackupInspect.cleanIncoming();
        return switch (p.get(1)) {
            case "export" -> BackupExport.export(q.body());
            case "inspect" -> BackupInspect.inspect(q);
            case "import" -> BackupRestore.restore(q.body());
            default -> null;
        };
    }
}
