package pixelstudios.addons.onlinemodels;

import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.connections.UsageNotes;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Any other online model" (2027-01-01, the owner): one he adds himself, at a web address, with his key. Saved in entries.json as
 * own-&lt;hex&gt; {own, name, role, address, model, format, voices?}; its key is the connection online-models/own-&lt;hex&gt;. The key
 * belongs to the address: changing the address needs the key again, so a key is never sent somewhere it wasn't typed for.
 */
final class OwnModels {
    private OwnModels() {}

    static final String OWN = "own", OWN_PREFIX = "own-";
    /** What a scorer or background remover works on, as a model on this Mac says it. */
    static final String MEDIA = "media";
    private static final List<String> MEDIA_WORDS = List.of("image", "video", "audio");
    static final int LONGEST_NAME = 60, LONGEST_MODEL = 200, LONGEST_ADDRESS = 300, MOST_VOICES = 60;

    private static volatile Map<String, Object> config;

    /** Its request formats and the names of the roles (resources/configs/request-formats.json), read once. */
    private static Map<String, Object> config() {
        if (config == null) {
            try { config = Util.map(Json.parse(Files.readString(AddOns.folder(OnlineFiles.ADDON).resolve("resources/configs/request-formats.json")))); }
            catch (IOException | RuntimeException e) { Log.warn("Online models: request-formats.json can't be read: " + e.getMessage()); config = Map.of(); }
        }
        return config;
    }

    static List<Map<String, Object>> formats() { return Util.maps(config().get("formats")); }

    static boolean formatDoes(String format, ModelRole role) {
        for (Map<String, Object> f : formats()) if (Util.str(f, Keys.ID).equals(format)) return Util.list(f.get("roles")).contains(role.id);
        return false;
    }

    static boolean isOwn(String from) { return from.startsWith(OWN_PREFIX); }

    /** What the form needs: the formats, and which roles can be asked at all. */
    static Map<String, Object> offered() {
        List<Object> roles = new ArrayList<>();
        for (Map<String, Object> r : Util.maps(config().get("roles"))) {
            ModelRole role = ModelRole.of(Util.str(r, Keys.ID));
            if (role != null && !role.path.isEmpty()) roles.add(Util.obj(Keys.ID, role.id, Keys.NAME, Util.str(r, Keys.NAME), "show_in", role.section));
        }
        return Util.obj("formats", formats(), "roles", roles);
    }

    /** An own entry as the studio and the page get it. */
    static Map<String, Object> out(String from, Map<String, Object> saved, boolean hasKey) {
        Map<String, Object> e = new LinkedHashMap<>();
        for (String k : List.of(Keys.NAME, Keys.ROLE, Keys.ADDRESS, Keys.MODEL, Keys.FORMAT)) e.put(k, Util.str(saved, k));
        e.put(Keys.ID, OnlineModels.PREFIX + from);
        e.put(OnlineModels.FROM, from);
        e.put(OWN, true);
        e.put("online", true);
        e.put(Keys.TYPE, "online");
        e.put("company", host(Util.str(saved, Keys.ADDRESS)));
        e.put("about", "Your own online model at " + host(Util.str(saved, Keys.ADDRESS)));
        e.put(Keys.VOICES, Util.list(saved.get(Keys.VOICES)));
        if (saved.get(MEDIA) != null) e.put(MEDIA, saved.get(MEDIA));
        e.put("acting", Util.obj("directions", true, "takes_speed", false));
        e.put("has_key", hasKey);
        e.put(Keys.STATUS, hasKey ? "ready" : "no key");
        e.put(Keys.ICON, "");
        e.put("show_in", ModelRole.sectionOf(Util.str(saved, Keys.ROLE)));
        e.put("privacy", "What it is asked is sent to " + host(Util.str(saved, Keys.ADDRESS)) + ", with your key. What that company does with it is up to its own terms.");
        e.put("money", "Its price is the company's: the studio doesn't count requests.");
        UsageNotes.addOut(e, saved.get(OnlineModels.USAGE_NOTES), "Your own online model. What it is asked goes to " + host(Util.str(saved, Keys.ADDRESS)) + ".");
        return e;
    }

