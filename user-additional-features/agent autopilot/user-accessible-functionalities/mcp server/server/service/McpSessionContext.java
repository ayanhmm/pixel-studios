package pixelstudios.addons.autopilot.mcp.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * One MCP session's working space (2026-12-24): what an Auto-pilot chat keeps for its tools, kept in memory for as long
 * as the AI assistant's session lasts. Its drafts (save_draft, then check_video_document, create_video, update_video),
 * the snapshots update_video keeps, and what it made or changed. It is not an Auto-pilot chat: it isn't in the chat
 * list, isn't saved, and never calls Auto-pilot's models (the assistant on the other end is the model).
 */
public final class McpSessionContext extends AutopilotContext {
    /** How long one call waits for a studio page: assistants give up on a call after about a minute. */
    static final long WAIT_MS = 45_000;
    private volatile long used = System.currentTimeMillis();
    private final List<Map<String, Object>> seen = new ArrayList<>();

    McpSessionContext(String id) {
        super(blank(id));
    }

    private static Map<String, Object> blank(String id) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put(Keys.ID, id);
        c.put(AutopilotKeys.DRAFTS, new LinkedHashMap<String, Object>());
        c.put(AutopilotKeys.SNAPSHOTS, new LinkedHashMap<String, Object>());
        c.put(Keys.MADE, new ArrayList<Object>());
        c.put(AutopilotKeys.PAGE_JOBS, new ArrayList<Object>());
        c.put(Keys.NOTES, new ArrayList<Object>());
        return c;
    }

    public String id() { return Util.str(c, Keys.ID); }
    void touch() { used = System.currentTimeMillis(); }
    long idleMs() { return System.currentTimeMillis() - used; }

    /** Keeps a document the assistant wrote as a draft of this session; answers its id. */
    synchronized String keepDraft(Map<String, Object> doc, String replacing) {
        Map<String, Object> drafts = Util.map(c.get(AutopilotKeys.DRAFTS));
        String id = !replacing.isBlank() && drafts.containsKey(replacing) ? replacing : "dr-" + Util.hex(3);
        drafts.put(id, doc);
        c.put(AutopilotKeys.DRAFTS, drafts);
        return id;
    }

    /** Records what a tool made or changed (the session's own list, as a chat's "Made or changed"). */
    synchronized void record(Map<String, Object> made, String draftId) {
        if (made == null) return;
        Map<String, Object> m = new LinkedHashMap<>(made);
        if (!draftId.isBlank()) m.putIfAbsent(AutopilotKeys.DRAFT_ID, draftId);
        m.put(Keys.AT, Util.stamp());
        Util.list(c.get(Keys.MADE)).add(m);
    }

    @Override public AutopilotLlm.Answer llm(String job, Function<AutopilotLlm.Answer, String> check, AutopilotLlm.Ask ask) {
        throw new IllegalStateException("over MCP the studio's tools don't call Auto-pilot's models (you are the model): do this part yourself");
    }

    @Override public void picture(String url, String caption) { /* nothing to show it in: the tool's text says what it is */ }

    @Override public long waitMs() { return WAIT_MS; }

    /** (2026-12-26) The assistant sees for itself: the picture goes with the tool's answer (McpProtocol takes it with takeSeen). */
    @Override public AutopilotTools.Out look(Map<String, Object> image, String question) {
        synchronized (seen) { seen.add(image); }
        return AutopilotTools.Out.ok("The picture is with this answer: look at it yourself. " + question);
    }

    /** The pictures the last call looked at ({mime, b64}), once. */
    List<Map<String, Object>> takeSeen() { synchronized (seen) { List<Map<String, Object>> l = new ArrayList<>(seen); seen.clear(); return l; } }

    @Override public AutopilotTools.Out writeDocument(Map<String, Object> a) {
        return AutopilotTools.Out.err("Over MCP you write the video document yourself and keep it with save_draft.");
    }
}
