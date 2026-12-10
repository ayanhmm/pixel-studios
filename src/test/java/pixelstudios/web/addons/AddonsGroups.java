package pixelstudios.web.addons;

import testsupport.helpers.Group;

import java.util.Map;

/** The common groups. */
public final class AddonsGroups {
    private AddonsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("addon_start_scripts", AddonStartTests::addonStartScripts);
        groups.put("addons", AddonsTests::addons);
    }
}
