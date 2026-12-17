package pixelstudios.connections.service;

import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.util.Util;
import java.nio.file.Files;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: adding and removing the owner's own site, on an empty data folder. */
public final class SiteServiceImplTest {
    private SiteServiceImplTest() {}

    public static void run() {
        SiteServiceImpl sites = new SiteServiceImpl();
        Response bad = sites.save(Util.obj("name", "x"));
        eq((long) bad.status(), 400L);
        Response saved = sites.save(Util.obj("id", "unit-site", "name", "Unit site", "url", "https://unit.example"));
        eq((long) saved.status(), 200L);
        check(Store.CUSTOM_SITES.containsKey("unit-site"), "the site is kept in memory");
        check(Files.isRegularFile(SiteDao.file("unit-site")), "and in its file");
        eq((long) sites.remove("no-such-site").status(), 400L);
        eq((long) sites.saveWatermarks("no-such-site", Util.obj()).status(), 404L);
        Store.removeCustomSite("unit-site");
    }
}
