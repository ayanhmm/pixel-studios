package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.autopilot.chat.ApWriteDocument;
import pixelstudios.addons.autopilot.tools.ApResources;
import pixelstudios.util.U;
import static pixelstudios.addons.autopilot.ApTools.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApResources.*;
import static pixelstudios.addons.autopilot.tools.ApDocFixes.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Auto-pilot's chats (2026-12-08, Ayan). The loop runs on the studio's server, not in the page, so it keeps going when
 * the tab closes and keys never reach the browser: the owner's message → the Talking and planning model (with the
 * tools not set to never) → each tool it asks for (allowed: run; ask: a card in the chat waits for Allow once / Allow
 * for this chat / Deny; never: refused) → again, until it answers without tools. One chat works at a time (a queue).
 *
 * <p>A chat file (chats/&lt;id&gt;.json) holds: title, state (idle | working | waiting | done | stopped | failed), status,
 * messages (for the model, neutral form, see ApLlm), summary (of older messages, written by the Summarising job), log
 * (what the page shows, numbered), approvals, pending (tool calls not run yet), allow (tools allowed for this chat),
 * paid_chat / paid_once, drafts (video documents written in this chat), snapshots (videos before an import, for
 * Revert), made (what it created or changed), usage, page_jobs (builds an open Auto-pilot page does), notes (for the
 * model at its next turn).
 */
public final class ApChat {
    private ApChat() {}

    public static final Map<String, Map<String, Object>> CHATS = new LinkedHashMap<>();   // loaded chats (under ApData.LOCK)
    public static final LinkedBlockingQueue<String> QUEUE = new LinkedBlockingQueue<>();
    public static final Set<String> STOP = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static volatile String running = "";
    private static Thread worker;

    static synchronized void start() {
        if (worker != null) return;
        worker = new Thread(() -> {
            for (;;) {
                String id;
                try { id = QUEUE.take(); } catch (InterruptedException e) { return; }
                running = id;
                try { turn(id); }
                catch (RuntimeException e) {
                    synchronized (ApData.LOCK) { Map<String, Object> c = chat(id); if (c != null) { log(c, "error", "Auto-pilot stopped on an error: " + e); finish(c, "failed", "Stopped on an error"); } }
                    e.printStackTrace();
                } finally { running = ""; STOP.remove(id); }
            }
        }, "autopilot");
        worker.setDaemon(true);
        worker.start();
        synchronized (ApData.LOCK) {   // chats that were working when the studio stopped
            for (Map<String, Object> c : list()) if (List.of("working").contains(U.str(c, Keys.STATE))) { Map<String, Object> full = chat(U.str(c, Keys.ID)); if (full != null) finish(full, "stopped", "The studio restarted: press Continue"); }
        }
    }

    public static void queue(String id) { if (!QUEUE.contains(id) && !running.equals(id)) QUEUE.add(id); }

    // ------------------------------------------------------------ files
    public static Path file(String id) { return ApData.dir().resolve("chats").resolve(id + ".json"); }

    public static Map<String, Object> chat(String id) {
        if (!id.matches("ch-[a-z0-9]{6}")) return null;
        Map<String, Object> c = CHATS.get(id);
        if (c != null) return c;
        Map<String, Object> d = ApData.read("chats/" + id + ".json");
        if (d.isEmpty()) return null;
        CHATS.put(id, d);
        return d;
    }

    public static void save(Map<String, Object> c) {
        c.put(Keys.UPDATED, U.stamp());
        ApData.write("chats/" + U.str(c, Keys.ID) + ".json", c, false);
    }

    /** Every chat, newest first, light (no messages). */
    public static List<Map<String, Object>> list() { return list(""); }

    /** (2026-12-09) Only the chats whose title or anything said or done in them holds every word of q (any case). */
    static List<Map<String, Object>> list(String q) {
        List<String> words = new ArrayList<>();
        for (String w : q.toLowerCase(java.util.Locale.ROOT).split("\\s+")) if (!w.isBlank()) words.add(w);
        List<Map<String, Object>> out = new ArrayList<>();
        Path dir = ApData.dir().resolve("chats");
        if (!Files.isDirectory(dir)) return out;
        try (var ds = Files.newDirectoryStream(dir, "ch-*.json")) {
            for (Path f : ds) {
                String id = U.stem(f.getFileName().toString());
                Map<String, Object> c = CHATS.containsKey(id) ? CHATS.get(id) : ApData.read("chats/" + f.getFileName());
                String hit = "";
                if (!words.isEmpty()) {
                    StringBuilder all = new StringBuilder(U.str(c, Keys.TITLE)).append('\n');
                    for (Map<String, Object> l : U.maps(c.get(Keys.LOG))) all.append(U.str(l, Keys.TEXT)).append(' ').append(U.str(l, Keys.DETAIL)).append('\n');
                    String low = all.toString().toLowerCase(java.util.Locale.ROOT);
                    if (!words.stream().allMatch(low::contains)) continue;
                    int at = low.indexOf(words.get(0));   // a bit of what matched, for the list
                    hit = all.substring(Math.max(0, at - 30), Math.min(all.length(), at + 70)).replaceAll("\\s+", " ").strip();
                }
                out.add(U.obj(Keys.ID, id, Keys.TITLE, U.str(c, Keys.TITLE), Keys.STATE, U.str(c, Keys.STATE), Keys.STATUS, U.str(c, Keys.STATUS), Keys.UPDATED, U.str(c, Keys.UPDATED), Keys.PINNED, U.truthy(c, Keys.PINNED), Keys.HIT, hit,
                        Keys.WAITING, !openApprovals(c).isEmpty(), Keys.JOBS, U.maps(c.get(AutopilotKeys.PAGE_JOBS)).stream().filter(j -> !List.of("done", "failed").contains(U.str(j, Keys.STATE))).count()));
            }
        } catch (IOException e) { System.err.println("Auto-pilot chats: " + e.getMessage()); }
        out.sort((a, b) -> U.str(b, Keys.UPDATED).compareTo(U.str(a, Keys.UPDATED)));
        return out;
    }

