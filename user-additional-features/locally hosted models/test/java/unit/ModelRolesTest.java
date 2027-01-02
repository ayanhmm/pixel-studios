package addontests.localmodels.unit;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-02, the owner: "model kinds into config, with a test against ModelRole"): the add-on's model-roles.json names
 *  only the studio's roles, each once, with a name and a line icon; every role the studio has is either there or said to show as
 *  Other; and a new model's role by section is a role of the list, added from a section the studio has. */
public final class ModelRolesTest {
    private ModelRolesTest() {}

    public static void run() {
        Path root = TestEnvironment.ROOT, add = root.resolve("user-additional-features/locally hosted models");
        @SuppressWarnings("unchecked")
        Map<String, Object> list = (Map<String, Object>) Json.parse(Text.read(add.resolve("resources/configs/lists/model-roles.json")));
        String icons = Text.read(root.resolve("static/js/ui/line-icons.js"));
        Set<String> ids = new LinkedHashSet<>();
        for (Map<String, Object> r : Util.maps(list.get("roles"))) {
            String id = Util.str(r, Keys.ID), at = "model-roles.json: role \"" + id + "\" ";
            check(ModelRole.of(id) != null, at + "isn't one of the studio's roles (ModelRole)");
            check(ids.add(id), at + "is there twice");
            check(!Util.str(r, Keys.NAME).isBlank(), at + "needs a name");
            check(icons.contains("\n  " + Util.str(r, "picture") + ": `"), at + "has a picture that isn't a line icon (ui/line-icons.js)");
        }
        check(ids.contains("other"), "model-roles.json needs \"other\": a role it hasn't got shows as Other");
        Set<String> other = new LinkedHashSet<>();
        for (Object o : Util.list(list.get("shown_as_other"))) {
            check(ModelRole.of(String.valueOf(o)) != null && !ids.contains(String.valueOf(o)), "model-roles.json: shown_as_other \"" + o + "\" is a studio role not in the list");
            other.add(String.valueOf(o));
        }
        Set<String> all = new LinkedHashSet<>(ids);
        all.addAll(other);
        eq(Set.copyOf(all), Set.copyOf(ModelRole.ids()), "every role the studio has is in model-roles.json, or said to show as Other");
        Set<String> sections = new LinkedHashSet<>();
        for (ModelRole r : ModelRole.values()) sections.add(r.section);
        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) list.get("new_model_role");
        check(first != null && first.containsKey("default"), "model-roles.json: new_model_role needs a default");
        for (Map.Entry<String, Object> e : first.entrySet()) {
            check(e.getKey().equals("default") || sections.contains(e.getKey()), "model-roles.json: new_model_role names a section \"" + e.getKey() + "\" the studio hasn't got");
            check(ids.contains(String.valueOf(e.getValue())), "model-roles.json: new_model_role gives \"" + e.getValue() + "\", which isn't in the list");
        }
        String page = Text.read(add.resolve("page/local-models.js")) + Text.read(add.resolve("page/model-setup.js"));
        check(page.contains("LISTS_NOW()[\"model-roles\"]"), "the page reads its roles from model-roles.json");
        check(List.of(page.split("\n")).stream().noneMatch(l -> l.startsWith("const LM_ROLES = {") || l.startsWith("const LM_PIC = {")), "the roles' names and pictures are written only in model-roles.json");
    }
}
