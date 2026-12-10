package addontests.covermaker;

import testsupport.helpers.Group;

import java.util.Map;

/** The covermaker groups. */
public final class CoverMakerGroups {
    private CoverMakerGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("cover_maker", CoverMakerTests::coverMaker);
    }
}
