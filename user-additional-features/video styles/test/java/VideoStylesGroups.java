package addontests.videostyles;

import testsupport.helpers.Group;

import java.util.Map;

/** The video styles groups. */
public final class VideoStylesGroups {
    private VideoStylesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("video_styles", VideoStylesTests::videoStyles);
    }
}
