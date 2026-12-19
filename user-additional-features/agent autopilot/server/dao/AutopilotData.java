package pixelstudios.addons.autopilot.dao;

import pixelstudios.util.Log;
import java.util.Collections;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's own files (2026-12-08). They live in the add-on's {@code user-data/autopilot/} (owner: chats kept in the
 * add-on's user-data). A studio running on other data (a scratch copy, the tests) keeps them in that data folder's
 * {@code autopilot/} instead, so a test never touches the real ones; {@code PIXEL_STUDIOS_AUTOPILOT_DATA} names a folder.
 *
 * <p>providers.json (the owner's providers and their models; no keys), keys.json (the keys, readable only by the owner,
 * never sent to the page or written into chats or logs), settings.json (jobs, permissions, caps, paid use),
 * usage.json (per day, per model), limits.json (models resting after a limit, and limits learned from the providers),
 * chats/&lt;id&gt;.json (each chat), chats/deleted/ (deleted chats, kept).
 */
public final class AutopilotData {
    private AutopilotData() {}

    public static final Object LOCK = new Object();

    public static Path dir() {
        String env = System.getenv("PIXEL_STUDIOS_AUTOPILOT_DATA");
        if (env != null && !env.isBlank()) return Path.of(env);
        Path real = Config.app().resolve("user-data").toAbsolutePath().normalize();
        if (Config.ud().toAbsolutePath().normalize().equals(real)) return AddOns.folder("agent-autopilot").resolve("user-data").resolve("autopilot");
        return Config.ud().resolve("autopilot");
    }

    public static Map<String, Object> read(String name) {
        Path p = dir().resolve(name);
        if (!Files.isRegularFile(p)) return new LinkedHashMap<>();
        try { return Util.map(Json.parse(Files.readString(p))); }
        catch (IOException | RuntimeException e) { Log.warn("Auto-pilot: " + name + " can't be read: " + (name.startsWith("keys") ? e.getClass().getSimpleName() : e.getMessage())); return new LinkedHashMap<>(); }   // (never a key's text)
    }

    /** Atomic write; priv = only the owner may read it (the keys). */
    public static void write(String name, Map<String, Object> obj, boolean priv) { write(name, obj, priv, false); }

    /** compact: one line (the chats, which are big and saved often); otherwise pretty, for reading by hand. */
    public static void write(String name, Map<String, Object> obj, boolean priv, boolean compact) {
        Path p = dir().resolve(name);
        try {
            Files.createDirectories(p.getParent());
            Path tmp = p.resolveSibling(p.getFileName() + ".tmp-" + Util.hex(3));
            // (review 2026-12-11) the keys' file is owner-only from the moment it exists, before any key is written into it
            if (priv && tmp.getFileSystem().supportedFileAttributeViews().contains("posix"))
                Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.writeString(tmp, compact ? Json.write(obj) : Json.pretty(obj));
            if (priv) try { Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException ignored) { /* not a POSIX disk */ }
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** The owner's rules for every chat (rules.md, 2026-12-09): plain text added to what every model is told. */
    public static String rules() {
        Path p = dir().resolve("rules.md");
        try { return Files.isRegularFile(p) ? Files.readString(p) : ""; } catch (IOException e) { return ""; }
    }
    public static void saveRules(String text) {
        Path p = dir().resolve("rules.md");
        try {
            Files.createDirectories(p.getParent());
            if (text.isBlank()) { Files.deleteIfExists(p); return; }
            Path tmp = p.resolveSibling("rules.md.tmp-" + Util.hex(3));
            Files.writeString(tmp, text.strip() + "\n");
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    // ------------------------------------------------------------ providers and keys
    public static List<Map<String, Object>> providers() { return Util.maps(read("providers.json").get(AutopilotKeys.PROVIDERS)); }
    public static void saveProviders(List<Map<String, Object>> list) { write("providers.json", Util.obj(AutopilotKeys.PROVIDERS, new ArrayList<Object>(list)), false); }
    public static Map<String, Object> provider(String id) { for (Map<String, Object> p : providers()) if (Util.str(p, Keys.ID).equals(id)) return p; return null; }
    /**
     * (2026-12-09, owner: several keys per provider, as FreeLLMAPI pools them) a provider's keys: keys.json holds one text or a
     * list; they are never sent to the page, only counted. The router uses them in turn: one that hits its limit or is refused
     * rests (keyrest.json) and the next is used at once.
     */
    public static List<String> keyList(String providerId) {
        Object v = read("keys.json").get(providerId);
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) { for (Object o : l) if (!String.valueOf(o).isBlank()) out.add(String.valueOf(o).strip()); }
        else if (v != null && !String.valueOf(v).isBlank()) out.add(String.valueOf(v).strip());
        return out;
    }
    public static String key(String providerId) { List<String> l = keyList(providerId); return l.isEmpty() ? "" : l.get(0); }
    public static int keyCount(String providerId) { return keyList(providerId).size(); }
    private static void putKeys(String providerId, List<String> l) {
        synchronized (LOCK) {
            Map<String, Object> k = read("keys.json");
            if (l.isEmpty()) k.remove(providerId); else k.put(providerId, l.size() == 1 ? l.get(0) : new ArrayList<Object>(l));
            write("keys.json", k, true);
        }
    }
    public static void setKey(String providerId, String key) { putKeys(providerId, key == null || key.isBlank() ? List.of() : List.of(key.strip())); }
    public static void addKey(String providerId, String key) {
        List<String> l = new ArrayList<>(keyList(providerId));
        if (key != null && !key.isBlank() && !l.contains(key.strip())) l.add(key.strip());
        putKeys(providerId, l);
    }
    public static void removeKey(String providerId, int index) {
        List<String> l = new ArrayList<>(keyList(providerId));
        if (index >= 0 && index < l.size()) l.remove(index);
        putKeys(providerId, l);
    }
    public static boolean hasKey(String providerId) { return !key(providerId).isBlank(); }
    /** The keys to try for a call, in order: those not resting first (then the resting ones, last). Indexes into keyList. */
    public static List<Integer> keyOrder(String providerId) {
        Map<String, Object> rest = read("keyrest.json");
        List<Integer> live = new ArrayList<>(), tired = new ArrayList<>();
        for (int i = 0; i < keyCount(providerId); i++) (Util.num(rest, providerId + "#" + i) > Util.now() ? tired : live).add(i);
        live.addAll(tired);
        return live;
    }
    public static void restKey(String providerId, int index, long ms) {
        synchronized (LOCK) { Map<String, Object> rest = read("keyrest.json"); rest.put(providerId + "#" + index, Util.now() + ms / 1000.0); write("keyrest.json", rest, false); }
    }

    /** A provider is "local" (on this Mac: no key needed, never paid) when its address is 127.0.0.1 / localhost. */
    public static boolean local(Map<String, Object> p) {
        String url = Util.str(p, Keys.URL);
        if (!loopback(url)) return false;
        // TEST ONLY: PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS (comma-separated ports) makes a stand-in on this Mac count as an online,
        // payable provider. Unset (always, outside the tests) it does nothing.
        String only = System.getenv().getOrDefault(AutopilotKeys.PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS, "").strip();
        if (only.isEmpty()) return true;
        String port = url.replaceFirst("^https?://[^/:]+:?(\\d*).*$", "$1");
        return port.isEmpty() || !java.util.Arrays.asList(only.split("\\s*,\\s*")).contains(port);
    }

    /** On this Mac (http:// is allowed only here). */
    public static boolean loopback(String url) {
        String host = Util.hostOf(url);
        return host.equals("127.0.0.1") || host.equals("localhost") || host.endsWith(".localhost") || host.equals("[::1]");
    }

    /** Whether a model costs money: its price, or its provider's plan, says so (a free model of a "free + paid" provider is free). */
    public static boolean paid(Map<String, Object> provider, Map<String, Object> model) {
        if (local(provider)) return false;
        if (Util.num(model, AutopilotKeys.PRICE_IN) > 0 || Util.num(model, AutopilotKeys.PRICE_OUT) > 0) return true;
        return Util.str(provider, Keys.PLAN).equals("paid") || Util.truthy(model, AutopilotKeys.PAID);
    }

    // ------------------------------------------------------------ settings
    public static final List<String> JOBS = List.of("talking", "writing", "reading", "pictures", "summarising");
    private static final Map<String, String> jobNames = new LinkedHashMap<>();
    public static final Map<String, String> JOB_NAMES = Collections.unmodifiableMap(jobNames);
    static {
        jobNames.put(AutopilotKeys.TALKING, "Talking and planning");
        jobNames.put(AutopilotKeys.WRITING, "Writing video documents");
        jobNames.put(AutopilotKeys.READING, "Reading and checking");
        jobNames.put(AutopilotKeys.PICTURES, "Looking at pictures");
        jobNames.put(AutopilotKeys.SUMMARISING, "Summarising");
    }

    /** settings.json with every default filled in: jobs {job: ["provider/model", …]}, permissions {group or tool: allowed |
     *  ask | never}, caps {chat_tokens, day_tokens, chat_money, day_money} (0 = none), currency, paid (allowed | ask |
     *  never), paused, max_steps, max_switches, review_rounds (0–3), catalog_accuracy {on, use_at, review_at, formula}, prompts,
     *  writer_guides (gd- ids, at most 5). */
    public static Map<String, Object> settings() {
        Map<String, Object> s = read("settings.json");
        Map<String, Object> jobs = Util.map(s.get(Keys.JOBS));
        for (String j : JOBS) if (!(jobs.get(j) instanceof List<?>)) jobs.put(j, new ArrayList<>());
        s.put(Keys.JOBS, jobs);
        Map<String, Object> perm = Util.map(s.get(AutopilotKeys.PERMISSIONS));
        for (Map.Entry<String, String> e : ToolGroup.DEFAULTS.entrySet()) perm.putIfAbsent(e.getKey(), e.getValue());
        s.put(AutopilotKeys.PERMISSIONS, perm);
        Map<String, Object> caps = Util.map(s.get(Keys.CAPS));
        for (String c : List.of("chat_tokens", "day_tokens", "chat_money", "day_money")) if (!(caps.get(c) instanceof Number)) caps.put(c, 0L);
        s.put(Keys.CAPS, caps);
        if (!List.of("allowed", "ask", "never").contains(Util.str(s, AutopilotKeys.PAID))) s.put(AutopilotKeys.PAID, "ask");
        if (Util.str(s, AutopilotKeys.CURRENCY).isBlank()) s.put(AutopilotKeys.CURRENCY, "$");
        if (!(s.get(AutopilotKeys.PAUSED) instanceof Boolean)) s.put(AutopilotKeys.PAUSED, false);
        if (Util.num(s, AutopilotKeys.MAX_STEPS) < 1) s.put(AutopilotKeys.MAX_STEPS, 30L);
        if (Util.num(s, AutopilotKeys.MAX_SWITCHES) < 1) s.put(AutopilotKeys.MAX_SWITCHES, 6L);
        if (!(s.get(AutopilotKeys.REVIEW_ROUNDS) instanceof Number)) s.put(AutopilotKeys.REVIEW_ROUNDS, 0L);   // (2026-12-14) reviews of a compiled video per message: 0 = off
        Map<String, Object> acc = Util.map(s.get(AutopilotKeys.CATALOG_ACCURACY));   // (2026-12-17) accuracy scores when picking Catalog items: off by default
        if (!(acc.get(Keys.ON) instanceof Boolean)) acc.put(Keys.ON, false);
        if (!(acc.get(AutopilotKeys.USE_AT) instanceof Number)) acc.put(AutopilotKeys.USE_AT, 80L);
        if (!(acc.get(AutopilotKeys.REVIEW_AT) instanceof Number)) acc.put(AutopilotKeys.REVIEW_AT, 50L);
        if (!(acc.get("formula") instanceof String)) acc.put("formula", "");
        s.put(AutopilotKeys.CATALOG_ACCURACY, acc);
        if (!(s.get(Keys.PROMPTS) instanceof List<?>)) s.put(Keys.PROMPTS, new ArrayList<>());   // saved prompts [{name, text}]: /name in the chat
        if (!(s.get(AutopilotKeys.WRITER_GUIDES) instanceof List<?>)) s.put(AutopilotKeys.WRITER_GUIDES, new ArrayList<>());   // (2026-12-17) guides always given to the writing model
        if (!(s.get(AutopilotKeys.WORKFLOWS) instanceof Boolean)) s.put(AutopilotKeys.WORKFLOWS, false);   // (2026-12-19) Workflows: opt-in
        long at = (long) Util.num(s, AutopilotKeys.STEPS_AT_ONCE);
        if (at < 1 || at > 4) s.put(AutopilotKeys.STEPS_AT_ONCE, 2L);
        return s;
    }

    // ------------------------------------------------------------ usage (per day, per "provider/model")
    public static String today() { return LocalDate.now().toString(); }

    public static void addUsage(String pm, String job, long in, long out, double cost) {
        synchronized (LOCK) {
            Map<String, Object> u = read("usage.json");
            Map<String, Object> days = Util.map(u.get(AutopilotKeys.DAYS));
            Map<String, Object> day = Util.map(days.get(today()));
            Map<String, Object> m = Util.map(day.get(pm));
            m.put(AutopilotKeys.REQUESTS, (long) Util.num(m, AutopilotKeys.REQUESTS) + 1);
            m.put(AutopilotKeys.TOKENS_IN, (long) Util.num(m, AutopilotKeys.TOKENS_IN) + in);
            m.put(AutopilotKeys.TOKENS_OUT, (long) Util.num(m, AutopilotKeys.TOKENS_OUT) + out);
            m.put(AutopilotKeys.COST, Util.num(m, AutopilotKeys.COST) + cost);
            if (Util.str(m, Keys.FIRST).isBlank()) m.put(Keys.FIRST, Util.stamp());
            m.put(AutopilotKeys.LAST, Util.stamp());
            Map<String, Object> jobs = Util.map(m.get(Keys.JOBS));
            jobs.put(job, (long) Util.num(jobs, job) + 1);
            m.put(Keys.JOBS, jobs);
            day.put(pm, m);
            days.put(today(), day);
            List<String> keys = new ArrayList<>(days.keySet());   // keep 31 days
            keys.sort(null);
            while (keys.size() > 31) days.remove(keys.remove(0));
            u.put(AutopilotKeys.DAYS, days);
            write("usage.json", u, false);
        }
    }

    public static Map<String, Object> usageToday() { return Util.map(Util.map(read("usage.json").get(AutopilotKeys.DAYS)).get(today())); }

    public static double spentToday() { double t = 0; for (Object v : usageToday().values()) t += Util.num(Util.map(v), AutopilotKeys.COST); return t; }
    public static long tokensToday() { long t = 0; for (Object v : usageToday().values()) t += (long) (Util.num(Util.map(v), AutopilotKeys.TOKENS_IN) + Util.num(Util.map(v), AutopilotKeys.TOKENS_OUT)); return t; }
}
