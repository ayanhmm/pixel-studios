package pixelstudios.addons.onlinemodels;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** The words sent to models that make things (2027-01-01): music and video requests in the studio's shape, as one prompt. */
final class Made {
    private Made() {}

    static String musicPrompt(Map<String, Object> q) {
        StringBuilder s = new StringBuilder(Util.str(q, Keys.PROMPT).strip());
        double secs = Util.num(q, "seconds");
        if (secs > 0) s.append("\nLength: about ").append((int) Math.round(secs)).append(" seconds.");
        if (Util.truthy(q, "instrumental")) s.append("\nInstrumental only, no singing.");
        return s.toString();
    }

    static String videoPrompt(Map<String, Object> q) {
        StringBuilder s = new StringBuilder(Util.str(q, Keys.PROMPT).strip());
        double secs = Util.num(q, "seconds");
        if (secs > 0) s.append("\nLength: about ").append((int) Math.round(secs)).append(" seconds.");
        return s.toString();
    }

    /** A data address's type, else a PNG. */
    static String mimeOf(String dataUrl) {
        return dataUrl.startsWith("data:") && dataUrl.contains(";") ? dataUrl.substring(5, dataUrl.indexOf(';')) : "image/png";
    }
}
