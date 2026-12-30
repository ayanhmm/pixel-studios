package addontests.audiobridge;

import testsupport.helpers.Group;

import java.util.Map;

/** The Audio bridge's groups. */
public final class AudioBridgeGroups {
    private AudioBridgeGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("audio_bridge", AudioBridgeTests::audioBridge);
        groups.put("audio_bridge_cuts", AudioBridgeCutsTests::cuts);
    }
}
