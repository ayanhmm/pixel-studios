package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** Auto-pilot's page as a whole: everything it shows, its settings, today's usage and the jobs waiting for a page. */
public interface AutopilotService {
    /** Settings, providers (never their keys), tools, groups, models, chats and today's use. */
    Resp state();

    /** Saves the settings given; replies with the new state. */
    Resp saveSettings(Map<String, Object> body);

    /** Today's use per model, what's known of each model's limits, and the days kept. */
    Resp usage();

    /** The jobs waiting for a page; runner = the asking tab does them. */
    Resp jobs(boolean runner);
}
