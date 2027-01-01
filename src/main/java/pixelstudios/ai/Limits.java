package pixelstudios.ai;

import pixelstudios.store.StoreFiles;
import pixelstudios.util.Clock;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How fast a connection may be asked (2027-01-01, the owner: "Limits he can edit"). Each connection's config gives the
 * defaults ({@code limits}: {@code per_minute}, {@code resets} {time, zone}, {@code shared_with}); his own changes are kept
 * in {@code user-data/settings/limits.json}, win over the config, survive updates and count at once, also for work
 * already waiting. With no limit set, a connection is asked one request at a time and no faster.
 *
 * <p>Daily requests are never counted: the service's own answer says when its limit is reached ("Don't count my daily
 * requests: go by what the service answers"). A refusal for the minute is waited out and the request asked again, and a
 * lower number is suggested; his number is never changed here ("Never change my number by yourself").
 */
public final class Limits {
    private Limits() {}

    public static final String PER_MINUTE = "per_minute", AT_DAILY = "at_daily", RESETS = "resets", TIME = "time", ZONE = "zone",
            SHARED_WITH = "shared_with", WAIT = "wait", STOP = "stop", LIMITS = "limits", LIMITS_AT = "limits_at";
    private static final Object FILE = new Object();
    /** When a bucket (a connection and those it shares with) last sent, and until when it holds back after a refusal. */
    private static final Map<String, Long> SENT = new ConcurrentHashMap<>(), HOLD = new ConcurrentHashMap<>();
    /** The number a refusal suggests, by connection: shown beside his own, never put in its place. */
    private static final Map<String, Map<String, Object>> REFUSED = new ConcurrentHashMap<>();

    static Path file() { return pixelstudios.store.dao.ModelDao.limitsFile(); }

    /** What the connection's own config says ({} when nothing). */
    public static Map<String, Object> defaults(Map<String, Object> entry) { return entry == null ? Map.of() : Util.map(entry.get(LIMITS)); }

    /** His own changes for one connection ({} when none). */
    public static Map<String, Object> own(String conn) {
        synchronized (FILE) { return new LinkedHashMap<>(Util.map(StoreFiles.readJson(file(), Map.of()).get(conn))); }
    }

    /** The limits that count now: his own over the config's. */
    public static Map<String, Object> effective(String conn, Map<String, Object> entry) {
        Map<String, Object> out = new LinkedHashMap<>(defaults(entry));
        Map<String, Object> mine = own(conn);
        for (var kv : mine.entrySet()) if (kv.getValue() != null) out.put(kv.getKey(), kv.getValue());
        if (!(out.get(RESETS) instanceof Map<?, ?>)) out.remove(RESETS);
        return out;
    }

    /** Requests a minute, or 0 for none set (one at a time). */
    public static double perMinute(Map<String, Object> lim) { double n = Util.num(lim, PER_MINUTE); return n > 0 ? n : 0; }

    /** "wait" (carry on after the reset) or "stop" (pause and tell him). */
    public static String atDaily(Map<String, Object> lim) { return Util.str(lim, AT_DAILY).equals(STOP) ? STOP : WAIT; }

    // ------------------------------------------------------------ his changes

