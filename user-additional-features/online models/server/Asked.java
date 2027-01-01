package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * One request to a company's model that comes with the app (2027-01-01): its definition (online-model.json), what the owner
 * saved for it (the model he picked, any field it asks, like Cloudflare's account), his key, and the studio's request for a role
 * in the shape a model on this Mac gets ({@link ModelRole}).
 */
record Asked(Map<String, Object> def, Map<String, Object> saved, String model, String key, ModelRole role, byte[] data, String type,
             Map<String, String> headers, int timeout) {
    String name() { return Util.str(def, Keys.NAME); }

    String company() { return Util.str(def, "company"); }

    /** Where the company is asked: its addresses.json entry, without a trailing slash. */
    String address() { return Config.get(Util.str(def, Keys.ADDRESS)).replaceAll("/+$", ""); }

    /** A field the owner typed when connecting it (never a key). */
    String field(String id) { return Util.str(Util.map(saved.get(Calls.FIELDS)), id); }

    /** The studio's request as JSON (not for word timing or cut-outs, whose body is the file itself). */
    Map<String, Object> ask() { return data.length == 0 ? Map.of() : Util.map(Json.parse(new String(data, StandardCharsets.UTF_8))); }

    /** What the company said when it refused, in plain words, with its name; never the key. */
    Answer refused(Net.Res r) { return OwnAsk.refused(Util.obj(Keys.NAME, company()), r, key); }

    Answer unreachable(Net.PubError e) { return Answer.no(502, company() + " couldn't be reached. " + e.getMessage().replace(key, "…")); }
}
