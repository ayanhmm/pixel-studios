package pixelstudios.videos.api;

import pixelstudios.http.Resp;

/** The checks of a compiled video that need no model (loudness, voice and music, dead air, black or still picture). Called outside Store.LOCK. */
public interface FinishedCheckService {
    /** What was found for the video's compiled video: {state: none | running | done | failed, built, stale, on, findings, measured}. */
    Resp get(String rid);

    /** Measures the compiled video now, whatever the video's setting (the page's Check now, and Auto-pilot). wait: answers when done. */
    Resp run(String rid, boolean wait);

    /** Pictures from the compiled video at these moments (at most 6), side by side in one JPEG: {mime, b64, at}. */
    Resp frames(String rid, java.util.List<Double> at, int height);
}
