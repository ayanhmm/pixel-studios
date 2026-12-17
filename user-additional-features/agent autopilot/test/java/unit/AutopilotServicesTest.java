package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.api.ChatService;
import pixelstudios.addons.autopilot.api.ProviderService;
import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.service.ChatServiceImpl;
import pixelstudios.addons.autopilot.service.ProviderServiceImpl;
import pixelstudios.addons.autopilot.service.ScriptInboxServiceImpl;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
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
        AutopilotData.saveProviders(List.of(Util.obj("id", "unit", "url", "https://far.example")));
        eq(providers.has("unit"), true);
        eq(providers.has("none"), false);
        Response r = providers.key("unit", Util.obj("key", "first-key"));
        eq(Util.map(r.body()).get("key_count"), 1);
        eq(Util.map(providers.key("unit", Util.obj("key", "second-key", "add", true)).body()).get("key_count"), 2);
        eq(Util.map(providers.key("unit", Util.obj("remove", 1L)).body()).get("key_count"), 1);
        eq(AutopilotData.key("unit"), "second-key");
        eq(providers.ask("none", "models", Util.obj()).status(), 404);
        providers.key("unit", Util.obj("key", ""));
        eq(AutopilotData.hasKey("unit"), false);
        AutopilotData.saveProviders(List.of());
    }

    private static void inbox() throws IOException {
        ScriptInboxService inbox = new ScriptInboxServiceImpl();
        int before = inbox.count();
        eq(inbox.handIn(Util.obj()).status(), 400);
        Response made = inbox.handIn(Util.obj("title", "Unit fox"));
        eq(made.status(), 200);
        String name = Util.str(Util.map(made.body()), "name");
        eq(inbox.count(), before + 1);
        eq(inbox.has(name), true);
        inbox.change(name, Util.obj("notes", "shorter"));
        eq(Util.map(inbox.get(name).body()).get("notes"), "shorter");
        eq(inbox.create(name, Util.obj()).status(), 400);   // no project picked
        eq(inbox.discard(name).status(), 200);
        check(!inbox.has(name), "a discarded script isn't waiting any more", name);
    }
}
