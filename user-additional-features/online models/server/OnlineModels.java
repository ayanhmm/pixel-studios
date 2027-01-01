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
    static final String FROM = "from", KEY = "key", MODELS = "models", USAGE_NOTES = "usage_notes", ASKS = "asks", ACCOUNT_VOICES = "account_voices";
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
            o.put("has_shared_key", OnlineFiles.hasKey(Util.str(d, Keys.ID)));   // another of its company's models has the key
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
        Map<String, Object> mine = OnlineFiles.read(OnlineFiles.ENTRIES);
        for (Map<String, Object> d : OnlineFiles.definitions())
            if (mine.get(Util.str(d, Keys.ID)) instanceof Map<?, ?> m) out.add(out(d, Util.map(m), OnlineFiles.hasKey(Util.str(d, Keys.ID))));
        mine.forEach((from, v) -> { if (OwnModels.isOwn(from) && v instanceof Map<?, ?> m) out.add(OwnModels.out(from, Util.map(m), OnlineFiles.hasKey(from))); });   // his own, after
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
        if (saved.get(Calls.FIELDS) instanceof Map<?, ?> f) e.put("saved_fields", f);
        if (saved.get(ACCOUNT_VOICES) instanceof List<?> vs) e.put(Keys.VOICES, vs.stream().map(v -> Util.str(Util.map(v), Keys.NAME)).toList());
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
    static String keyError(String key) {
        return key.length() > LONGEST_KEY || !key.matches("[\\x21-\\x7E]+") ? "That doesn't look like a key: paste it alone, with no spaces." : null;
    }

    static Response connect(Map<String, Object> body) {
        if (body.get(OwnModels.OWN) instanceof Map<?, ?>) return OwnModels.connect(body);
        Map<String, Object> d = OnlineFiles.definition(Util.str(body, FROM));
        if (d == null) return Response.err(400, "Choose which online model to connect.");
        String id = Util.str(d, Keys.ID), key = Util.str(body, KEY).strip();
        boolean shared = key.isEmpty() && OnlineFiles.hasKey(id);   // another of the company's models already has it
        if (key.isEmpty() && !shared) return Response.err(400, "Paste your key first.");
        String bad = shared ? null : keyError(key);
        if (bad != null) return Response.err(400, bad);
        if (shared) key = OnlineFiles.key(id);
        synchronized (OnlineFiles.LOCK) {
            if (OnlineFiles.read(OnlineFiles.ENTRIES).containsKey(id)) return Response.err(409, Util.str(d, Keys.NAME) + " is already connected: open its card to change its key.");
            Map<String, Object> fields = new LinkedHashMap<>();
            String badField = fields(d, body, fields);
            if (badField != null) return Response.err(400, badField);
            Map<String, Object> saved = Util.obj(Keys.MODEL, modelOf(d, Util.str(body, Keys.MODEL)), Keys.CREATED, Util.stamp());
            if (!fields.isEmpty()) saved.put(Calls.FIELDS, fields);
            if (Util.str(d, "voices_from").equals("account")) {
                Object voices = ElevenLabsAsk.accountVoices(d, key);
                if (voices instanceof String why) return Response.err(502, why);
                saved.put(ACCOUNT_VOICES, voices);
            }
            if (!shared) OnlineFiles.putKey(id, key);
            OnlineFiles.put(OnlineFiles.ENTRIES, id, saved);
        }
        return Response.ok(entry(PREFIX + id));
    }

    /**
     * The fields a definition asks besides its key ("fields": [{id, name, pattern, hint}]), as typed, checked against their
     * patterns; why not, or null. Fields are never secret: a secret goes as the key.
     */
    static String fields(Map<String, Object> d, Map<String, Object> body, Map<String, Object> into) {
        Map<String, Object> typed = Util.map(body.get(Calls.FIELDS));
        for (Map<String, Object> f : Util.maps(d.get(Calls.FIELDS))) {
            String id = Util.str(f, Keys.ID);
            if (!typed.containsKey(id) && into.containsKey(id)) continue;
            String v = Util.str(typed, id).strip();
            if (v.isEmpty() || v.length() > 200 || !v.matches(Util.str(f, "pattern").isEmpty() ? "[\\x21-\\x7E]+" : Util.str(f, "pattern")))
                return Util.str(d, Keys.NAME) + " needs " + Util.str(f, Keys.NAME).toLowerCase(java.util.Locale.ROOT) + ": " + Util.str(f, "hint");
            into.put(id, v);
        }
        return null;
    }

    static Response change(String id, Map<String, Object> body) {
        synchronized (OnlineFiles.LOCK) {
            Map<String, Object> e = entry(id);
            if (e == null) return Response.err(404, "No such online model.");
            if (Util.truthy(e, OwnModels.OWN)) return OwnModels.change(e, body);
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
                if (Util.str(d, "voices_from").equals("account")) {
                    Object voices = ElevenLabsAsk.accountVoices(d, key);
                    if (voices instanceof String why) return Response.err(502, why);
                    saved.put(ACCOUNT_VOICES, voices);
                }
                OnlineFiles.putKey(from, key);
            }
            if (Util.truthy(body, Keys.MODEL)) saved.put(Keys.MODEL, modelOf(d, Util.str(body, Keys.MODEL)));
            if (body.get(Calls.FIELDS) instanceof Map<?, ?>) {
                Map<String, Object> fields = new LinkedHashMap<>(Util.map(saved.get(Calls.FIELDS)));
                String badField = fields(d, body, fields);
                if (badField != null) return Response.err(400, badField);
                saved.put(Calls.FIELDS, fields);
            }
            OnlineFiles.put(OnlineFiles.ENTRIES, from, saved);
        }
        return Response.ok(entry(id));
    }

    /** Out of Connections, and its key off this computer. */
    static Response remove(String id) {
        Map<String, Object> e = entry(id);
        if (e == null) return Response.err(404, "No such online model.");
        if (!OnlineFiles.keyShared(Util.str(e, FROM))) OnlineFiles.putKey(Util.str(e, FROM), null);
        OnlineFiles.put(OnlineFiles.ENTRIES, Util.str(e, FROM), null);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    // ------------------------------------------------------------ speaking
    /** Speaks a line for the pop-up, with the key typed there or the saved one: {audio: a data address}. Nothing is kept. */
    static Response tryIt(Map<String, Object> body) {
        if (body.get(OwnModels.OWN) instanceof Map<?, ?>) return OwnModels.test(body);
        Map<String, Object> d = OnlineFiles.definition(Util.str(body, FROM));
        if (d == null) return Response.err(400, "Choose which online model to try.");
        String typed = Util.str(body, KEY).strip(), key = typed.isEmpty() ? OnlineFiles.key(Util.str(d, Keys.ID)) : typed;
        if (key.isEmpty()) return Response.err(400, "Paste your key first.");
        String bad = typed.isEmpty() ? null : keyError(typed), style = Util.str(body, Keys.STYLE).strip();
        if (bad != null) return Response.err(400, bad);
        Asker asker = Askers.of(Util.str(d, ASKS));
        if (asker != null) return tryAsked(d, asker, key, body);
        if (style.length() > 300) return Response.err(400, "How to say it is at most 300 characters.");
        try {
            Answer s = say(d, modelOf(d, Util.str(body, Keys.MODEL)), key, Util.str(body, Keys.TEXT), Util.str(body, Keys.VOICE), style, WAIT);
            return s.statusCode() == 200 ? Response.ok(Util.obj(Keys.AUDIO, "data:audio/wav;base64," + Base64.getEncoder().encodeToString(s.body()))) : Response.err(502, s.error());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    /** The Test of a company's model that isn't a voice: one small request, with his fields as typed or as saved. */
    private static Response tryAsked(Map<String, Object> d, Asker asker, String key, Map<String, Object> body) {
        ModelRole role = ModelRole.of(Util.str(d, Keys.ROLE));
        Map<String, Object> saved = new LinkedHashMap<>(Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(Util.str(d, Keys.ID))));
        Map<String, Object> fields = new LinkedHashMap<>(Util.map(saved.get(Calls.FIELDS)));
        if (body.get(Calls.FIELDS) instanceof Map<?, ?>) {
            String bad = fields(d, body, fields);
            if (bad != null) return Response.err(400, bad);
        }
        saved.put(Calls.FIELDS, fields);
        String model = modelOf(d, Util.str(body, Keys.MODEL));
        try {
            return OwnTest.run(role, Util.list(d.get(Keys.VOICES)), Util.str(body, Keys.TEXT),
                    (r, data, type, headers, timeout) -> asker.ask(new Asked(d, saved, model, key, r, data, type, headers, timeout)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    /** What the studio asks of a connected one, by its role's path: its answer in the shape a model on this Mac gives. */
    static HttpResponse<byte[]> ask(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        ModelRole role = null;
        for (ModelRole r : ModelRole.values()) if (!r.path.isEmpty() && r.path.equals(path)) role = r;
        if (role == null || !role.id.equals(Util.str(e, Keys.ROLE))) throw new IOException(Util.str(e, Keys.NAME) + " can't do that.");
        if (Util.truthy(e, OwnModels.OWN)) {
            Map<String, Object> saved = Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(Util.str(e, FROM)));
            return OwnAsk.ask(saved, OnlineFiles.key(Util.str(e, FROM)), role, data, type, headers, timeout);
        }
        Map<String, Object> d = OnlineFiles.definition(Util.str(e, FROM));
        if (d == null) throw new IOException("That online model isn't in the app any more.");
        Asker asker = Askers.of(Util.str(d, ASKS));
        if (asker != null) {
            Map<String, Object> saved = Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(Util.str(e, FROM)));
            return asker.ask(new Asked(d, saved, Util.str(e, Keys.MODEL), OnlineFiles.key(Util.str(e, FROM)), role, data, type, headers, timeout));
        }
        if (role != ModelRole.VOICE) throw new IOException(Util.str(e, Keys.NAME) + " can't do that.");
        return speak(e, data, timeout, headers != null && headers.containsKey(pixelstudios.voices.VoiceMaker.FROM_QUEUE));
    }

    /** A scene's line, asked as the studio asks any voice model: {text, voice, direction?} → a WAV, or {error} and why. */
    static HttpResponse<byte[]> speak(Map<String, Object> e, byte[] data, int timeout) throws IOException, InterruptedException { return speak(e, data, timeout, false); }

    /** queued: asked from a voice line, which waits for the limit itself (2027-01-01): a refusal is said at once, with which limit. */
    static HttpResponse<byte[]> speak(Map<String, Object> e, byte[] data, int timeout, boolean queued) throws IOException, InterruptedException {
        Map<String, Object> ask = Util.map(Json.parse(new String(data, StandardCharsets.UTF_8))), d = OnlineFiles.definition(Util.str(e, FROM));
        if (d == null) throw new IOException("That online model isn't in the app any more.");
        return say(d, modelOf(d, Util.str(e, Keys.MODEL)), OnlineFiles.key(Util.str(e, FROM)), Util.str(ask, Keys.TEXT), Util.str(ask, Keys.VOICE), Util.str(ask, Keys.DIRECTION), timeout, queued);
    }

    private static Answer say(Map<String, Object> d, String model, String key, String text, String voice, String style, int timeout) throws InterruptedException { return say(d, model, key, text, voice, style, timeout, false); }

    private static Answer say(Map<String, Object> d, String model, String key, String text, String voice, String style, int timeout, boolean queued) throws InterruptedException {
        if (text.isBlank()) return Answer.no(400, "Write something to say.");
        if (text.length() > LONGEST) return Answer.no(400, "That is too long for one request: at most " + LONGEST + " characters.");
        List<Object> voices = Util.list(d.get(Keys.VOICES));
        if (voice.isBlank()) voice = String.valueOf(voices.get(0));
        if (!voices.contains(voice)) return Answer.no(400, Util.str(d, Keys.NAME) + " has no voice called “" + voice + "”: pick one of its own on the voice card.");
        if (!Util.str(d, "speaks").equals("gemini")) return Answer.no(500, "The studio doesn't know how to ask " + Util.str(d, Keys.NAME) + ".");
        return GeminiSpeech.say(d, model, key, text.strip(), voice, style.strip(), timeout, queued);
    }
}
