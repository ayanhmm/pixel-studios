package testsupport.unit;

import pixelstudios.catalog.validation.CatalogValidatorsTest;
import pixelstudios.config.Config;
import pixelstudios.connections.service.SiteServiceImplTest;
import pixelstudios.connections.validation.SiteValidatorsTest;
import pixelstudios.projects.validation.ProjectValidatorsTest;
import pixelstudios.store.dao.DaoPathsTest;
import pixelstudios.videos.validation.ProgressReportValidatorTest;
import testsupport.helpers.Ctx;
import testsupport.helpers.Group;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** The unit group: the tests under src/test/java/pixelstudios/ that call the studio's classes directly. They use no
 *  running studio, only an empty data folder of their own. */
public final class UnitGroups {
    private UnitGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("unit", UnitGroups::unit);
    }

    static void unit(Ctx ctx) throws IOException {
        Path before = Config.UD, data = Files.createTempDirectory(ctx.tmp(), "unit-");
        Config.UD = data.toRealPath();
        try {
            DaoPathsTest.run();
            SiteValidatorsTest.run();
            SiteServiceImplTest.run();
            CatalogValidatorsTest.run();
            ProjectValidatorsTest.run();
            ProgressReportValidatorTest.run();
        } finally {
            Config.UD = before;
        }
    }
}
