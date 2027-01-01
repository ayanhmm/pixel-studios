package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Asking an online model the owner added himself (2027-01-01): by its request format, at the address he typed, with his key
 * and nothing else. "studio" sends the studio's own request for the role unchanged (a file to judge goes inside it, as
 * file_data, since the company can't read this Mac); "openai" is {@link OpenAiLike}.
 */
final class OwnAsk {
    private OwnAsk() {}

    static Answer ask(Map<String, Object> own, String key, ModelRole role, byte[] data, String type, Map<String, String> headers, int timeout) throws InterruptedException {
        if (key.isEmpty()) return Answer.no(400, Util.str(own, Keys.NAME) + " has no key: add it on its card in Connections.");
        if (role.path.isEmpty()) return Answer.no(400, Util.str(own, Keys.NAME) + " can't do that.");
        if (!OwnModels.formatDoes(Util.str(own, Keys.FORMAT), role)) return Answer.no(400, Util.str(own, Keys.NAME) + "'s request format has no request for that.");
        if (Util.str(own, Keys.FORMAT).equals("openai")) return OpenAiLike.ask(own, key, role, data, headers, timeout);
        try {
            byte[] body = data;
            if (role == ModelRole.SCORE) {
                Map<String, Object> q = new LinkedHashMap<>(Util.map(Json.parse(new String(data, StandardCharsets.UTF_8))));
                String file = Judge.base64(q);
                if (!file.isEmpty()) q.put("file_data", file);
                q.remove(Keys.FILE);   // a path on this Mac means nothing there
                body = Json.write(q).getBytes(StandardCharsets.UTF_8);
            }
            Map<String, String> h = new LinkedHashMap<>(Map.of("Authorization", "Bearer " + key, "Content-Type", type));
            String lang = headers.getOrDefault("X-Language", "");
            if (!lang.isEmpty()) h.put("X-Language", lang);
            Net.Res r = Net.request("POST", Util.str(own, Keys.ADDRESS).replaceAll("/+$", "") + role.path, h, Net.bytes(body), timeout);
            return r.status() == 200 ? Answer.made(r.body(), OpenAiLike.type(r, "application/octet-stream")) : refused(own, r, key);
        } catch (Net.PubError e) {
            return Answer.no(502, Util.str(own, Keys.NAME) + " couldn't be reached. " + e.getMessage().replace(key, "…"));
        }
    }

    /** What the company said when it refused, in plain words; never the key. */
    static Answer refused(Map<String, Object> own, Net.Res r, String key) {
        String said = "", name = Util.str(own, Keys.NAME);
        try {
            Map<String, Object> a = OpenAiLike.answer(r);
            Object e = a.get(Keys.ERROR);
            said = e instanceof Map<?, ?> m ? Util.str(Util.map(m), Keys.MESSAGE) : e != null ? String.valueOf(e) : Util.str(a, Keys.MESSAGE).isEmpty() ? Util.str(a, "detail") : Util.str(a, Keys.MESSAGE);
        } catch (RuntimeException e) {
            said = new String(r.body(), StandardCharsets.UTF_8);
            if (said.contains("<")) said = "";   // a web page, not words
        }
        said = Util.cut(said.replace(key, "…").strip(), 200);
        int s = r.status();
        String low = said.toLowerCase(Locale.ROOT);
        String plain = s == 401 || s == 403 || low.contains("api key") || low.contains("unauthorized") ? name + " didn't accept the key. Check that all of it was pasted, or make a new one."
                : s == 402 || low.contains("credit") || low.contains("balance") || low.contains("billing") ? name + " says this account has no credit left for it. Add some on the company's own site, or pick another model."
                : s == 404 ? name + " has nothing at that address. Check the address and the request format."
                : s == 429 ? name + "'s limit for this key is reached. Wait a while, or look at your limits on the company's site."
                : s >= 300 && s < 400 ? name + " sent the request somewhere else. The studio only sends your key to the address you typed: type the address it moved to."
                : s >= 500 ? name + " had a problem. Try again in a minute." : name + " refused it (" + s + ").";
        return Answer.no(s >= 500 || s < 400 ? 502 : s, said.isEmpty() ? plain : plain + " It said: " + said);
    }
}
