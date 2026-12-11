package pixelstudios.addons.filmeditor.api;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What the editor is doing now: the progress the page asks for, and what's taken. */
public final class FilmProgress {
    private FilmProgress() {}

    private static final Map<String, Map<String, Object>> progress = new ConcurrentHashMap<>();
    /** What's exporting or saving now ("reel:<id>", "project:<id>"): taken with claim (one at a time) and only released by
     *  whoever took it (code review 2026-12-08 #13: opening the editor used to clear the guard, so two exports ran at once). */
    private static final Set<String> busy = ConcurrentHashMap.newKeySet();
    /** The progress by key. Read-only: changed with put, putIfAbsent and remove. */
    public static final Map<String, Map<String, Object>> PROGRESS = Collections.unmodifiableMap(progress);

    public static void put(String key, Map<String, Object> now) { progress.put(key, now); }

    /** Only if there is none yet; what was there, or null. */
    public static Map<String, Object> putIfAbsent(String key, Map<String, Object> now) { return progress.putIfAbsent(key, now); }

    public static void remove(String key) { progress.remove(key); }

    /** Takes it; false when someone else has it. */
    public static boolean claim(String key) { return busy.add(key); }

    public static void release(String key) { busy.remove(key); }
}
