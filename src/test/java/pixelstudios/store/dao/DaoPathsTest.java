package pixelstudios.store.dao;

import pixelstudios.config.Config;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.fail;

/** Unit tests: where things are saved stays where it has always been. */
public final class DaoPathsTest {
    private DaoPathsTest() {}

    private static String rel(java.nio.file.Path p) { return Config.ud().relativize(p).toString(); }

    public static void run() {
        for (java.nio.file.Path p : new java.nio.file.Path[]{ProjectDao.file("p1"), SiteDao.file("s1"), CatalogDao.audioFile("a1"), IdeaDao.file("i1"),
                TemplateDao.templateFile("t1"), SettingsDao.file(), VideoDao.dir(Map.of("folder", "v1"))})
            check(p.startsWith(Config.ud()), "saved inside user-data", p);
        check(rel(ProjectDao.file("p1")).endsWith("p1.json"), rel(ProjectDao.file("p1")));
        eq(rel(VideoDao.clipFile(Map.of("folder", "v1"), "c1")), rel(VideoDao.dir(Map.of("folder", "v1"))) + "/clips/c1.json");
        eq(CatalogDao.libraryPictures(), CatalogDao.picturesDir().resolve("library"));
        eq(VideoDao.downloads(null), VideoDao.downloadsRoot());
        try {   // an id that would leave its folder is refused
            ProjectDao.file("../../settings");
            throw fail("a path outside the folder was made");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().startsWith("Not a usable id"), expected.getMessage());
        }
    }
}
