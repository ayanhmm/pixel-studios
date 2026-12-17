package testsupport.helpers.standins;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What the stand-in Instagram and Google saw, and how a test can make them misbehave. */
public final class Mock {
    private Mock() {}

    /** Each entry is a list whose first item says what happened ("ig publish", "yt chunk"…). */
    public static final List<List<Object>> log = Collections.synchronizedList(new ArrayList<>());
    /** The YouTube upload in progress. */
    public static final class Yt {
        public volatile long total, got;
        public volatile boolean failedOnce, failMid = true;
        public volatile int uploads;
        public volatile testsupport.helpers.JsonValue meta;
    }
    public static final Yt yt = new Yt();
    public static final Map<String, String> tokens = new ConcurrentHashMap<>();
    /**
     * ig_expired / yt_revoked: an expired Instagram token, a revoked Google sign-in. ig_slow, ig_gone, yt_bad_start,
     * bad_numbers: (code review 2026-12-08 #29–#32). ig_publish_drop: Instagram's last answer lost.
     */
    private static final Map<String, Boolean> flags = new ConcurrentHashMap<>();
    /** Openverse's picture redirected to this address ("" = not). */
    public static volatile String ovRedirect = "";

    public static boolean flag(String name) { return flags.getOrDefault(name, false); }
    public static void flag(String name, boolean on) { flags.put(name, on); }

    static void note(Object... what) { log.add(Arrays.asList(what)); }

    /** The log entries of one kind. */
    public static List<List<Object>> logged(String kind) {
        synchronized (log) {
            return log.stream().filter(x -> x.get(0).equals(kind)).toList();
        }
    }

    public static void reset() {
        log.clear();
        yt.total = 0;
        yt.got = 0;
        yt.failedOnce = false;
        yt.failMid = true;
        yt.uploads = 0;
        yt.meta = null;
    }

    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], pairs[i + 1]);
        return m;
    }
}
