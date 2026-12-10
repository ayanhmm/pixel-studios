package runner;

import helpers.Group;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every area's groups, by name. */
final class Registry {
    private Registry() {}

    static Map<String, Group> all() {
        Map<String, Group> g = new LinkedHashMap<>();
        areas.addons.common.AddonsGroups.register(g);
        areas.addons.autopilot.AutopilotGroups.register(g);
        areas.addons.filmeditor.FilmEditorGroups.register(g);
        areas.addons.player3d.Player3dGroups.register(g);
        areas.addons.voicestudio.VoiceStudioGroups.register(g);
        areas.addons.covermaker.CoverMakerGroups.register(g);
        areas.backup.BackupGroups.register(g);
        areas.basics.BasicsGroups.register(g);
        areas.builds.BuildsGroups.register(g);
        areas.catalog.CatalogGroups.register(g);
        areas.connections.ConnectionsGroups.register(g);
        areas.imports.ImportsGroups.register(g);
        areas.instructions.InstructionsGroups.register(g);
        areas.projects.ProjectsGroups.register(g);
        areas.publishing.PublishingGroups.register(g);
        areas.scenes.ScenesGroups.register(g);
        areas.templates.TemplatesGroups.register(g);
        areas.videos.VideosGroups.register(g);
        areas.voices.VoicesGroups.register(g);
        return g;
    }
}
