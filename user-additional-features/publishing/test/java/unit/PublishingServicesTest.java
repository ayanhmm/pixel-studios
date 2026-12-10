package addontests.publishing.unit;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.service.AccountServiceImpl;
import pixelstudios.addons.publishing.service.PostRecordServiceImpl;
import pixelstudios.addons.publishing.service.SignInHealthServiceImpl;
import pixelstudios.addons.publishing.service.StatsServiceImpl;
import pixelstudios.http.Resp;
import pixelstudios.store.Accounts;
import pixelstudios.util.U;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: accounts, sign-in problems and posting rules, on an empty data folder and with no platform installed. */
public final class PublishingServicesTest {
    private PublishingServicesTest() {}

    public static void run() {
        SignInHealthService signIns = new SignInHealthServiceImpl();
        AccountService accounts = new AccountServiceImpl(signIns);
        String id = "ig-0a0a0a";
        Accounts.save("instagram", U.obj("id", id, "name", "Old", "problem", U.obj("kind", "expired")));

        check(signIns.problemOf("instagram", id) != null, "the saved problem is read");
        signIns.ok("instagram", id);
        eq(signIns.problemOf("instagram", id), null);

        eq((long) accounts.rename("instagram", id, U.obj("name", "  New ")).status(), 200L);
        eq(U.str(Accounts.get("instagram", id), "name"), "New");
        eq((long) accounts.rename("instagram", "ig-ffffff", U.obj()).status(), 404L);
        eq((long) accounts.test("instagram", "ig-ffffff").status(), 404L);
        eq((long) accounts.remove("instagram", "ig-ffffff").status(), 404L);
        Accounts.delete("instagram", id);

        eq((long) new StatsServiceImpl(signIns).refresh("instagram", null, null).status(), 404L);

        // a post the studio is to send at a set time isn't uploaded now as well
        Resp scheduled = new PostRecordServiceImpl((reel, platform, account) -> Resp.ok(U.obj())).upload(
                U.obj("publish", U.obj("instagram", U.obj(id, U.obj("schedule", U.obj("mode", "studio", "at", "2027-01-01T10:00"))))), "instagram", id);
        eq((long) scheduled.status(), 409L);
    }
}
