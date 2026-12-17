package addontests.filmeditor.unit;

import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.config.Config;
import pixelstudios.util.Util;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: where the film editor's files are, and reading back what it wrote. */
public final class FilmDaoTest {
    private FilmDaoTest() {}

    public static void run() {
        eq(FilmDao.home().toString(), Config.ud().resolve("film-editor").toString());
        eq(FilmDao.projectFile("fp-000001").toString(), Config.ud().resolve("film-editor/fp-000001/project.json").toString());
        eq(FilmDao.media("video-r1").toString(), Config.ud().resolve("film-editor/video-r1/media").toString());
        eq(FilmDao.url(FilmDao.frames("fp-000001").resolve("a.png")), "user-data/film-editor/fp-000001/frames/a.png");
        FilmDao.write(FilmDao.projectFile("fp-000001"), Util.obj("name", "Kept"));
        eq(Util.str(FilmDao.read(FilmDao.projectFile("fp-000001")), "name"), "Kept");
        try { check(FilmDao.projectDirs().contains(FilmDao.space("fp-000001")), "its folder is listed"); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        Util.deleteQuietly(FilmDao.projectFile("fp-000001"));
    }
}
