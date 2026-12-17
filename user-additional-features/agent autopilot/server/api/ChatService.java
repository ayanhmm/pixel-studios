package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Auto-pilot's chats, as the page asks for them. Call {@link #open} before anything about one chat. */
public interface ChatService {
    /** The chats holding every word of the query (all of them for ""). */
    Resp search(String query);

    /** A new chat, started with the owner's first message. */
    Resp create(String text);

    /** Whether the chat is there; when it is, the worker is started. */
    boolean open(String id);

    /** The chat, with the log items after since. */
    Resp get(String id, long since);

    Resp delete(String id) throws IOException;

    Resp message(String id, Map<String, Object> body);

    Resp stop(String id, Map<String, Object> body);

    Resp resume(String id, Map<String, Object> body);

    /** The owner's answer to an approval card. */
    Resp answer(String id, Map<String, Object> body);

    Resp pin(String id, Map<String, Object> body);

    Resp rename(String id, Map<String, Object> body);

    /** Puts back what the chat changed. */
    Resp revert(String id, Map<String, Object> body) throws IOException;

    /** (2026-12-17) Undo what one owner message led to: body {turn?} (none: the newest one that did something). */
    Resp undo(String id, Map<String, Object> body) throws IOException;

    /** An open page takes a job, or says how it went. */
    Resp pageJob(String id, String jobId, Map<String, Object> body);
}
