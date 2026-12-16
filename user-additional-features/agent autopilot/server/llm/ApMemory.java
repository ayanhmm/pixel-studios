package pixelstudios.addons.autopilot.llm;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's model memory (2026-12-16, owner): what each chat remembers about which model has seen its prompt. The chat's own
 * history stays the source of truth; this map ({@code memory} in the chat's file) only holds, per chat, records
 * {@code records[<provider/model>|<job>] = {handle, expires, fp}} (a provider's saved copy of the fixed block, usable only
 * by the model that made it), the model that answered last per job ({@code last}), and the model a chat stays on after a
 * fallback until its cooldown is over ({@code sticky[job] = {pm, retry_at}}). Values come from resources/configs/memory.json.
 */
public final class ApMemory {
    private ApMemory() {}

    /** The settings of memory.json (the add-on's shipped file, whole-file override in user-data/configs/addons/agent autopilot/). */
    public record Values(long cooldownSeconds, int keepMessages, long ttlSeconds, long deniedSeconds) {}

    public static Values config() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            Path shipped = AddOns.folder("agent-autopilot").resolve("resources").resolve("configs").resolve("memory.json");
            Path mine = Config.ud() == null ? null : Config.ud().resolve("configs").resolve("addons").resolve("agent autopilot").resolve("memory.json");
            Path use = mine != null && Files.isRegularFile(mine) ? mine : shipped;
            if (Files.isRegularFile(use)) m = U.map(Json.parse(Files.readString(use)));
        } catch (java.io.IOException | RuntimeException e) { /* the defaults below */ }
        return new Values(num(m, "sticky_cooldown_seconds", 300), (int) num(m, "switch_keep_messages", 6), num(m, "gemini_cache_ttl_seconds", 3600), num(m, "cache_denied_seconds", 3600));
    }

    private static long num(Map<String, Object> m, String k, long dflt) { return m.containsKey(k) && U.num(m, k) >= 0 ? (long) U.num(m, k) : dflt; }

    /** A provider's memory mode: none (send everything), prefix (the provider caches a steady start by itself), explicit (a saved copy: Gemini). */
    public static String mode(Map<String, Object> provider) {
        String m = U.str(provider, "memory");
        return m.equals("prefix") || (m.equals("explicit") && U.str(provider, Keys.STYLE).equals("gemini")) ? m : "none";
    }

    /** The memory mode of one model: its own (when the owner set one), else its provider's, else none. */
    public static String mode(Map<String, Object> provider, Map<String, Object> model) {
        String own = U.str(model, "memory");
        if (own.equals("none") || own.equals("prefix") || own.equals("explicit")) return mode(U.obj(Keys.STYLE, U.str(provider, Keys.STYLE), "memory", own));
        return mode(provider);
    }

    static Map<String, Object> sub(Map<String, Object> mem, String k) {
        Object o = mem.get(k);
        if (o instanceof Map<?, ?>) return U.map(o);
        Map<String, Object> n = new LinkedHashMap<>();
        mem.put(k, n);
        return n;
    }

    static String key(String pm, String job) { return pm + "|" + job; }

    /** A fingerprint of what the saved copy holds (model, standing instructions, tools): when any changes, the copy is out of date. */
    public static String fingerprint(String model, ApLlm.Ask ask) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update((model + "\n" + ask.system() + "\n" + Json.write(ask.tools())).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** The live record for this model and job whose copy still matches fp, or null (no handle, expired in 30 s, or out of date). */
    public static Map<String, Object> live(Map<String, Object> mem, String pm, String job, String fp) {
        if (mem == null) return null;
        synchronized (ApData.LOCK) {
            Map<String, Object> r = U.map(sub(mem, "records").get(key(pm, job)));
            return !U.str(r, "handle").isBlank() && U.num(r, "expires") > U.now() + 30 && fp.equals(U.str(r, "fp")) ? r : null;
        }
    }

    public static boolean denied(Map<String, Object> mem, String pm, String job) {
        synchronized (ApData.LOCK) { return U.num(U.map(sub(mem, "records").get(key(pm, job))), "denied_until") > U.now(); }
    }

    public static void remember(Map<String, Object> mem, String pm, String job, String handle, double expires, String fp) {
        synchronized (ApData.LOCK) { sub(mem, "records").put(key(pm, job), U.obj("handle", handle, "expires", expires, "fp", fp, "at", U.stamp())); }
    }

    public static void drop(Map<String, Object> mem, String pm, String job) {
        synchronized (ApData.LOCK) { sub(mem, "records").remove(key(pm, job)); }
    }

    /** The provider refuses a saved copy for this model (not offered on its plan, block too small): not asked again for a while. */
    public static void deny(Map<String, Object> mem, String pm, String job, long seconds) {
        synchronized (ApData.LOCK) { sub(mem, "records").put(key(pm, job), U.obj("denied_until", U.now() + seconds)); }
    }

    public static String last(Map<String, Object> mem, String job) { synchronized (ApData.LOCK) { return U.str(sub(mem, "last"), job); } }

    public static void setLast(Map<String, Object> mem, String job, String pm) { synchronized (ApData.LOCK) { sub(mem, "last").put(job, pm); } }

    /** The model this chat stays on for this job while the cooldown runs, or "". */
    public static String sticky(Map<String, Object> mem, String job) {
        synchronized (ApData.LOCK) {
            Map<String, Object> s = U.map(sub(mem, "sticky").get(job));
            return U.num(s, "retry_at") > U.now() ? U.str(s, "pm") : "";
        }
    }

    /** After a fallback: stay on pm until the cooldown is over (an active hold keeps its end: it isn't pushed back by each answer). */
    public static void stay(Map<String, Object> mem, String job, String pm, long cooldownSeconds) {
        synchronized (ApData.LOCK) {
            Map<String, Object> all = sub(mem, "sticky"), s = U.map(all.get(job));
            if (U.str(s, "pm").equals(pm) && U.num(s, "retry_at") > U.now()) return;
            all.put(job, U.obj("pm", pm, "retry_at", U.now() + cooldownSeconds));
        }
    }

    public static void release(Map<String, Object> mem, String job) { synchronized (ApData.LOCK) { sub(mem, "sticky").remove(job); } }

    /** A rough size of a request (characters / 4), as the chat estimates it. */
    public static long estimate(ApLlm.Ask ask) {
        long chars = ask.system().length() + Json.write(ask.tools()).length();
        for (Map<String, Object> m : ask.messages()) chars += U.str(m, Keys.TEXT).length() + Json.write(m.get("calls") == null ? "" : m.get("calls")).length() + 20;
        return chars / 4 + 50;
    }

    /**
     * The history when another model takes over: the last {@code keep} messages, starting at a step (an assistant message, so its
     * tool calls stay with their results) or an owner's message, with a short digest of the steps left out in front. The owner's
     * latest message before the cut is kept in the digest almost whole. The standing instructions (which are sent whole by the
     * caller) and the summary of the chat are not touched. Unchanged when little would be left out.
     */
    public static List<Map<String, Object>> compact(List<Map<String, Object>> msgs, int keep) {
        int cut = -1;
        for (int i = msgs.size() - keep; i > 0; i--) { String role = U.str(msgs.get(i), Keys.ROLE); if (role.equals("assistant") || role.equals("user")) { cut = i; break; } }
        if (cut < 3) return msgs;
        int lastOwner = -1;
        for (int i = 0; i < cut; i++) if (U.str(msgs.get(i), Keys.ROLE).equals("user")) lastOwner = i;
        StringBuilder d = new StringBuilder("(Earlier steps in this chat, shortened because another model took over; the studio keeps the full log:");
        for (int i = 0; i < cut; i++) {
            Map<String, Object> m = msgs.get(i);
            String role = U.str(m, Keys.ROLE);
            if (role.equals("tool")) d.append("\n- result: ").append(U.cut(U.str(m, Keys.TEXT).replaceAll("\\s+", " "), 100));
            else if (role.equals("assistant")) {
                for (Map<String, Object> k : U.maps(m.get("calls"))) d.append("\n- called ").append(U.str(k, Keys.NAME)).append(" ").append(U.cut(Json.write(k.get("args")), 80));
                if (!U.str(m, Keys.TEXT).isBlank()) d.append("\n- said: ").append(U.cut(U.str(m, Keys.TEXT).replaceAll("\\s+", " "), 100));
            } else d.append("\n- the owner: ").append(U.cut(U.str(m, Keys.TEXT).replaceAll("\\s+", " "), i == lastOwner ? 3000 : 200));
            if (d.length() > 6000) { d.append("\n- …"); break; }
        }
        d.append(")");
        List<Map<String, Object>> out = new ArrayList<>(msgs.subList(cut, msgs.size()));
        if (U.str(out.get(0), Keys.ROLE).equals("user")) {
            Map<String, Object> first = new LinkedHashMap<>(out.get(0));
            first.put(Keys.TEXT, d + "\n\n" + U.str(first, Keys.TEXT));
            out.set(0, first);
        } else out.add(0, U.obj(Keys.ROLE, "user", Keys.TEXT, d.toString()));
        return out;
    }
}
