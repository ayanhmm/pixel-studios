package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ChatService;
import pixelstudios.addons.autopilot.chat.AutopilotChat;
import pixelstudios.addons.autopilot.chat.AutopilotOwnerActions;
import pixelstudios.addons.autopilot.chat.AutopilotPageJobs;
import pixelstudios.addons.autopilot.chat.AutopilotTurnUndo;
import pixelstudios.addons.autopilot.validation.ChatValidator;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.Map;

/** The chats, as the page asks for them. Called under AutopilotData.LOCK. */
public final class ChatServiceImpl implements ChatService {
    @Override public Response search(String query) { return Response.ok(Util.obj(AutopilotKeys.CHATS, AutopilotChat.list(query))); }

    @Override public Response create(String text) {
        AutopilotChat.start();
        return Response.ok(AutopilotChat.out(AutopilotOwnerActions.create(text), 0));
    }

    @Override public boolean open(String id) {
        if (AutopilotChat.chat(id) == null) return false;
        AutopilotChat.start();
        return true;
    }

    @Override public Response get(String id, long since) { return Response.ok(AutopilotChat.out(AutopilotChat.chat(id), since)); }

    @Override public Response delete(String id) throws IOException {
        Map<String, Object> c = AutopilotChat.chat(id);
        if (Util.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        AutopilotPageJobs.delete(c);
        return Response.ok(Util.obj(AutopilotKeys.CHATS, AutopilotChat.list()));
    }

    /** The chat as the page sees it, with what it hasn't had yet. */
    private static Response view(Map<String, Object> c, Map<String, Object> b) { return Response.ok(AutopilotChat.out(c, (long) Util.num(b, Keys.SINCE))); }

    @Override public Response message(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        AutopilotOwnerActions.send(c, Util.str(b, Keys.TEXT));
        return view(c, b);
    }

    @Override public Response stop(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        AutopilotOwnerActions.stop(c);
        return view(c, b);
    }

    @Override public Response resume(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        AutopilotOwnerActions.cont(c);
        return view(c, b);
    }

    @Override public Response answer(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        AutopilotOwnerActions.answer(c, Util.str(b, AutopilotKeys.APPROVAL), Util.str(b, AutopilotKeys.HOW), b.get(AutopilotKeys.ARGS), Util.str(b, AutopilotKeys.REASON));
        return view(c, b);
    }

    /** (2026-12-09) pinned: top of the list, can't be deleted. */
    @Override public Response pin(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        c.put(Keys.PINNED, Util.truthy(b, Keys.PINNED));
        AutopilotChat.save(c);
        return Response.ok(Util.obj(AutopilotKeys.CHATS, AutopilotChat.list()));
    }

    @Override public Response rename(String id, Map<String, Object> b) {
        Map<String, Object> c = AutopilotChat.chat(id);
        String t = ChatValidator.title(Util.str(b, Keys.TITLE));
        c.put(Keys.TITLE, t);
        AutopilotChat.save(c);
        return view(c, b);
    }

    @Override public Response revert(String id, Map<String, Object> b) throws IOException {
        Map<String, Object> c = AutopilotChat.chat(id);
        if (Util.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        return Response.ok(Util.obj(AutopilotKeys.REPORT, AutopilotPageJobs.revert(c), AutopilotKeys.CHAT, AutopilotChat.out(c, (long) Util.num(b, Keys.SINCE))));
    }

    @Override public Response undo(String id, Map<String, Object> b) throws IOException {
        Map<String, Object> c = AutopilotChat.chat(id);
        if (Util.str(c, Keys.STATE).equals("working")) throw new IllegalStateException("Stop it first.");
        return Response.ok(Util.obj(AutopilotKeys.REPORT, AutopilotTurnUndo.undo(c, (long) Util.num(b, AutopilotKeys.TURN)), AutopilotKeys.CHAT, AutopilotChat.out(c, (long) Util.num(b, Keys.SINCE))));
    }

    @Override public boolean asks(String id) { return AutopilotPageJobs.isOutside(id) || open(id); }
    @Override public Response pageJob(String id, String jobId, Map<String, Object> b) {
        return Response.ok(Util.obj(AutopilotKeys.JOB, AutopilotPageJobs.pageJob(AutopilotPageJobs.asker(id), jobId, b)));
    }
}
