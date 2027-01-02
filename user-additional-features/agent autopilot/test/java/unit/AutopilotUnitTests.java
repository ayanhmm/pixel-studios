package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.file.Path;

import static testsupport.helpers.Check.check;

/** The add-on's unit tests, in one call. They use no running studio, only the empty data folder the unit group gives. */
public final class AutopilotUnitTests {
    private AutopilotUnitTests() {}

    public static void run() throws IOException {
        Path before = Config.app();
        // where the app is (the studio sets it when it starts): any folder whose user-data isn't the unit data folder
        if (before == null) Config.useApp(Path.of("").toAbsolutePath());
        try {
            check(AutopilotData.dir().startsWith(Config.ud()), "unit tests only touch their own data folder", AutopilotData.dir());
            AutopilotDaoTest.run();
            AutopilotValidatorsTest.run();
            AutopilotServicesTest.run();
            AutopilotFixesUnitTest.run();
            AutopilotMemoryUnitTest.run();
            AutopilotWorkingVideoUnitTest.run();
            AutopilotInStepTest.run();
            AutopilotWordsTest.run();
        } finally {
            Config.useApp(before);
        }
    }
}
