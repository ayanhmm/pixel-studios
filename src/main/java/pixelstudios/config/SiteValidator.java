package pixelstudios.config;

import java.util.List;

/** Whether a built-in site's config file describes a usable site. */
final class SiteValidator {
    private SiteValidator() {}

    private static final List<String> PLANS = List.of("free", "free + paid", "paid");
    private static final List<String> TYPES = List.of("website", "api");

    static void check(Site s, String fileId, ConfigObject o) {
        if (!s.id().equals(fileId)) throw o.bad("id", "is \"" + s.id() + "\", but must be the file's name: \"" + fileId + "\"");
        if (!s.url().startsWith("https://")) throw o.bad("url", "must start with https://");
        if (!Config.KINDS.contains(s.kind())) throw o.bad("kind", "must be one of: " + String.join(", ", Config.KINDS));
        if (!TYPES.contains(s.type())) throw o.bad("type", "must be one of: " + String.join(", ", TYPES));
        if (!PLANS.contains(s.plan())) throw o.bad("plan", "must be one of: " + String.join(", ", PLANS));
        if (s.media() != null && (s.media().isEmpty() || !Config.MEDIA.containsAll(s.media())))
            throw o.bad("media", "must list one or more of: " + String.join(", ", Config.MEDIA));
        if (!s.test().isEmpty() && !s.test().startsWith("https://")) throw o.bad("testUrl", "must start with https://");
        if (!s.testBody().isEmpty() && !s.testBody().startsWith("{")) throw o.bad("testBody", "must be JSON text starting with {");
    }
}
