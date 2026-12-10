package pixelstudios.connections.validation;

import pixelstudios.config.Config;
import pixelstudios.connections.api.SiteForm;
import pixelstudios.store.Store;
import java.util.List;

/** Whether a site can be added or changed. */
public final class SiteFormValidator {
    private SiteFormValidator() {}

    public static final List<String> PLANS = List.of("free", "free + paid", "paid");
    private static final String ADDRESS = "^https?://[^\\s/]+\\.[^\\s]+$";

    /** The problem, or null. */
    public static String error(SiteForm f) {
        if (f.name().isEmpty() || !f.url().matches(ADDRESS)) return "A site needs a name and an address starting with https://";
        String id = f.id();
        if (!Store.okId(id)) return "A site's id is letters, digits, - and _ only.";   // (2026-12-02) it names its file
        if (Config.BUILTIN_SITES.containsKey(id)) return "'" + f.name() + "' is already in the built-in catalog. Pick another name.";
        if (f.isNew() && Store.CUSTOM_SITES.containsKey(id)) return "You already have a site called '" + f.name() + "'.";
        if (!PLANS.contains(f.plan())) return "plan must be one of: " + String.join(", ", PLANS);
        if (Config.BY_MEDIA.contains(kind(f)) && f.mediaSent()) {   // a scorer or remover: which media it works on
            List<Object> media = Config.mediaList(f.media());
            if (media == null || media.isEmpty()) return "media must be image, video or audio (or a list of them).";
        }
        if (!f.test().isEmpty() && !f.test().matches(ADDRESS)) return "The Test address must start with https://";
        return null;
    }

    /** The kind it is kept as: the one sent, or "video" when that isn't a kind. */
    public static String kind(SiteForm f) {
        String kind = Config.normKind(f.kind());
        return Config.KINDS.contains(kind) ? kind : "video";
    }
}