    static String host(String address) {
        try { String h = URI.create(address).getHost(); return h == null ? address : h; } catch (RuntimeException e) { return address; }
    }

    /** The fields of the form, checked: the saved shape, or why not (IllegalArgumentException). */
    static Map<String, Object> checked(Map<String, Object> b, Map<String, Object> was) {
        Map<String, Object> o = new LinkedHashMap<>(was);
        for (String k : List.of(Keys.NAME, Keys.ROLE, Keys.ADDRESS, Keys.MODEL, Keys.FORMAT)) if (b.containsKey(k)) o.put(k, Util.str(b, k).strip());
        if (b.containsKey(Keys.VOICES)) o.put(Keys.VOICES, voices(b.get(Keys.VOICES)));
        if (b.containsKey(MEDIA)) o.put(MEDIA, Util.list(b.get(MEDIA)).stream().map(String::valueOf).filter(MEDIA_WORDS::contains).distinct().toList());
        String name = Util.str(o, Keys.NAME), model = Util.str(o, Keys.MODEL);
        if (name.isEmpty() || name.length() > LONGEST_NAME) throw new IllegalArgumentException("Give it a name of 1 to " + LONGEST_NAME + " characters.");
        ModelRole role = ModelRole.of(Util.str(o, Keys.ROLE));
        if (role == null || role.path.isEmpty()) throw new IllegalArgumentException("Choose what it does.");
        String bad = addressError(Util.str(o, Keys.ADDRESS));
        if (bad != null) throw new IllegalArgumentException(bad);
        o.put(Keys.ADDRESS, Util.str(o, Keys.ADDRESS).replaceAll("/+$", ""));
        if (model.length() > LONGEST_MODEL || !model.matches("[\\x21-\\x7E]*")) throw new IllegalArgumentException("A model name is at most " + LONGEST_MODEL + " characters, with no spaces.");
        if (!formatDoes(Util.str(o, Keys.FORMAT), role)) throw new IllegalArgumentException("Choose a request format that can do that.");
        if (role == ModelRole.VOICE && Util.list(o.get(Keys.VOICES)).isEmpty()) throw new IllegalArgumentException("Name at least one of its voices.");
        if (role != ModelRole.VOICE) o.remove(Keys.VOICES);
        if (role == ModelRole.SCORE || role == ModelRole.CUTOUT) { if (Util.list(o.get(MEDIA)).isEmpty()) o.put(MEDIA, List.of("image")); } else o.remove(MEDIA);
        o.put(OWN, true);
        return o;
    }

    private static List<Object> voices(Object v) {
        List<Object> out = new ArrayList<>();
        for (String s : (v instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(String.valueOf(v == null ? "" : v).split(","))))
            if (!s.isBlank() && s.strip().length() <= 60 && !out.contains(s.strip()) && out.size() < MOST_VOICES) out.add(s.strip());
        return out;
    }

    /** An https address (or http on this computer only, where a key never leaves it), or why not. */
    static String addressError(String a) {
        if (a.isEmpty()) return "Type its web address.";
        if (a.length() > LONGEST_ADDRESS) return "That address is too long.";
        try {
            URI u = new URI(a);
            String scheme = String.valueOf(u.getScheme()).toLowerCase(Locale.ROOT), host = u.getHost();
            if (host == null || u.getUserInfo() != null || u.getQuery() != null || u.getFragment() != null) return "Type the address alone, like https://api.example.com/v1, with no name, password, ? or # in it.";
            boolean here = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
            if (!scheme.equals("https") && !(scheme.equals("http") && here)) return "The address must start with https://, so your key is sent safely.";
            return null;
        } catch (java.net.URISyntaxException e) { return "That isn't a web address."; }
    }