    /** Checks and keeps his changes; null, or why not. Numbers, a time (HH:mm), a zone Java knows, other connections' ids. */
    public static String save(String conn, Map<String, Object> body) {
        Map<String, Object> keep = new LinkedHashMap<>();
        if (body.containsKey(PER_MINUTE) && body.get(PER_MINUTE) != null) {
            if (!(body.get(PER_MINUTE) instanceof Number n) || n.doubleValue() <= 0 || n.doubleValue() > 100_000) return "Requests a minute is a number above 0.";
            keep.put(PER_MINUTE, n.doubleValue());
        }
        if (body.containsKey(AT_DAILY) && body.get(AT_DAILY) != null) {
            String a = Util.str(body, AT_DAILY);
            if (!a.equals(WAIT) && !a.equals(STOP)) return "At the daily limit: wait and carry on, or stop and tell you.";
            keep.put(AT_DAILY, a);
        }
        if (body.get(RESETS) instanceof Map<?, ?> r) {
            Map<String, Object> rs = Util.map(r);
            String t = Util.str(rs, TIME), z = Util.str(rs, ZONE);
            try { LocalTime.parse(t); } catch (RuntimeException e) { return "The daily reset time looks like 00:00."; }
            try { ZoneId.of(z); } catch (RuntimeException e) { return "That time zone isn't one the studio knows (for example America/Los_Angeles)."; }
            keep.put(RESETS, Util.obj(TIME, t, ZONE, z));
        }
        if (body.get(SHARED_WITH) instanceof List<?> l) {
            List<Object> ids = new ArrayList<>();
            for (Object o : l) {
                String s = String.valueOf(o).strip();
                if (s.isEmpty() || s.equals(conn) || ids.contains(s)) continue;
                Map<String, Object> other = Models.entry(s);
                if (other == null || !Util.truthy(other, "online")) return "“" + s + "” isn't one of your online connections.";
                ids.add(s);
            }
            keep.put(SHARED_WITH, ids);
        }
        synchronized (FILE) {
            Map<String, Object> all = new LinkedHashMap<>(StoreFiles.readJson(file(), Map.of()));
            all.remove("_v"); all.remove("_at");
            if (keep.isEmpty()) all.remove(conn); else all.put(conn, keep);
            StoreFiles.writeJson(file(), all);
        }
        REFUSED.remove(conn);
        Clock.nudge();   // waiting work looks again at once
        return null;
    }

    /** Back to the config's. */
    public static void reset(String conn) { save(conn, Map.of()); }

    /** The Limits box: the config's, his own, what counts, the next daily reset (ms), and a suggestion after a refusal. */
    public static Map<String, Object> view(String conn, Map<String, Object> entry) {
        Map<String, Object> eff = effective(conn, entry);
        Map<String, Object> out = Util.obj("default", defaults(entry), "own", own(conn), "effective", eff, LIMITS_AT, entry == null ? "" : Util.str(entry, LIMITS_AT));
        long next = nextReset(eff, Clock.now());
        if (next > 0) out.put("next_reset_ms", next);
        Map<String, Object> r = REFUSED.get(conn);
        if (r != null) out.put("refused", r);
        return out;
    }

    // ------------------------------------------------------------ asking

    /** The connections that share one limit with this one (itself included, those it names and those naming it), sorted. */
    static TreeSet<String> bucket(String conn, Map<String, Object> lim) {
        TreeSet<String> b = new TreeSet<>();
        b.add(conn);
        for (Object o : Util.list(lim.get(SHARED_WITH))) b.add(String.valueOf(o));
        synchronized (FILE) {
            for (var kv : StoreFiles.readJson(file(), Map.of()).entrySet())
                if (kv.getValue() instanceof Map<?, ?> m && Util.list(Util.map(m).get(SHARED_WITH)).contains(conn)) b.add(kv.getKey());
        }
        return b;
    }

    /** The slowest number of a bucket (each connection's own), or 0 when none is set. */
    static double bucketPerMinute(TreeSet<String> b, String conn, Map<String, Object> lim) {
        double n = perMinute(lim);
        for (String o : b) {
            if (o.equals(conn)) continue;
            double m = perMinute(effective(o, Models.entry(o)));
            if (m > 0 && (n == 0 || m < n)) n = m;
        }
        return n;
    }

    /** Waits for this connection's turn (its number a minute, shared ones counted together; after a refusal, its wait), then
     *  counts the request as sent. His changes count while it waits. False when stop() ended the wait. */
    public static boolean before(String conn, Map<String, Object> entry, BooleanSupplier stop) throws InterruptedException {
        String key = String.join("+", bucket(conn, effective(conn, entry)));
        boolean ok = Clock.waitUntil(() -> {
            Map<String, Object> lim = effective(conn, entry);
            String k = String.join("+", bucket(conn, lim));
            double n = bucketPerMinute(bucket(conn, lim), conn, lim);
            long gap = n > 0 ? (long) Math.ceil(60_000 / n) : 0;
            return Math.max(SENT.getOrDefault(k, 0L) + gap, HOLD.getOrDefault(k, 0L));
        }, stop);
        if (ok) SENT.put(String.join("+", bucket(conn, effective(conn, entry))), Clock.now());
        else SENT.putIfAbsent(key, 0L);
        return ok;
    }

