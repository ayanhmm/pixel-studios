package areas.templates;

import helpers.Group;

import java.util.Map;

/** The templates groups. */
public final class TemplatesGroups {
    private TemplatesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("templates", TemplatesTests::templates);
        groups.put("template_spec", SpecMorphTests::templateSpec);
        groups.put("morphs", SpecMorphTests::morphs);
        groups.put("movement_types", MovementTypesTests::movementTypes);
        groups.put("poses", PosesTests::poses);
    }
}
