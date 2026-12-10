package areas.imports;

import helpers.Group;

import java.util.Map;

/** The imports groups. */
public final class ImportsGroups {
    private ImportsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("import", ImportTests::importGroup);
        groups.put("import_gen", ImportMoreTests::importGen);
        groups.put("video_import", ImportMoreTests::videoImport);
        groups.put("import_fixes", ImportMoreTests::importFixes);
        groups.put("golden_f2", GoldenF2Tests::goldenF2);
    }
}
