package addontests.covermaker.unit;

import pixelstudios.addons.covermaker.dao.CoverTemplateDao;
import pixelstudios.addons.covermaker.service.CoverTemplateServiceImpl;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: adding, listing and removing a cover template, on an empty data folder. */
public final class CoverTemplatesTest {
    private CoverTemplatesTest() {}

    public static void run() {
        CoverTemplateServiceImpl templates = new CoverTemplateServiceImpl();
        Resp made = templates.save(U.obj("from", "cv-hero"));
        eq((long) made.status(), 200L);
        String id = U.str(U.map(made.body()), "id");
        eq(U.map(made.body()).get("name"), "Hero and title (mine)");
        check(Files.isRegularFile(CoverTemplateDao.dir().resolve(id + ".json")), "kept in its file");
        Map<String, Map<String, Object>> read = new LinkedHashMap<>();
        CoverTemplateDao.readInto(read);
        check(read.containsKey(id), "and read back", read.keySet());
        eq((long) U.list(U.map(templates.list().body()).get("templates")).size(), 6L);
        eq((long) templates.save(U.obj("id", "cv-hero", "name", "x")).status(), 400L);
        eq((long) templates.remove("cv-hero").status(), 400L);
        eq((long) templates.remove(id).status(), 200L);
        check(!Files.exists(CoverTemplateDao.dir().resolve(id + ".json")), "gone");
        eq((long) templates.remove(id).status(), 404L);
    }
}
