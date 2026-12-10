package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** The script inbox: AI agents write video scripts for the owner to review, change and turn into videos. */
public interface ScriptInboxService {
    /** How many scripts wait for review. */
    int count();

    /** Every script waiting, oldest first, and the folder they are in. */
    Resp list();

    /** An agent hands in a script. */
    Resp handIn(Map<String, Object> body) throws IOException;

    /** Whether a script of this file name is waiting. */
    boolean has(String name);

    Resp get(String name);

    /** The owner's changes, kept in the same file. */
    Resp change(String name, Map<String, Object> body) throws IOException;

    /** Sets a script aside (it isn't deleted). */
    Resp discard(String name) throws IOException;

    /** Makes a video from a script. */
    Resp create(String name, Map<String, Object> body) throws IOException;
}
