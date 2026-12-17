package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Auto-pilot's page as a whole: everything it shows, its settings, today's usage and the jobs waiting for a page. */
public interface AutopilotService {
    /** Settings, providers (never their keys), tools, groups, models, chats and today's use. */
    Response state();

    /** Saves the settings given; replies with the new state. */
    Response saveSettings(Map<String, Object> body);

    /** Today's use per model, what's known of each model's limits, and the days kept. */
    Response usage();

    /** The jobs waiting for a page; runner = the asking tab does them. */
    Response jobs(boolean runner);
}
