package pixelstudios.web;

import pixelstudios.config.Lists;
import pixelstudios.util.Util;

import java.util.Map;

/**
 * (2027-01-02, the owner: "Old addresses are redirected by the server") Where a picture that moved to static/graphics/ is now:
 * configs/lists/old-addresses.json, its files first, then its folders. Only asked for an address that no longer has a file, so a
 * saved address (a template's picture, a bookmark) keeps working and nothing saved is rewritten.
 */
final class OldAddresses {
    private OldAddresses() {}

    static final String LIST = "old-addresses";

    /** The new address of an old one, or null when it didn't move. */
    static String moved(String path) {
        Map<String, Object> list = Lists.get(LIST);
        String to = Util.str(Util.map(list.get("files")), path);
        if (!to.isEmpty()) return to;
        for (Map.Entry<String, Object> f : Util.map(list.get("folders")).entrySet())
            if (path.startsWith(f.getKey()) && path.length() > f.getKey().length() && !path.contains("..")) return f.getValue() + path.substring(f.getKey().length());
        return null;
    }
}
