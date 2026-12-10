package pixelstudios.web.projects;

import testsupport.helpers.Group;

import java.util.Map;

/** The projects groups. */
public final class ProjectsGroups {
    private ProjectsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("projects", ProjectsTests::projects);
        groups.put("defaults", ProjectsTests::defaults);
        groups.put("project_import", ProjectImportTests::projectImport);
        groups.put("member_delete", MemberDeleteTests::memberDelete);
        groups.put("step_names", ProjectsTests::stepNames);
        groups.put("to_project", ToProjectTests::toProject);
    }
}
