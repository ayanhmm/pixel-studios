package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** Auto-pilot's chats, as the page asks for them. Call {@link #open} before anything about one chat. */
public interface ChatService {
    /** The chats holding every word of the query (all of them for ""). */
    Response search(String query);

    /** A new chat, started with the owner's first message. */
    Response create(String text);

    /** Whether the chat is there; when it is, the worker is started. */
    boolean open(String id);

    /** The chat, with the log items after since. */
    Response get(String id, long since);

    Response delete(String id) throws IOException;

    Response message(String id, Map<String, Object> body);

    Response stop(String id, Map<String, Object> body);

    Response resume(String id, Map<String, Object> body);

    /** The owner's answer to an approval card. */
    Response answer(String id, Map<String, Object> body);

    Response pin(String id, Map<String, Object> body);

    Response rename(String id, Map<String, Object> body);

    /** Puts back what the chat changed. */
    Response revert(String id, Map<String, Object> body) throws IOException;

    /** (2026-12-17) Undo what one owner message led to: body {turn?} (none: the newest one that did something). */
    Response undo(String id, Map<String, Object> body) throws IOException;

    /** An open page takes a job, or says how it went. */
    /** Is there a chat, or an MCP session, with this id that may have asked a page for work. */
    boolean asks(String id);

    Response pageJob(String id, String jobId, Map<String, Object> body);
}