    // ------------------------------------------------------------ adding, testing, changing
    static Response connect(Map<String, Object> body) {
        Map<String, Object> o;
        try { o = checked(Util.map(body.get(OWN)), Map.of()); } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        String key = Util.str(body, OnlineModels.KEY).strip(), bad = key.isEmpty() ? "Paste your key first." : OnlineModels.keyError(key);
        if (bad != null) return Response.err(400, bad);
        String from = OWN_PREFIX + Util.hex(6);
        synchronized (OnlineFiles.LOCK) {
            for (Object v : OnlineFiles.read(OnlineFiles.ENTRIES).values())
                if (Util.map(v).get(OWN) != null && Util.str(Util.map(v), Keys.NAME).equalsIgnoreCase(Util.str(o, Keys.NAME))) return Response.err(409, "There is already one called “" + Util.str(o, Keys.NAME) + "”: give this one another name.");
            o.put(Keys.CREATED, Util.stamp());
            OnlineFiles.putKey(from, key);
            OnlineFiles.put(OnlineFiles.ENTRIES, from, o);
        }
        return Response.ok(OnlineModels.entry(OnlineModels.PREFIX + from));
    }

    /** Its card's Settings: the address changes only with a new key, typed with it. */
    static Response change(Map<String, Object> e, Map<String, Object> body) {
        String from = Util.str(e, OnlineModels.FROM), key = Util.str(body, OnlineModels.KEY).strip();
        synchronized (OnlineFiles.LOCK) {
            Map<String, Object> saved = new LinkedHashMap<>(Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(from))), o;
            try { o = checked(body, saved); } catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
            boolean moved = !Util.str(o, Keys.ADDRESS).equals(Util.str(saved, Keys.ADDRESS));
            if (moved && key.isEmpty()) return Response.err(400, "The address changed: paste the key again, so it only goes where you typed it.");
            if (body.containsKey(OnlineModels.KEY)) {
                String bad = key.isEmpty() ? "Paste the new key first." : OnlineModels.keyError(key);
                if (bad != null) return Response.err(400, bad);
            }
            if (body.containsKey(OnlineModels.USAGE_NOTES)) {
                String bad = UsageNotes.error(body);
                if (bad != null) return Response.err(400, bad);
                UsageNotes.keep(o, body, Util.str(e, "usage_notes_default"));
            }
            if (!key.isEmpty()) OnlineFiles.putKey(from, key);
            OnlineFiles.put(OnlineFiles.ENTRIES, from, o);
        }
        return Response.ok(OnlineModels.entry(Util.str(e, Keys.ID)));
    }

    /** Test before Add, and on its card: a small request of its role, with the key typed (or, on its card, the saved one when the
     *  address is the saved one). Nothing is kept. */
    static Response test(Map<String, Object> body) {
        Map<String, Object> was = Map.of();
        String id = Util.str(body, Keys.ID), typed = Util.str(body, OnlineModels.KEY).strip(), key = typed;
        Map<String, Object> e = id.isEmpty() ? null : OnlineModels.entry(id);
        if (!id.isEmpty() && (e == null || !Util.truthy(e, OWN))) return Response.err(404, "No such online model.");
        if (e != null) was = Util.map(OnlineFiles.read(OnlineFiles.ENTRIES).get(Util.str(e, OnlineModels.FROM)));
        Map<String, Object> o;
        try { o = checked(Util.map(body.get(OWN)), was); } catch (IllegalArgumentException x) { return Response.err(400, x.getMessage()); }
        if (key.isEmpty() && e != null) {
            if (!Util.str(o, Keys.ADDRESS).equals(Util.str(was, Keys.ADDRESS))) return Response.err(400, "The address changed: paste the key again, so it only goes where you typed it.");
            key = OnlineFiles.key(Util.str(e, OnlineModels.FROM));
        }
        String bad = key.isEmpty() ? "Paste your key first." : typed.isEmpty() ? null : OnlineModels.keyError(typed);
        if (bad != null) return Response.err(400, bad);
        try { return OwnTest.run(o, key, Util.str(body, Keys.TEXT)); }
        catch (InterruptedException x) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
    }
}
