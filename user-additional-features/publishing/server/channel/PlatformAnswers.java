package pixelstudios.addons.publishing.channel;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Reading the platforms' answers. */
public final class PlatformAnswers {
    private PlatformAnswers() {}

    /** The JSON answer, or a PubError saying what went wrong (with the platform's own error code when it gives one).
     *  The sign-in is the problem on HTTP 401, or when signedOut says so of the answer's "error". */
    public static Map<String, Object> jsonOrError(Net.Res r, String who, Predicate<Object> signedOut) throws Net.PubError {
        String text = new String(r.body(), StandardCharsets.UTF_8);
        Map<String, Object> obj = new LinkedHashMap<>();
        try {
            Object v = Json.parse(text.isBlank() ? "{}" : text);
            if (v instanceof Map) obj = Util.map(v);
        } catch (IllegalArgumentException ignored) { /* not JSON */ }
        if (r.status() >= 200 && r.status() < 300) return obj;
        Object err = obj.get(Keys.ERROR);
        String msg;
        boolean auth = r.status() == 401 || signedOut.test(err);
        if (err instanceof Map<?, ?>) {
            Map<String, Object> e = Util.map(err);
            msg = Util.truthy(e, Keys.MESSAGE) ? Util.str(e, Keys.MESSAGE) : Json.write(e);
            Object code = e.get(PublishingKeys.CODE);
            if (code != null && !(code instanceof Number n && n.longValue() == r.status())) msg = "(code " + code + ") " + msg;   // e.g. 190 = bad token
        } else if (Util.truthy(obj, PublishingKeys.ERROR_DESCRIPTION)) {
            msg = Util.str(obj, PublishingKeys.ERROR_DESCRIPTION);
        } else if (err != null) {
            msg = err.toString();
        } else {
            msg = text.length() > 300 ? text.substring(0, 300) : text;
        }
        throw new Net.PubError(who + " " + r.status() + ": " + msg, auth);
    }
}
