package pixelstudios.addons.devtests.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.config.Config;
import java.nio.file.Path;

/** Where the add-on keeps its files: the cases that come with it, and the user's own data. */
public final class TestStudioFolder {
    private TestStudioFolder() {}

    public static Path builtIn() { return AddOns.folder(TestStudioKeys.ID).resolve("test-cases"); }

    /** Its own user-data for the real studio; a private or test studio keeps them with its own data. */
    public static Path userData() {
        Path real = Config.app().resolve("user-data").toAbsolutePath().normalize();
        if (Config.ud().toAbsolutePath().normalize().equals(real)) return AddOns.folder(TestStudioKeys.ID).resolve("user-data");
        return Config.ud().resolve(TestStudioKeys.ID);
    }
}
