package pixelstudios.ai;

import pixelstudios.addons.AddOns;
import pixelstudios.store.dao.ModelDao;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.MacTurn;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The one way the studio reaches a model, on this Mac or online (2026-12-13, the owner: "only common code to access any model via addon
 * should be in core"). The models themselves (their entries, starting and stopping them, their hosts, their cards in
 * Connections) are the locally hosted models add-on's ({@link AddOns.ModelHost}); here is only what every feature asks
 * of one: which models have a role, and a call to a model of that role ({@link ModelRole}).
 *
 * <p>Without the add-on there are no local models: lists are empty, a pick finds nothing, and a call says {@link #NO_MODELS}.
 */
public final class Models {
    private Models() {}

    /** The add-on's id. */
    public static final String ADDON = "locally-hosted-models";
    /** What a missing locally hosted models add-on says (2026-12-13). */
    public static final String NO_MODELS = "Locally hosted models cannot connect. Ask the administrator.";

    /** Where the models' Connections cards are (user-data/connections/local-models/): the studio's data, kept with or without the add-on. */
    public static Path dir() { return ModelDao.dir(); }

    /** What a model's Test made (a spoken sample, a cut-out picture, a rendered scene), served to the page. */
    public static Path tests() { return dir().resolve("tests"); }

    private static AddOns.ModelHost host() { return AddOns.as(ADDON, AddOns.ModelHost.class); }

    /** (2027-01-01) The add-on of models that run at a company's computers, asked the same way; its entries say "online". */
    public static final String ONLINE_ADDON = "online-models";
    private static final String ONLINE = "online";

    /** Every add-on that has models: this Mac's first. */
    private static List<AddOns.ModelHost> hosts() {
        List<AddOns.ModelHost> out = new ArrayList<>();
        for (AddOns.ModelHost h : new AddOns.ModelHost[]{host(), AddOns.as(ONLINE_ADDON, AddOns.ModelHost.class)}) if (h != null) out.add(h);
        return out;
    }

    /** The add-on that has this entry; this Mac's when none does (null without it). */
    private static AddOns.ModelHost hostOf(String id) {
        for (AddOns.ModelHost h : hosts()) if (h.entry(id) != null) return h;
        return host();
    }

    /** Whether the add-on of this Mac's models is installed. */
    public static boolean installed() { return host() != null; }

    // ------------------------------------------------------------ finding a model
    /** An entry (a copy), or null (none, or no add-on). */
    public static Map<String, Object> entry(String id) {
        if (id == null || id.isBlank()) return null;
        for (AddOns.ModelHost h : hosts()) { Map<String, Object> e = h.entry(id); if (e != null) return e; }
        return null;
    }

    /** An entry of that role, or null. */
    public static Map<String, Object> entry(String id, ModelRole role) {
        Map<String, Object> e = entry(id);
        return e != null && role.id.equals(Util.str(e, Keys.ROLE)) ? e : null;
    }

    /** Every entry of that role, in order (copies). */
    public static List<Map<String, Object>> all(ModelRole role) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOns.ModelHost h : hosts()) for (Map<String, Object> e : h.entries()) if (role.id.equals(Util.str(e, Keys.ROLE))) out.add(e);
        return out;
    }

    /** The first entry of that role on this Mac, or null. An online one is only used when it was picked: it sends words away. */
    public static Map<String, Object> first(ModelRole role) {
        for (Map<String, Object> e : all(role)) if (!Util.truthy(e, ONLINE)) return e;
        return null;
    }

    /** That entry when it has the role, else the first of the role (null when there's none). */
    public static Map<String, Object> pick(String id, ModelRole role) {
        Map<String, Object> own = entry(id, role);
        return own != null ? own : first(role);
    }

    /** Its name, or "". */
    public static String name(String id) {
        Map<String, Object> e = entry(id);
        return e == null ? "" : Util.str(e, Keys.NAME);
    }

    // ------------------------------------------------------------ asking one (outside the lock)
    /** Start it if needed and wait until it answers: null when it's up, else why not ({@link #NO_MODELS} without the add-on). */
    public static String ensure(String id) {
        AddOns.ModelHost h = hostOf(id);
        return h == null ? NO_MODELS : h.ensure(id);
    }

    /** Let go of its memory now, if nothing asks it anything: for two models that work on one thing, one after the other. */
    public static void rest(String id) { AddOns.ModelHost h = hostOf(id); if (h != null) h.rest(id); }

    /** It was just used. */
    public static void used(String id) { AddOns.ModelHost h = hostOf(id); if (h != null) h.used(id); }

    /** Its state while a job runs on it ("busy"), and after ("running"). */
    public static void status(String id, String status) { AddOns.ModelHost h = hostOf(id); if (h != null) h.status(id, status, null); }

    /** What one heavy job at a time holds (a test, a render, a call). */
    public static Object job() { AddOns.ModelHost h = host(); return h == null ? Models.class : h.job(); }

    /** Asks an entry its role's question (POST its role's address), once it's up: its answer. */
    public static HttpResponse<byte[]> ask(Map<String, Object> entry, ModelRole role, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        AddOns.ModelHost h = hostOf(Util.str(entry, Keys.ID));
        if (h == null) throw new IOException(NO_MODELS);
        return h.post(entry, role.path, data, type, headers, timeout);
    }

    /** The same, broken off (null) as soon as stop says so: the host then stops its work (the renderer kills its job). */
    public static HttpResponse<byte[]> askStoppable(Map<String, Object> entry, ModelRole role, byte[] data, String type, int timeout, BooleanSupplier stop) throws IOException, InterruptedException {
        AddOns.ModelHost h = hostOf(Util.str(entry, Keys.ID));
        if (h == null) throw new IOException(NO_MODELS);
        return h.postStoppable(entry, role.path, data, type, timeout, stop);
    }

    /** Calls a model of a role (started if needed; one heavy job at a time): its answer's bytes, or an IOException saying
     *  why not; an IllegalArgumentException when it isn't a model of that role. */
    @SuppressWarnings("try")   // the turn is held for the whole call
    public static byte[] call(String id, ModelRole role, byte[] data, String type, int timeout) throws IOException, InterruptedException {
        if (!installed()) throw new IOException(NO_MODELS);
        Map<String, Object> e = entry(id, role);
        if (e == null) throw new IllegalArgumentException("That isn't a locally hosted " + role.id + " model.");
        // (2026-12-29) one turn on this Mac: a queue's step lets more urgent work go first (voices, scenes and builds,
        // background removal, then painting); other work is counted while it waits and works, so a queue knows to wait
        boolean inside = Thread.holdsLock(job());
        MacTurn.Hold step = null, mark = null;
        try {
            if (!inside) step = MacTurn.queueStep(level(role), () -> false);
            if (!inside && !MacTurn.isQueue()) mark = MacTurn.waiting(level(role));
            synchronized (job()) {
                if (mark != null) { mark.close(); mark = MacTurn.working(level(role)); }
                String bad = ensure(id);
                if (bad != null) throw new IOException(bad);
                status(id, "busy");
                try {
                    HttpResponse<byte[]> r = ask(e, role, data, type, Map.of(), timeout);
                    used(id);
                    if (r.statusCode() != 200) throw new IOException(Util.str(e, Keys.NAME) + ": " + errorText(r));
                    return r.body();
                } finally {
                    status(id, "running");
                }
            }
        } finally {
            if (mark != null) mark.close();
            if (step != null) step.close();
        }
    }

    /** A role's place in the one turn on this Mac ({@link MacTurn}): voices first, painting last. */
    public static int level(ModelRole role) {
        return switch (role) {
            case VOICE, TIMING -> MacTurn.VOICES;
            case RENDER -> MacTurn.SCENES;
            case IMAGE -> MacTurn.PAINTING;
            default -> MacTurn.CUTOUT;   // background removal, scoring, music, the rest
        };
    }

    /** "it answered 500: …" for a refused answer. */
    public static String errorText(HttpResponse<byte[]> r) {
        String t = new String(r.body(), StandardCharsets.UTF_8);
        return "it answered " + r.statusCode() + (t.isBlank() ? "" : ": " + t.substring(0, Math.min(300, t.length())));
    }

    // ------------------------------------------------------------ for the rest of the studio
    /** The entries that make something, as sites of their Connections kind (none without the add-on). */
    public static Map<String, Map<String, Object>> asSites() { AddOns.ModelHost h = host(); return h == null ? Map.of() : h.asSites(); }

    /** The entries as the page gets them, this Mac's first (an empty list without the add-ons). */
    public static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (AddOns.ModelHost h : hosts()) out.addAll(h.list());
        return out;
    }

    /** Read the entries again (one came back from Recently deleted). */
    /** (2027-01-02, the owner: "messages that name a model… take the names from the models really offered for that job")
     *  " (goonj, Kokoro)": the models that come with the app for this role, for a message; empty when none are offered. */
    public static String offered(ModelRole role) {
        AddOns.ModelHost h = host();
        List<String> names = h == null ? List.of() : h.offered(role.id);
        return names.isEmpty() ? "" : " (" + String.join(", ", names) + ")";
    }

    /** Every role's offered models (role id → short names), for the page's messages. */
    public static Map<String, List<String>> offeredAll() {
        AddOns.ModelHost h = host();
        Map<String, List<String>> out = new java.util.LinkedHashMap<>();
        if (h != null) for (ModelRole r : ModelRole.values()) { List<String> n = h.offered(r.id); if (!n.isEmpty()) out.put(r.id, n); }
        return out;
    }

    public static void reload() { AddOns.ModelHost h = host(); if (h != null) h.reload(); }
}
