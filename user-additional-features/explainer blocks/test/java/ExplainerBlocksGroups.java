package addontests.explainerblocks;

import testsupport.helpers.Group;

import java.util.Map;

/** The smart overlays groups. */
public final class ExplainerBlocksGroups {
    private ExplainerBlocksGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("explainer_blocks", ExplainerBlocksTests::explainerBlocks);
    }
}
