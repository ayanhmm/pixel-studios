package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ChatPause;
import pixelstudios.addons.autopilot.api.StopSignal;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * What tools use to call models for their own jobs, and to keep drafts. What needs the running chat (calling a model
 * and counting it, showing a picture, writing a document) is filled in by the chat ({@code chat.AutopilotChatContext}).
 */
public abstract class AutopilotContext {
    public final Map<String, Object> c;
    protected AutopilotContext(Map<String, Object> c) { this.c = c; }

    /** One model call for a job, counted in this chat's usage and caps. */
    public AutopilotLlm.Answer llm(String job, AutopilotLlm.Ask ask) { return llm(job, null, ask); }

    /** check: what's wrong with an answer, or null; a bad one goes on to the next model (2026-12-09). */
    public abstract AutopilotLlm.Answer llm(String job, java.util.function.Function<AutopilotLlm.Answer, String> check, AutopilotLlm.Ask ask);

    public Map<String, Object> draft(String id) { return Util.map(c.get(AutopilotKeys.DRAFTS)).get(id) == null ? null : Util.map(Util.map(c.get(AutopilotKeys.DRAFTS)).get(id)); }

    public String keepSnapshot(String rid, Map<String, Object> doc) {
        String id = "sn-" + Util.hex(3);
        Map<String, Object> s = Util.map(c.get(AutopilotKeys.SNAPSHOTS));
        s.put(id, Util.obj(Keys.VIDEO, rid, Keys.DOC, doc, Keys.AT, Util.stamp()));
        c.put(AutopilotKeys.SNAPSHOTS, s);
        return id;
    }

    public AutopilotTools.Out askGuides(String question, List<Object> files) throws IOException {
        List<Object> names = files.isEmpty() ? List.of("main.md", "video-json.md", "media.md", "rules.md") : files;
        StringBuilder text = new StringBuilder();
        for (Object f : names) {
            String t = AutopilotResources.guideText(String.valueOf(f));
            if (t != null) text.append("\n\n=== ").append(f).append(" ===\n\n").append(t);
            if (text.length() > 160_000) break;
        }
        if (text.length() == 0) return AutopilotTools.Out.err("None of those guides exist. list_guides lists them.");
        AutopilotLlm.Answer a = llm("reading", new AutopilotLlm.Ask("Answer the question from these Pixel Studios guides only. Quote exact field names, routes and values. Say so when the guides don't say.\n" + Util.cut(text.toString(), 160_000),
                List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, question)), List.of(), 4096));
        return AutopilotTools.Out.ok(a.text());
    }

    /** How long wait_for_page_jobs waits before it answers that they're still going. */
    public long waitMs() { return 5 * 60_000L; }

    /** (2026-12-10) A picture shown in the chat (a 3D object looked at from several sides). */
    public abstract void picture(String url, String caption);

    public AutopilotTools.Out look(Map<String, Object> image, String question) {
        AutopilotLlm.Answer a;
        try { a = llm("pictures", new AutopilotLlm.Ask("Describe what you see, plainly and exactly, and answer the question.", List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, question, Keys.IMAGES, List.of(image))), List.of(), 2048)); }
        catch (ChatPause e) { throw e; }   // it waits for the owner
        catch (IllegalStateException e) {
            if (StopSignal.stopped()) throw e;
            return AutopilotTools.Out.err(e.getMessage() + " Nothing is wrong with the picture itself: no model could look just now. Go on with the rest of the work; look again once near the end, and if that fails too, say it wasn't looked at.");
        }
        return AutopilotTools.Out.ok(a.text());
    }

    public abstract AutopilotTools.Out writeDocument(Map<String, Object> a) throws IOException;

    /** (2026-12-19) A workflow's step hands over its output; any other chat has no step to finish. */
    public AutopilotTools.Out finishStep(Map<String, Object> a) { return AutopilotTools.Out.err("finish_step is only for a workflow's step, and this chat isn't one."); }

    /** (2026-12-27) The next line for a workflow's step that reads line by line; any other chat has none. */
    public AutopilotTools.Out nextLine(Map<String, Object> a) { return AutopilotTools.Out.err("next_line is only for a workflow's step that reads line by line, and this chat isn't one."); }

    /** (2026-12-17) Undo what one owner message led to (this one, or the one before); where there is no chat, nothing to undo. */
    public AutopilotTools.Out undoTurn(boolean previous) throws IOException { return AutopilotTools.Out.err("There is nothing to undo here."); }
}
