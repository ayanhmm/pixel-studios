package pixelstudios.web.catalog;

import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import static testsupport.helpers.Api.ok;

/** Local models that are the stand-in host, kept in a folder of the test studio's models. */
final class StandInModels {
    private StandInModels() {}

    /** Put the stand-in host in models/(folder) and give what every model using it says about itself. */
    static J base(Ctx ctx, String folder) {
        Text.write(ctx.data.resolve("models").resolve(folder).resolve("serve.py"), Fixtures.standInHost());
        return J.obj("type", "service", "start", Calls.python() + " serve.py --port {port}", "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", folder);
    }

    static void stopAndRemove(J... models) {
        for (J m : models) {
            ok("/api/local-models/" + m.str("id") + "/stop");
            testsupport.helpers.Api.delete("/api/local-models/" + m.str("id"));
        }
    }
}
