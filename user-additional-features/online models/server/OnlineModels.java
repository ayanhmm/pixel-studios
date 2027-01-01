package pixelstudios.addons.onlinemodels;

import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.connections.UsageNotes;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The online models the owner connected: each once, by its definition's name, with a key of its own. */
final class OnlineModels {
    private OnlineModels() {}

    /** An entry's id is this and its definition's id, so it can't be one of a model on this Mac. */
    static final String PREFIX = "online-";
    static final String FROM = "from", KEY = "key", MODELS = "models", USAGE_NOTES = "usage_notes";
    /** The longest line one request speaks, and the longest key kept. */
    static final int LONGEST = 5000, LONGEST_KEY = 400;
    private static final int WAIT = 120;

    /** What can be connected, each saying whether it is. */
    static List<Object> offered() {
        List<Object> out = new ArrayList<>();
        Map<String, Object> mine = OnlineFiles.read(OnlineFiles.ENTRIES);
        for (Map<String, Object> d : OnlineFiles.definitions()) {
            Map<String, Object> o = new LinkedHashMap<>(d);
            o.remove(USAGE_NOTES);
            o.put(Keys.ICON, AddOns.logo(Util.str(d, "logo")));
            o.put("show_in", section(d));
            o.put("connected", mine.containsKey(Util.str(d, Keys.ID)));
            out.add(o);
        }
        return out;
    }

    private static String section(Map<String, Object> d) {
        for (ModelRole r : ModelRole.values()) if (r.id.equals(Util.str(d, Keys.ROLE))) return r.section;
        return ModelRole.OTHER.section;
    }

    static List<Map<String, Object>> entries() {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> mine = OnlineFiles.read(OnlineFiles.ENTRIES), keys = OnlineFiles.read(OnlineFiles.KEYS);
        for (Map<String, Object> d : OnlineFiles.definitions())
            if (mine.get(Util.str(d, Keys.ID)) instanceof Map<?, ?> m) out.add(out(d, Util.map(m), Util.truthy(keys, Util.str(d, Keys.ID))));
        return out;
    }

    static Map<String, Object> entry(String id) {
        for (Map<String, Object> e : entries()) if (Util.str(e, Keys.ID).equals(id)) return e;
        return null;
    }

    /** An entry as the studio and the page get it: never its key, only whether it has one. */
    private static Map<String, Object> out(Map<String, Object> d, Map<String, Object> saved, boolean hasKey) {
        Map<String, Object> e = new LinkedHashMap<>(d);
        e.put(Keys.ID, PREFIX + Util.str(d, Keys.ID));
        e.put(FROM, Util.str(d, Keys.ID));
        e.put("online", true);
        e.put(Keys.TYPE, "online");
        e.put(Keys.MODEL, modelOf(d, Util.str(saved, Keys.MODEL)));
        e.put("has_key", hasKey);
        e.put(Keys.STATUS, hasKey ? "ready" : "no key");
        e.put(Keys.ICON, AddOns.logo(Util.str(d, "logo")));
        e.put("show_in", section(d));
        UsageNotes.addOut(e, saved.get(USAGE_NOTES), String.join("\n", Util.list(d.get(USAGE_NOTES)).stream().map(String::valueOf).toList()));
        return e;
    }

    /** The asked one of a definition's models, else its first. */
    private static String modelOf(Map<String, Object> d, String asked) {
        List<Map<String, Object>> all = Util.maps(d.get(MODELS));
        for (Map<String, Object> m : all) if (Util.str(m, Keys.ID).equals(asked)) return asked;
        return all.isEmpty() ? "" : Util.str(all.get(0), Keys.ID);
    }

    static String ready(String id) {
        Map<String, Object> e = entry(id);
        return e == null ? "That online model isn't connected any more." : Util.truthy(e, "has_key") ? null : Util.str(e, Keys.NAME) + " has no key: add it on its card in Connections.";
    }

    // ------------------------------------------------------------ connecting, changing, removing
    private static String keyError(String key) {
        return key.length() > LONGEST_KEY || !key.matches("[\\x21-\\x7E]+") ? "That doesn't look like a key: paste it alone, with no spaces." : null;
    }

    static Response connect(Map<String, Object> body) {
        Map<String, Object> d = OnlineFiles.definition(Util.str(body, FROM));
        if (d == null) return Response.err(400, "Choose which online model to connect.");
        String id = Util.str(d, Keys.ID), key = Util.str(body, KEY).strip();
        if (key.isEmpty()) return Response.err(400, "Paste your key first.");
        String bad = keyError(key);
        if (bad != null) return Response.err(400, bad);
        synchronized (OnlineFiles.LOCK) {
            if (OnlineFiles.read(OnlineFiles.ENTRIES).containsKey(id)) return Response.err(409, Util.str(d, Keys.NAME) + " is already connected: open its card to change its key.");
            OnlineFiles.put(OnlineFiles.KEYS, id, key);
            OnlineFiles.put(OnlineFiles.ENTRIES, id, Util.obj(Keys.MODEL, modelOf(d, Util.str(body, Keys.MODEL)), Keys.CREATED, Util.stamp()));
        }
        return Response.ok(entry(PREFIX + id));
    }

