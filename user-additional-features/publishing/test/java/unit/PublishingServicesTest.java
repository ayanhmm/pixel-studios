package addontests.publishing.unit;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.service.AccountServiceImpl;
import pixelstudios.addons.publishing.service.PostRecordServiceImpl;
import pixelstudios.addons.publishing.service.SignInHealthServiceImpl;
import pixelstudios.addons.publishing.service.StatsServiceImpl;
import pixelstudios.addons.publishing.service.UploadServiceImpl;
import pixelstudios.addons.publishing.channel.Channel;
import pixelstudios.store.Store;
import pixelstudios.http.Response;
import pixelstudios.store.Accounts;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: accounts, sign-in problems and posting rules, on an empty data folder and with no platform installed. */
public final class PublishingServicesTest {
    private PublishingServicesTest() {}

    public static void run() throws ReflectiveOperationException {
        SignInHealthService signIns = new SignInHealthServiceImpl();
        AccountService accounts = new AccountServiceImpl(signIns);
        String id = "ig-0a0a0a";
        Accounts.save("instagram", Util.obj("id", id, "name", "Old", "problem", Util.obj("kind", "expired")));

        check(signIns.problemOf("instagram", id) != null, "the saved problem is read");
        signIns.ok("instagram", id);
        eq(signIns.problemOf("instagram", id), null);

        eq((long) accounts.rename("instagram", id, Util.obj("name", "  New ")).status(), 200L);
        eq(Util.str(Accounts.get("instagram", id), "name"), "New");
        eq((long) accounts.rename("instagram", "ig-ffffff", Util.obj()).status(), 404L);
        eq((long) accounts.test("instagram", "ig-ffffff").status(), 404L);
        eq((long) accounts.remove("instagram", "ig-ffffff").status(), 404L);
        Accounts.delete("instagram", id);

        eq((long) new StatsServiceImpl(signIns).refresh("instagram", null, null).status(), 404L);

        // a post the studio is to send at a set time isn't uploaded now as well
        Response scheduled = new PostRecordServiceImpl((reel, platform, account) -> Response.ok(Util.obj())).upload(
                Util.obj("publish", Util.obj("instagram", Util.obj(id, Util.obj("schedule", Util.obj("mode", "studio", "at", "2027-01-01T10:00"))))), "instagram", id);
        eq((long) scheduled.status(), 409L);

        detailsFail(signIns);
    }

    /** (review 2026-12-15) A channel that can't put together what it would send ends the post as an error with the reason,
     *  not left "queued" (every retry then said "Already uploading" until a restart). */
    private static void detailsFail(SignInHealthService signIns) throws ReflectiveOperationException {
        String rid = "r-detailsfail", acc = "ig-0b0b0b";
        Map<String, Object> reel = Util.obj("id", rid, "folder", "details-fail", "publish", Util.obj("instagram", Util.obj(acc, Util.obj("status", "queued"))));
        Store.putReel(rid, reel);
        try {
            var worker = UploadServiceImpl.class.getDeclaredMethod("worker", String.class, Channel.class, String.class);
            worker.setAccessible(true);
            worker.invoke(new UploadServiceImpl(signIns), rid, new BrokenChannel(), acc);
            Map<String, Object> rec = Util.map(Util.map(Util.map(reel.get("publish")).get("instagram")).get(acc));
            eq(Util.str(rec, "status"), "error");
            check(Util.str(rec, "error").contains("no caption"), Util.str(rec, "error"));
        } finally {
            Store.removeReel(rid);
        }
    }

    /** A platform whose details() fails. Nothing else of it is reached. */
    private static final class BrokenChannel implements Channel {
        @Override public String platform() { return "instagram"; }
        @Override public List<String> recordFields() { return List.of(); }
        @Override public Map<String, Object> details(Map<String, Object> reel, String accountId) { throw new IllegalStateException("no caption could be made"); }
        @Override public boolean connected(Map<String, Object> account) { return true; }
        @Override public Map<String, Object> upload(String accountId, Map<String, Object> reel, Map<String, Object> details, Consumer<String> status) {
            throw new AssertionError("not reached");
        }
        @Override public Map<String, Map<String, Object>> stats(String accountId, Map<String, Map<String, Object>> recs) { return Map.of(); }
        @Override public String idKey() { return "media_id"; }
        @Override public Map<String, Object> test(String accountId) { return Map.of(); }
        @Override public String advice() { return ""; }
    }
}
