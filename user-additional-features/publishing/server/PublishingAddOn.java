package pixelstudios.addons.publishing;

import pixelstudios.addons.publishing.api.AccountService;
import pixelstudios.addons.publishing.api.ScheduleService;
import pixelstudios.addons.publishing.api.SignInHealthService;
import pixelstudios.addons.publishing.api.UploadService;
import pixelstudios.addons.publishing.channel.PublishingHost;
import pixelstudios.addons.publishing.service.AccountServiceImpl;
import pixelstudios.addons.publishing.service.PostRecordServiceImpl;
import pixelstudios.addons.publishing.service.ScheduleServiceImpl;
import pixelstudios.addons.publishing.service.SignInHealthServiceImpl;
import pixelstudios.addons.publishing.service.StatsServiceImpl;
import pixelstudios.addons.publishing.service.UploadServiceImpl;
import pixelstudios.addons.publishing.web.PublishingRoutes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * The publishing add-on: what every platform shares (uploading, scheduling, stats, accounts, sign-in checks). Each
 * platform is an add-on of its own in user-accessible-dashboards/ ({@link pixelstudios.addons.publishing.channel.Channel}),
 * with the routes only it has. A request for a platform that isn't installed is nobody's here, so the studio answers
 * {@link AddOns#NO_PUBLISH}.
 */
public final class PublishingAddOn implements AddOns.Server, AddOns.Scheduler {
    private final SignInHealthService signIns;
    private final ScheduleService schedules;
    private final PublishingRoutes routes;

    public PublishingAddOn() {
        signIns = new SignInHealthServiceImpl();
        UploadService uploads = new UploadServiceImpl(signIns);
        AccountService accounts = new AccountServiceImpl(signIns);
        schedules = new ScheduleServiceImpl(uploads);
        PublishingHost.signIns = signIns;
        PublishingHost.accounts = accounts;
        routes = new PublishingRoutes(new PostRecordServiceImpl(uploads), schedules, new StatsServiceImpl(signIns), accounts, signIns);
    }

    @Override public void start() { if (!Config.tool()) signIns.startHealthChecks(); }   // (one tool on its own posts nothing)

    @Override public void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now) {
        schedules.postDue(reel, platform, accountId, at, now);
    }

    @Override public Resp route(Req q) { return routes.route(q); }
}
