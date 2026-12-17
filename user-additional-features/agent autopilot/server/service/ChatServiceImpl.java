package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ChatService;
import pixelstudios.addons.autopilot.chat.ApChat;
import pixelstudios.addons.autopilot.chat.ApOwnerActions;
import pixelstudios.addons.autopilot.chat.ApPageJobs;
import pixelstudios.addons.autopilot.chat.ApTurnUndo;
import pixelstudios.addons.autopilot.validation.ChatValidator;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.Map;

/** The chats, as the page asks for them. Called under ApData.LOCK. */
public final class ChatServiceImpl implements ChatService {
    @Override public Resp search(String query) { return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list(query))); }

    @Override public Resp create(String text) {
        ApChat.start();
        return Resp.ok(ApChat.out(ApOwnerActions.create(text), 0));
    }

    @Override public boolean open(String id) {
        if (ApChat.chat(id) == null) return false;
        ApChat.start();
        return true;
    }

    @Override public Resp get(String id, long since) { return Resp.ok(ApChat.out(ApChat.chat(id), since)); }

    @Override public Resp delete(String id) throws IOException {
        Map<String, Object> c = ApChat.chat(id);
        if (U.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        ApPageJobs.delete(c);
        return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list()));
    }

    /** The chat as the page sees it, with what it hasn't had yet. */
    private static Resp view(Map<String, Object> c, Map<String, Object> b) { return Resp.ok(ApChat.out(c, (long) U.num(b, Keys.SINCE))); }

    @Override public Resp message(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        ApOwnerActions.send(c, U.str(b, Keys.TEXT));
        return view(c, b);
    }

    @Override public Resp stop(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        ApOwnerActions.stop(c);
        return view(c, b);
    }

    @Override public Resp resume(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        ApOwnerActions.cont(c);
        return view(c, b);
    }

    @Override public Resp answer(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        ApOwnerActions.answer(c, U.str(b, AutopilotKeys.APPROVAL), U.str(b, AutopilotKeys.HOW), b.get(AutopilotKeys.ARGS), U.str(b, AutopilotKeys.REASON));
        return view(c, b);
    }

    /** (2026-12-09) pinned: top of the list, can't be deleted. */
    @Override public Resp pin(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        c.put(Keys.PINNED, U.truthy(b, Keys.PINNED));
        ApChat.save(c);
        return Resp.ok(U.obj(AutopilotKeys.CHATS, ApChat.list()));
    }

    @Override public Resp rename(String id, Map<String, Object> b) {
        Map<String, Object> c = ApChat.chat(id);
        String t = ChatValidator.title(U.str(b, Keys.TITLE));
        c.put(Keys.TITLE, t);
        ApChat.save(c);
        return view(c, b);
    }

    @Override public Resp revert(String id, Map<String, Object> b) throws IOException {
        Map<String, Object> c = ApChat.chat(id);
        if (U.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        return Resp.ok(U.obj(AutopilotKeys.REPORT, ApPageJobs.revert(c), AutopilotKeys.CHAT, ApChat.out(c, (long) U.num(b, Keys.SINCE))));
    }

    @Override public Resp undo(String id, Map<String, Object> b) throws IOException {
        Map<String, Object> c = ApChat.chat(id);
        if (U.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        return Resp.ok(U.obj(AutopilotKeys.REPORT, ApTurnUndo.undo(c, (long) U.num(b, AutopilotKeys.TURN)), AutopilotKeys.CHAT, ApChat.out(c, (long) U.num(b, Keys.SINCE))));
    }

    @Override public Resp pageJob(String id, String jobId, Map<String, Object> b) {
        return Resp.ok(U.obj(AutopilotKeys.JOB, ApPageJobs.pageJob(ApChat.chat(id), jobId, b)));
    }
}
