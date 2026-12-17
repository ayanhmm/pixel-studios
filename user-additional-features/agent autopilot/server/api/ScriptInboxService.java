package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** The script inbox: AI agents write video scripts for the owner to review, change and turn into videos. */
public interface ScriptInboxService {
    /** How many scripts wait for review. */
    int count();

    /** Every script waiting, oldest first, and the folder they are in. */
    Response list();

    /** An agent hands in a script. */
    Response handIn(Map<String, Object> body) throws IOException;

    /** Whether a script of this file name is waiting. */
    boolean has(String name);

    Response get(String name);

    /** The owner's changes, kept in the same file. */
    Response change(String name, Map<String, Object> body) throws IOException;

    /** Sets a script aside (it isn't deleted). */
    Response discard(String name) throws IOException;

    /** Makes a video from a script. */
    Response create(String name, Map<String, Object> body) throws IOException;
}
