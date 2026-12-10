package areas.voices;

import helpers.Group;

import java.util.Map;

/** The voices groups. */
public final class VoicesGroups {
    private VoicesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("voice_more", VoicesTests::voiceMore);
        groups.put("video_doc_voices", VoicesTests::videoDocVoices);
    }
}