    /** When this connection's next waiting request may go (ms): its gap after the last one, or a hold after a refusal. */
    public static long nextAt(String conn, Map<String, Object> entry) {
        Map<String, Object> lim = effective(conn, entry);
        TreeSet<String> b = bucket(conn, lim);
        String k = String.join("+", b);
        double n = bucketPerMinute(b, conn, lim);
        long gap = n > 0 ? (long) Math.ceil(60_000 / n) : 0;
        return Math.max(SENT.getOrDefault(k, 0L) + gap, HOLD.getOrDefault(k, 0L));
    }

    /** A request sent without waiting (one scene's own Make voice): counted, so waiting work keeps its distance. */
    public static void sent(String conn, Map<String, Object> entry) { SENT.put(String.join("+", bucket(conn, effective(conn, entry))), Clock.now()); }

    /** A refusal for being too fast or too many: for the day (daily), or for a while (waitMs). */
    public record Refusal(boolean daily, long waitMs, String said) {}

    private static final Pattern DAY = Pattern.compile("(?i)(per[ _-]?day|perday|daily quota|requests per day|\\bRPD\\b|daily limit)");
    private static final Pattern RETRY = Pattern.compile("(?i)retry(?: in |[ _-]?after\"?\\s*:?\\s*\"?|Delay\"?\\s*:\\s*\"?)([0-9.]+)\\s*s?");

    /** Whether an answer is a refusal for the limit (429), and which: the answer's own "limit" (an online model says "day" or
     *  "minute") first, else what the service said. Null for any other answer. */
    public static Refusal refusal(HttpResponse<byte[]> r) {
        if (r == null || r.statusCode() != 429) return null;
        String text = new String(r.body() == null ? new byte[0] : r.body(), StandardCharsets.UTF_8);
        Map<String, Object> body = Map.of();
        try { if (Json.parse(text) instanceof Map<?, ?> m) body = Util.map(m); } catch (RuntimeException e) { /* not JSON */ }
        String scope = Util.str(body, "limit"), said = Util.str(body, "error").isEmpty() ? Util.cut(text, 300) : Util.str(body, "error");
        boolean daily = scope.isEmpty() ? DAY.matcher(text).find() : scope.equals("day");
        long wait = (long) (Util.num(body, "retry_s") * 1000);
        if (wait <= 0) {
            String after = r.headers().firstValue("Retry-After").orElse("");
            if (after.matches("[0-9]+")) wait = Long.parseLong(after) * 1000;
        }
        if (wait <= 0) { Matcher m = RETRY.matcher(text); if (m.find()) try { wait = (long) (Double.parseDouble(m.group(1)) * 1000); } catch (NumberFormatException e) { /* none */ } }
        if (wait <= 0) wait = 60_000;
        return new Refusal(daily, wait, said);
    }

    /** A refusal for the minute: the bucket holds back for its wait, and a lower number is suggested beside his. */
    public static void refusedForMinute(String conn, Map<String, Object> entry, Refusal f) {
        Map<String, Object> lim = effective(conn, entry);
        HOLD.merge(String.join("+", bucket(conn, lim)), Clock.now() + f.waitMs(), Math::max);
        double n = perMinute(lim);
        Map<String, Object> said = Util.obj("at_ms", Clock.now(), "at", n, "said", Util.cut(f.said(), 200));
        if (n > 1) said.put("suggest", Math.max(1, Math.floor(n * 2 / 3)));
        REFUSED.put(conn, said);
    }

    /** The next daily reset after this moment, by the limits' time and zone (ms), or 0 when no reset is set. */
    public static long nextReset(Map<String, Object> lim, long after) {
        Map<String, Object> r = Util.map(lim.get(RESETS));
        if (r.isEmpty()) return 0;
        try {
            ZoneId z = ZoneId.of(Util.str(r, ZONE));
            LocalTime t = LocalTime.parse(Util.str(r, TIME));
            ZonedDateTime now = Instant.ofEpochMilli(after).atZone(z), at = now.with(t);
            if (!at.isAfter(now)) at = at.plusDays(1);
            return at.toInstant().toEpochMilli();
        } catch (RuntimeException e) { return 0; }
    }

    /** When work stopped by a daily limit (at since) may go on: the next reset, or an hour on when none is set. */
    public static long dailyResume(String conn, Map<String, Object> entry, long since) {
        long n = nextReset(effective(conn, entry), since);
        return n > 0 ? n : since + 3_600_000L;
    }
}
