package pixelstudios.web.backup;

import testsupport.helpers.Group;

import java.util.Map;

/** The backup groups. */
public final class BackupGroups {
    private BackupGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("backup", BackupTests::backup);
    }
}
