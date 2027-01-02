package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.dao.AutopilotWords;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.AutopilotService;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.chat.AutopilotChat;
import pixelstudios.addons.autopilot.chat.AutopilotPageJobs;
import pixelstudios.addons.autopilot.chat.AutopilotPageRunner;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.PresetDao;
import pixelstudios.config.Provider;
import pixelstudios.addons.autopilot.llm.AutopilotRouter;
import pixelstudios.addons.autopilot.llm.AutopilotRouterNotes;
import pixelstudios.addons.autopilot.tools.AutopilotToolOffering;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.addons.autopilot.validation.SettingsValidator;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the Auto-pilot page and its side panel show and save. */
public final class AutopilotServiceImpl implements AutopilotService {
    /** The providers offered in Connections → AI agents, from the add-on's providers.json (outside addresses live in config files, never in code).
     *  One with an unknown api style or no web address is left out. */
    static List<Object> presets() {
        List<Object> out = new ArrayList<>();
        for (Provider p : PresetDao.all()) {
            if (!ProviderValidator.STYLES.contains(p.style()) || !p.url().matches("https?://.+")) continue;
            out.add(Util.obj(Keys.ID, Util.slug(p.name(), "provider"), Keys.NAME, p.name(), Keys.STYLE, p.style(), Keys.URL, p.url(), Keys.PLAN, ProviderValidator.PLANS.contains(p.plan()) ? p.plan() : "free + paid", AutopilotKeys.KEYS_AT, p.keysAt(), ConnectionKeys.USAGE_NOTES, p.usageNotes()));
        }
        return out;
    }

    /** A provider as the page sees it: no key, only whether one is saved. */
    static Map<String, Object> providerOut(Map<String, Object> p) {
        Map<String, Object> o = new LinkedHashMap<>(p);
        o.put(AutopilotKeys.HAS_KEY, AutopilotData.hasKey(Util.str(p, Keys.ID)));
        o.put(AutopilotKeys.KEY_COUNT, AutopilotData.keyCount(Util.str(p, Keys.ID)));   // how many, never the keys
        o.put(Keys.LOCAL, AutopilotData.local(p));
        UsageNotes.addOut(o, p.get(ConnectionKeys.USAGE_NOTES), builtInNotes(p));
        return o;
    }

    /** What providers.json says about the preset this provider was added from. */
    public static String builtInNotes(Map<String, Object> p) {
        for (Provider x : PresetDao.all()) if (Util.slug(x.name(), "provider").equals(Util.str(p, Keys.PRESET))) return x.usageNotes();
        return "";
    }

    static Map<String, Object> stateMap() {
        Map<String, Object> s = AutopilotData.settings();
        List<Object> providers = new ArrayList<>();
        for (Map<String, Object> p : AutopilotData.providers()) providers.add(providerOut(p));
        List<Object> tools = new ArrayList<>();
        for (AutopilotTools.Tool t : AutopilotToolOffering.tools()) tools.add(Util.obj(Keys.NAME, t.name(), Keys.GROUP, t.group(), Keys.DESCRIPTION, t.description(), Keys.MODE, AutopilotToolOffering.mode(s, t)));
        // (2026-12-09) every group, and whether its folder (user-accessible-functionalities/…) is installed
        List<Object> groups = new ArrayList<>();
        java.util.Set<String> have = AutopilotToolOffering.installed();
        for (ToolGroup g : ToolGroup.ALL) groups.add(Util.obj(Keys.ID, g.id(), Keys.NAME, AutopilotWords.groupName(g.id()), Keys.DEFAULT, g.mode(), Keys.WHAT, AutopilotWords.groupWhat(g.id()), AutopilotKeys.INSTALLED, have.contains(g.id()),
                AutopilotKeys.NEEDS, AutopilotToolOffering.needs(g.id())));   // (2026-12-16) "" or the add-on it works through, which is missing
        List<Object> jobs = new ArrayList<>();
        AutopilotData.JOB_NAMES.forEach((k, v) -> jobs.add(Util.obj(Keys.ID, k, Keys.NAME, v)));
        List<Object> models = new ArrayList<>();
        for (AutopilotRouter.Pick p : AutopilotRouter.allPicks()) models.add(Util.obj(AutopilotKeys.PM, p.pm(), Keys.LABEL, AutopilotRouter.label(p), AutopilotKeys.PAID, p.paid(), Keys.LOCAL, AutopilotData.local(p.provider()),
                AutopilotKeys.VISION, Util.truthy(p.model(), AutopilotKeys.VISION), AutopilotKeys.TOOLS, !p.model().containsKey(AutopilotKeys.TOOLS) || Util.truthy(p.model(), AutopilotKeys.TOOLS), AutopilotKeys.READY, AutopilotData.local(p.provider()) || AutopilotData.hasKey(Util.str(p.provider(), Keys.ID))));
        return Util.obj(Keys.SETTINGS, s, AutopilotKeys.PROVIDERS, providers, Keys.PRESETS, presets(), AutopilotKeys.TOOLS, tools, AutopilotKeys.GROUPS, groups, Keys.JOBS, jobs, AutopilotKeys.HIDDEN_PAGE, AutopilotPageRunner.status(), Keys.MODELS, models,
                AutopilotKeys.CHATS, AutopilotChat.list(), AutopilotKeys.RUNNING, AutopilotChat.running(), AutopilotKeys.PAGE_JOBS, AutopilotPageJobs.waitingJobs(),
                AutopilotKeys.TODAY, Util.obj(AutopilotKeys.TOKENS, AutopilotData.tokensToday(), AutopilotKeys.COST, AutopilotData.spentToday()), Keys.DATA, AutopilotData.dir().toString(), AutopilotKeys.RULES, AutopilotData.rules());
    }

    @Override public Response state() { return Response.ok(stateMap()); }

    @Override public Response saveSettings(Map<String, Object> body) {
        save(body);
        return state();
    }

    /** Saving Auto-pilot's settings: nothing is written unless everything given is right. */
    static void save(Map<String, Object> body) {
        Map<String, Object> s = AutopilotData.read("settings.json");
        String rules = SettingsValidator.apply(s, body, name -> AutopilotToolOffering.tool(name) != null);
        if (rules != null) AutopilotData.saveRules(rules);
        AutopilotData.write("settings.json", s, false);
    }

    @Override public Response usage() {
        return Response.ok(Util.obj(AutopilotKeys.TODAY, AutopilotData.usageToday(), AutopilotKeys.OUTLOOK, AutopilotRouterNotes.outlook(), AutopilotKeys.DAYS, Util.map(AutopilotData.read("usage.json").get(AutopilotKeys.DAYS)), AutopilotKeys.CURRENCY, Util.str(AutopilotData.settings(), AutopilotKeys.CURRENCY)));
    }

    @Override public Response jobs(boolean runner) {
        if (runner) AutopilotPageRunner.polled();
        return Response.ok(Util.obj(Keys.JOBS, AutopilotPageJobs.waitingJobs()));
    }
}
