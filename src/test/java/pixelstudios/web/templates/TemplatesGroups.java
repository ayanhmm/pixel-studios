package pixelstudios.web.templates;

import testsupport.helpers.Group;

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
        groups.put("cast_and_aspects", CastTests::castAndAspects);
        groups.put("cast_settings", CastTests::castSettings);
        groups.put("cast_layers", CastTests::castLayers);
        groups.put("styles_and_layers", StylesLayersTests::stylesAndLayers);
        groups.put("template_copy", TemplateCopyTests::templateCopy);
        groups.put("refused_saves", RefusedSaveTests::refusedSaves);
    }
}
