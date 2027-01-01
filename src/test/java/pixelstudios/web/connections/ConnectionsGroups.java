package pixelstudios.web.connections;

import testsupport.helpers.Group;

import java.util.Map;

/** The connections groups. */
public final class ConnectionsGroups {
    private ConnectionsGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("sites", SitesTests::sites);
        groups.put("local_models", LocalModelsTests::localModels);
        groups.put("online_models", OnlineModelsTests::onlineModels);
        groups.put("voice_queue", VoiceQueueTests::voiceQueue);
        groups.put("model_setup", ModelSetupTests::modelSetup);
        groups.put("model_hosts", ModelHostTests::modelHosts);
        groups.put("site_usage", SiteUsageTests::siteUsage);
        groups.put("usage_notes", UsageNotesTests::usageNotes);
        groups.put("model_queue_threads", ModelQueueTests::modelQueueThreads);
    }
}
