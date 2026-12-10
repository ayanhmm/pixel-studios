package pixelstudios.addons.filmeditor.api;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What the editor is doing now: the progress the page asks for, and what's taken. */
public final class FilmProgress {
    private FilmProgress() {}

    public static final Map<String, Map<String, Object>> PROGRESS = new ConcurrentHashMap<>();
    /** What's exporting or saving now ("reel:<id>", "project:<id>"): taken with add (one at a time) and only removed by
     *  whoever took it (code review 2026-12-08 #13: opening the editor used to clear the guard, so two exports ran at once). */
    public static final Set<String> BUSY = ConcurrentHashMap.newKeySet();
}
