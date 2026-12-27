package pixelstudios.connections;

import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Util;
import java.util.Map;

/**
 * Usage notes (2026-12-27, the owner: "take notes about each connection … so the autopilot/mcp tools can have easier
 * selection"): what a connection is good for, how to use it, and for a voice model a line for each voice. The app comes
 * with some; the owner's own take their place, and can be given back. One rule for sites, open APIs, models on this
 * computer and AI providers.
 */
public final class UsageNotes {
    private UsageNotes() {}

    public static final int LONGEST = 6000;

    /** Puts them on what the page and Auto-pilot read. own: the owner's notes, null when there are none ("" = emptied on purpose). */
    public static void addOut(Map<String, Object> out, Object own, String builtIn) {
        out.put(ConnectionKeys.USAGE_NOTES, own == null ? builtIn : String.valueOf(own));
        out.put(ConnectionKeys.USAGE_NOTES_DEFAULT, builtIn);
        out.put(ConnectionKeys.USAGE_NOTES_OWN, own != null);
    }

    /** What is wrong with {usage_notes: text}, or {usage_notes: null} for the built-in ones back; null when it can be kept. */
    public static String error(Map<String, Object> body) {
        Object v = body.get(ConnectionKeys.USAGE_NOTES);
        if (!body.containsKey(ConnectionKeys.USAGE_NOTES)) return "Send usage_notes: the text, or null for the built-in notes.";
        if (v != null && !(v instanceof String)) return "usage_notes must be text.";
        return Util.str(body, ConnectionKeys.USAGE_NOTES).length() > LONGEST ? "Usage notes are at most " + LONGEST + " characters." : null;
    }

    /** Keeps them on what is saved; the same as the built-in ones, or null, keeps none, so later built-in notes show. */
    public static void keep(Map<String, Object> saved, Map<String, Object> body, String builtIn) {
        Object v = body.get(ConnectionKeys.USAGE_NOTES);
        String text = v == null ? null : String.valueOf(v).replace("\r\n", "\n").strip();
        if (text == null || text.equals(builtIn)) saved.remove(ConnectionKeys.USAGE_NOTES);
        else saved.put(ConnectionKeys.USAGE_NOTES, text);
    }
}
