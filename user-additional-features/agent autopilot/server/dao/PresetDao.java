package pixelstudios.addons.autopilot.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.config.Provider;
import java.util.List;

/** The add-on's resources/configs/providers.json, where the providers offered are listed. */
public final class PresetDao {
    private PresetDao() {}

    /** In the file's order; none when there is no such file. */
    public static List<Provider> all() { return Config.providers(AddOns.folder("agent-autopilot")); }
}