    /** What the page sees of a chat: everything but the model's messages, drafts and snapshots; log items after since. */
    static Map<String, Object> out(Map<String, Object> c, long since) {
        Map<String, Object> o = new LinkedHashMap<>();
        for (String k : List.of("id", "title", "state", "status", "created", "updated", "model", "usage", "made", "pinned", "approvals", "page_jobs", "allow", "paid_chat")) if (c.containsKey(k)) o.put(k, c.get(k));
        List<Object> log = new ArrayList<>();
        for (Map<String, Object> l : U.maps(c.get(Keys.LOG))) if (U.num(l, AutopilotKeys.N) > since) log.add(l);
        o.put(Keys.LOG, log);
        o.put(AutopilotKeys.LOG_N, (long) U.num(c, AutopilotKeys.LOG_N));
        o.put(AutopilotKeys.DRAFTS, new ArrayList<>(U.map(c.get(AutopilotKeys.DRAFTS)).keySet()));
        o.put(AutopilotKeys.RUNNING, running.equals(U.str(c, Keys.ID)));
        o.put(Keys.QUEUED, QUEUE.contains(U.str(c, Keys.ID)));
        return o;
    }

    public static Map<String, Object> log(Map<String, Object> c, String kind, String text, Object... more) {
        long n = (long) U.num(c, AutopilotKeys.LOG_N) + 1;
        c.put(AutopilotKeys.LOG_N, n);
        Map<String, Object> l = U.obj(AutopilotKeys.N, n, Keys.AT, U.stamp(), Keys.KIND, kind, Keys.TEXT, text);
        for (int i = 0; i + 1 < more.length; i += 2) if (more[i + 1] != null) l.put((String) more[i], more[i + 1]);
        List<Object> all = U.list(c.get(Keys.LOG));
        all.add(l);
        c.put(Keys.LOG, all);
        return l;
    }

    public static void finish(Map<String, Object> c, String state, String status) {
        c.put(Keys.STATE, state);
        c.put(Keys.STATUS, status);
        save(c);
    }

    public static List<Map<String, Object>> openApprovals(Map<String, Object> c) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : U.maps(c.get(AutopilotKeys.APPROVALS))) if (U.str(a, Keys.STATE).equals("open")) out.add(a);
        return out;
    }

    /** Thrown when a model call needs the owner's yes to use a paid model (or a cap was reached): the tool call waits. */
    public static final class Wait extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public Wait(String m) { super(m); }
    }

    /** What tools use to call models for their own jobs, and to keep drafts. */
    public static final class Ctx {
        public final Map<String, Object> c;
        public Ctx(Map<String, Object> c) { this.c = c; }

        /** One model call for a job, counted in this chat's usage and caps. */
        public ApLlm.Answer llm(String job, ApLlm.Ask ask) { return llm(job, null, ask); }

        /** check: what's wrong with an answer, or null; a bad one goes on to the next model (2026-12-09). */
        public ApLlm.Answer llm(String job, java.util.function.Function<ApLlm.Answer, String> check, ApLlm.Ask ask) {
            capCheck(c);
            ApChoices choices = ApChoices.load();
            String capped = moneyCap(c);   // a spending cap reached: free models and ones on this Mac go on (2026-12-09)
            if (capped != null && !capped.equals(U.str(c, AutopilotKeys.CAP_NOTED))) synchronized (ApData.LOCK) { log(c, "note", capped + " Only free models and ones on this Mac from now on."); c.put(AutopilotKeys.CAP_NOTED, capped); save(c); }
            long tokens = estimate(ask.system(), ask.messages(), ask.tools());
            ApRouter.Result r = ApRouter.call(job, ask, tokens,
                    (kind, text) -> { synchronized (ApData.LOCK) { if (kind.equals("served")) c.put(Keys.MODEL, text.replaceFirst(" · \\d+ ms$", "")); else log(c, kind, text, "job", job); save(c); } },
                    p -> paidOk(c), capped != null ? "never" : choices.paid(), choices.maxSwitches(), check);
            if ("paid".equals(r.need())) {
                synchronized (ApData.LOCK) { askPaid(c, r.needPick(), job, tokens, ask.maxTokens()); }
                throw new Wait("needs a yes for a paid model");
            }
            if (r.answer() == null && capped != null) throw new Wait(capped + " No free model could answer either.");
            if (r.answer() == null) throw new IllegalStateException(r.failure());
            synchronized (ApData.LOCK) { count(c, r); }
            return r.answer();
        }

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
        public void picture(String url, String caption) { synchronized (ApData.LOCK) { log(c, "picture", caption, "url", url); save(c); } }

        public ApTools.Out look(Map<String, Object> image, String question) {
            ApLlm.Answer a = llm("pictures", new ApLlm.Ask("Describe what you see, plainly and exactly, and answer the question.", List.of(U.obj(Keys.ROLE, "user", Keys.TEXT, question, Keys.IMAGES, List.of(image))), List.of(), 2048));
            return ApTools.Out.ok(a.text());
        }

        public ApTools.Out writeDocument(Map<String, Object> a) throws IOException { return ApWriteDocument.write(this, a); }
    }

}
