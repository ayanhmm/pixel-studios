package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.api.ChatService;
import pixelstudios.addons.autopilot.api.ProviderService;
import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.addons.autopilot.service.ChatServiceImpl;
import pixelstudios.addons.autopilot.service.ProviderServiceImpl;
import pixelstudios.addons.autopilot.service.ScriptInboxServiceImpl;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: a provider's keys, the script inbox, asking for a chat that isn't there. */
final class AutopilotServicesTest {
    private AutopilotServicesTest() {}

    static void run() throws IOException {
        keys();
        inbox();
        ChatService chats = new ChatServiceImpl();
        eq(chats.open("ch-zzzzzz"), false);
        eq(chats.open("../keys"), false);
    }

    private static void keys() {
        ProviderService providers = new ProviderServiceImpl();
        ApData.saveProviders(List.of(U.obj("id", "unit", "url", "https://far.example")));
        eq(providers.has("unit"), true);
        eq(providers.has("none"), false);
        Resp r = providers.key("unit", U.obj("key", "first-key"));
        eq(U.map(r.body()).get("key_count"), 1);
        eq(U.map(providers.key("unit", U.obj("key", "second-key", "add", true)).body()).get("key_count"), 2);
        eq(U.map(providers.key("unit", U.obj("remove", 1L)).body()).get("key_count"), 1);
        eq(ApData.key("unit"), "second-key");
        eq(providers.ask("none", "models", U.obj()).status(), 404);
        providers.key("unit", U.obj("key", ""));
        eq(ApData.hasKey("unit"), false);
        ApData.saveProviders(List.of());
    }

    private static void inbox() throws IOException {
        ScriptInboxService inbox = new ScriptInboxServiceImpl();
        int before = inbox.count();
        eq(inbox.handIn(U.obj()).status(), 400);
        Resp made = inbox.handIn(U.obj("title", "Unit fox"));
        eq(made.status(), 200);
        String name = U.str(U.map(made.body()), "name");
        eq(inbox.count(), before + 1);
        eq(inbox.has(name), true);
        inbox.change(name, U.obj("notes", "shorter"));
        eq(U.map(inbox.get(name).body()).get("notes"), "shorter");
        eq(inbox.create(name, U.obj()).status(), 400);   // no project picked
        eq(inbox.discard(name).status(), 200);
        check(!inbox.has(name), "a discarded script isn't waiting any more", name);
    }
}
