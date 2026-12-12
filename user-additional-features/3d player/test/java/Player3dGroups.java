package addontests.player3d;

import testsupport.helpers.Group;

import java.util.Map;

/** The player3d groups. */
public final class Player3dGroups {
    private Player3dGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("builder_preview_cleanup", BuilderPreviewTests::builderPreviewCleanup);
        groups.put("addons_3d", Addons3dTests::addons3d);
        groups.put("ornaments", OrnamentTests::ornaments);
        groups.put("movement_maker", MovementMakerTests::movementMaker);
        groups.put("prop_maker", PropMakerTests::propMaker);
        groups.put("sculta_prop_maker", PropMakerTests::scultaPropMaker);
    }
}
