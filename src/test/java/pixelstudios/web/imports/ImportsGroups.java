package pixelstudios.web.imports;

import testsupport.helpers.Group;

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
        groups.put("import_cast_and_style", ImportCastStyleTests::importCastAndStyle);
        groups.put("import_rules", ImportRulesTests::importRules);
        groups.put("import_own_settings", ImportEdgeTests::importOwnSettings);
        groups.put("import_same_name", ImportEdgeTests::importSameName);
        groups.put("import_hindi_names", ImportEdgeTests::importHindiNames);
        groups.put("import_many_video_cards", ImportEdgeTests::importManyVideoCards);
    }
}
