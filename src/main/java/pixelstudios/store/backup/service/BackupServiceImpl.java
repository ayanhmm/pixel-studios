package pixelstudios.store.backup.service;

import pixelstudios.http.Resp;
import pixelstudios.store.backup.BackupExport;
import pixelstudios.store.backup.BackupInspect;
import pixelstudios.store.backup.BackupRestore;
import pixelstudios.store.backup.api.BackupService;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Making, looking at and bringing back backups. */
public final class BackupServiceImpl implements BackupService {
    @Override public Resp export(Map<String, Object> body) throws IOException {
        BackupInspect.cleanIncoming();
        return BackupExport.export(body);
    }

    @Override public Resp inspect(Path upload) throws IOException {
        BackupInspect.cleanIncoming();
        return BackupInspect.inspect(upload);
    }

    @Override public Resp restore(Map<String, Object> body) throws IOException {
        BackupInspect.cleanIncoming();
        return BackupRestore.restore(body);
    }

    @Override public Resp unanswered() {
        BackupInspect.cleanIncoming();
        return null;
    }
}
