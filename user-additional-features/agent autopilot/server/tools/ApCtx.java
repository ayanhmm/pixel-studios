package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * What tools use to call models for their own jobs, and to keep drafts. What needs the running chat (calling a model
 * and counting it, showing a picture, writing a document) is filled in by the chat ({@code chat.ApChatCtx}).
 */
public abstract class ApCtx {
    public final Map<String, Object> c;
    protected ApCtx(Map<String, Object> c) { this.c = c; }

    /** One model call for a job, counted in this chat's usage and caps. */
    public ApLlm.Answer llm(String job, ApLlm.Ask ask) { return llm(job, null, ask); }

    /** check: what's wrong with an answer, or null; a bad one goes on to the next model (2026-12-09). */
    public abstract ApLlm.Answer llm(String job, java.util.function.Function<ApLlm.Answer, String> check, ApLlm.Ask ask);

    public Map<String, Object> draft(String id) { return U.map(c.get(AutopilotKeys.DRAFTS)).get(id) == null ? null : U.map(U.map(c.get(AutopilotKeys.DRAFTS)).get(id)); }

    public String keepSnapshot(String rid, Map<String, Object> doc) {
        String id = "sn-" + U.hex(3);
        Map<String, Object> s = U.map(c.get(AutopilotKeys.SNAPSHOTS));
        s.put(id, U.obj(Keys.VIDEO, rid, Keys.DOC, doc, Keys.AT, U.stamp()));
        c.put(AutopilotKeys.SNAPSHOTS, s);
        return id;
    }

    public ApTools.Out askGuides(String question, List<Object> files) throws IOException {
        List<Object> names = files.isEmpty() ? List.of("main.md", "video-json.md", "media.md", "rules.md") : files;
        StringBuilder text = new StringBuilder();
        for (Object f : names) {
            String t = ApResources.guideText(String.valueOf(f));
            if (t != null) text.append("\n\n=== ").append(f).append(" ===\n\n").append(t);
            if (text.length() > 160_000) break;
        }
        if (text.length() == 0) return ApTools.Out.err("None of those guides exist. list_guides lists them.");
        ApLlm.Answer a = llm("reading", new ApLlm.Ask("Answer the question from these Pixel Studios guides only. Quote exact field names, routes and values. Say so when the guides don't say.\n" + U.cut(text.toString(), 160_000),
                List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, question)), List.of(), 4096));
        return ApTools.Out.ok(a.text());
    }

    /** (2026-12-10) A picture shown in the chat (a 3D object looked at from several sides). */
    public abstract void picture(String url, String caption);

    public ApTools.Out look(Map<String, Object> image, String question) {
        ApLlm.Answer a = llm("pictures", new ApLlm.Ask("Describe what you see, plainly and exactly, and answer the question.", List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, question, Keys.IMAGES, List.of(image))), List.of(), 2048));
        return ApTools.Out.ok(a.text());
    }

    public abstract ApTools.Out writeDocument(Map<String, Object> a) throws IOException;

    /** (2026-12-17) Undo what one owner message led to (this one, or the one before); where there is no chat, nothing to undo. */
    public ApTools.Out undoTurn(boolean previous) throws IOException { return ApTools.Out.err("There is nothing to undo here."); }
}