    static Response change(String id, Map<String, Object> body) {
        synchronized (OnlineFiles.LOCK) {
            Map<String, Object> e = entry(id);
            if (e == null) return Response.err(404, "No such online model.");
            String from = Util.str(e, FROM), key = Util.str(body, KEY).strip();
            Map<String, Object> d = OnlineFiles.definition(from), saved = new LinkedHashMap<>(Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(from)));
            if (body.containsKey(USAGE_NOTES)) {
                String bad = UsageNotes.error(body);
                if (bad != null) return Response.err(400, bad);
                UsageNotes.keep(saved, body, Util.str(e, "usage_notes_default"));
            }
            if (body.containsKey(KEY)) {
                String bad = key.isEmpty() ? "Paste the new key first." : keyError(key);
                if (bad != null) return Response.err(400, bad);
                OnlineFiles.put(OnlineFiles.KEYS, from, key);
            }
            if (Util.truthy(body, Keys.MODEL)) saved.put(Keys.MODEL, modelOf(d, Util.str(body, Keys.MODEL)));
            OnlineFiles.put(OnlineFiles.ENTRIES, from, saved);
        }
        return Response.ok(entry(id));
    }

    /** Out of Connections, and its key off this computer. */
    static Response remove(String id) {
        Map<String, Object> e = entry(id);
        if (e == null) return Response.err(404, "No such online model.");
        OnlineFiles.put(OnlineFiles.KEYS, Util.str(e, FROM), null);
        OnlineFiles.put(OnlineFiles.ENTRIES, Util.str(e, FROM), null);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    // ------------------------------------------------------------ speaking
    /** Speaks a line for the pop-up, with the key typed there or the saved one: {audio: a data address}. Nothing is kept. */
    static Response tryIt(Map<String, Object> body) {
        Map<String, Object> d = OnlineFiles.definition(Util.str(body, FROM));
        if (d == null) return Response.err(400, "Choose which online model to try.");
        String typed = Util.str(body, KEY).strip(), key = typed.isEmpty() ? OnlineFiles.key(Util.str(d, Keys.ID)) : typed;
        if (key.isEmpty()) return Response.err(400, "Paste your key first.");
        String bad = typed.isEmpty() ? null : keyError(typed), style = Util.str(body, Keys.STYLE).strip();
        if (bad != null) return Response.err(400, bad);
        if (style.length() > 300) return Response.err(400, "How to say it is at most 300 characters.");
        try {
            Spoken s = say(d, modelOf(d, Util.str(body, Keys.MODEL)), key, Util.str(body, Keys.TEXT), Util.str(body, Keys.VOICE), style, WAIT);
            return s.statusCode() == 200 ? Response.ok(Util.obj(Keys.AUDIO, "data:audio/wav;base64," + Base64.getEncoder().encodeToString(s.body()))) : Response.err(502, s.error());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    /** A scene's line, asked as the studio asks any voice model: {text, voice, direction?} → a WAV, or {error} and why. */
    static HttpResponse<byte[]> speak(Map<String, Object> e, byte[] data, int timeout) throws IOException, InterruptedException {
        Map<String, Object> ask = Util.map(Json.parse(new String(data, StandardCharsets.UTF_8))), d = OnlineFiles.definition(Util.str(e, FROM));
        if (d == null) throw new IOException("That online model isn't in the app any more.");
        return say(d, modelOf(d, Util.str(e, Keys.MODEL)), OnlineFiles.key(Util.str(e, FROM)), Util.str(ask, Keys.TEXT), Util.str(ask, Keys.VOICE), Util.str(ask, Keys.DIRECTION), timeout);
    }

    private static Spoken say(Map<String, Object> d, String model, String key, String text, String voice, String style, int timeout) throws InterruptedException {
        if (text.isBlank()) return Spoken.no(400, "Write something to say.");
        if (text.length() > LONGEST) return Spoken.no(400, "That is too long for one request: at most " + LONGEST + " characters.");
        List<Object> voices = Util.list(d.get(Keys.VOICES));
        if (voice.isBlank()) voice = String.valueOf(voices.get(0));
        if (!voices.contains(voice)) return Spoken.no(400, Util.str(d, Keys.NAME) + " has no voice called “" + voice + "”: pick one of its own on the voice card.");
        if (!Util.str(d, "speaks").equals("gemini")) return Spoken.no(500, "The studio doesn't know how to ask " + Util.str(d, Keys.NAME) + ".");
        return GeminiSpeech.say(d, model, key, text.strip(), voice, style.strip(), timeout);
    }
}
