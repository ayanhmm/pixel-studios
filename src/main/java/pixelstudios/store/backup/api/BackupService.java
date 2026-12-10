package pixelstudios.store.backup.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Backups. Each of these first drops the uploaded backups that have waited too long. */
public interface BackupService {
    /** Makes a backup zip. */
    Resp export(Map<String, Object> body) throws IOException;

    /** Looks at an uploaded backup; nothing changes yet. */
    Resp inspect(Path upload) throws IOException;

    /** Brings an inspected backup back. */
    Resp restore(Map<String, Object> body) throws IOException;

    /** For anything else asked under /backup: null. */
    Resp unanswered();
}
