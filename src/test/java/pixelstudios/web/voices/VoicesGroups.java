package pixelstudios.web.voices;

import testsupport.helpers.Group;

import java.util.Map;

/** The voices groups. */
public final class VoicesGroups {
    private VoicesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("voice_more", VoicesTests::voiceMore);
        groups.put("video_doc_voices", VoicesTests::videoDocVoices);
        groups.put("named_voices", NamedVoicesTests::namedVoices);
        groups.put("deliveries", DeliveriesTests::deliveries);
        groups.put("voice_samples", VoiceSamplesTests::voiceSamples);
        groups.put("voice_followers", VoiceChangeTests::voiceFollowers);
        groups.put("voice_piece_removed", VoiceChangeTests::voicePieceRemoved);
        groups.put("acting_voices", ActingVoicesTests::actingVoices);
        groups.put("voice_hosts", VoiceHostTests::voiceHosts);
    }
}
