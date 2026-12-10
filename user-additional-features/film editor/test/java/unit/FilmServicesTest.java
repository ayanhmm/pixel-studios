package addontests.filmeditor.unit;

import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.service.FilmFileServiceImpl;
import pixelstudios.addons.filmeditor.service.FilmProjectServiceImpl;
import pixelstudios.addons.filmeditor.service.ReelEditServiceImpl;
import pixelstudios.addons.filmeditor.service.ReelExportServiceImpl;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a project of the editor's own on an empty data folder, and what's refused for a video that isn't there. */
public final class FilmServicesTest {
    private FilmServicesTest() {}

    private static void status(Resp r, long expected) { eq((long) r.status(), expected); }

    public static void run() throws IOException {
        FilmProjectServiceImpl projects = new FilmProjectServiceImpl();
        status(projects.create(U.obj("name", "")), 400);
        status(projects.create(U.obj("name", "x", "ratio", "round")), 400);
        status(projects.create(U.obj("name", "Unit film")), 200);
        eq((long) projects.projects().size(), 1L);
        String id = U.str(U.map(projects.projects().get(0)), "id");
        check(Files.isRegularFile(FilmDao.projectFile(id)), "the project is kept in its file");
        status(projects.open(id), 200);
        status(projects.save(id, U.obj()), 400);
        status(projects.save(id, U.obj("doc", FilmDao.read(FilmDao.projectFile(id)))), 200);
        status(projects.export(id, U.obj()), 400);   // nothing on the timeline
        status(projects.delete(id), 200);
        status(projects.open(id), 404);

        status(new ReelEditServiceImpl().save("no-such-video", U.obj()), 404);
        status(new ReelEditServiceImpl().forget("no-such-video"), 404);
        status(new ReelExportServiceImpl().use("no-such-video", true), 404);
        status(new ReelExportServiceImpl().deleteVersion("no-such-video", "ps-000000"), 404);
        status(new ReelExportServiceImpl().saveVersion("no-such-video", U.obj("name", "n".repeat(81))), 400);
        status(new FilmFileServiceImpl().frame(U.obj("reel", "no-such-video")), 404);
    }
}
