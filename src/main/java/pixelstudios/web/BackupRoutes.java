package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.backup.api.BackupService;
import java.io.IOException;
import java.util.List;

/** Backups: the routes. */
public final class BackupRoutes {
    private BackupRoutes() {}

    private static BackupService service;

    /** app.Main calls this before anything runs. */
    public static void use(BackupService service) {
        BackupRoutes.service = service;
    }

    static Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.size() != 2 || !p.get(0).equals("backup") || !q.method().equals("POST")) return null;
        return switch (p.get(1)) {
            case "export" -> service.export(q.body());
            case "inspect" -> service.inspect(q.upload());
            case "import" -> service.restore(q.body());
            default -> service.unanswered();
        };
    }
}
