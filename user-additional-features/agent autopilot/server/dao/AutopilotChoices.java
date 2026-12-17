package pixelstudios.addons.autopilot.dao;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * The owner's choices for Auto-pilot (its settings.json), typed. {@link AutopilotData#settings} fills in the defaults;
 * {@code all} is the whole map, for what needs the permissions or sends them on.
 */
public record AutopilotChoices(Map<String, Object> all) {
    public static AutopilotChoices load() { return new AutopilotChoices(AutopilotData.settings()); }

    /** The models chosen for a job, in order ("provider/model"); empty when none were. */
    public List<Object> modelsFor(String job) { return Util.list(Util.map(all.get(Keys.JOBS)).get(job)); }

    /** May a paid model be used: allowed, ask or never. */
    public String paid() { return Util.str(all, AutopilotKeys.PAID); }

    public boolean paused() { return Util.truthy(all, AutopilotKeys.PAUSED); }

    /** The most steps one message may take. */
    public long maxSteps() { return (long) Util.num(all, AutopilotKeys.MAX_STEPS); }

    /** The most times one request moves on to another model. */
    public int maxSwitches() { return (int) Util.num(all, AutopilotKeys.MAX_SWITCHES); }

    /** (2026-12-14) How many times it reviews a compiled video for one message (0 = it isn't asked to). */
    public int reviewRounds() { return (int) Util.num(all, AutopilotKeys.REVIEW_ROUNDS); }

    /** Should the models of a job be put in order of how well they have done. */
    public boolean autoRank() { return Util.truthy(all, AutopilotKeys.AUTO_RANK); }

    public String currency() { return Util.str(all, AutopilotKeys.CURRENCY); }

    /** A cap: chat_tokens, day_tokens, chat_money or day_money; 0 = none. */
    public double cap(String which) { return Util.num(Util.map(all.get(Keys.CAPS)), which); }

    /** May the studio work on a page of its own, out of sight (on unless turned off). */
    public boolean hiddenPage() { return !Boolean.FALSE.equals(all.get(AutopilotKeys.HIDDEN_PAGE)); }
}
