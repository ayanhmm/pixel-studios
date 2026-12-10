package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.AutopilotService;
import pixelstudios.addons.autopilot.api.ToolGroup;
import pixelstudios.addons.autopilot.chat.ApChat;
import pixelstudios.addons.autopilot.chat.ApPageJobs;
import pixelstudios.addons.autopilot.chat.ApPageRunner;
import pixelstudios.addons.autopilot.dao.ApData;
import pixelstudios.addons.autopilot.dao.PresetDao;
import pixelstudios.addons.autopilot.llm.ApRouter;
import pixelstudios.addons.autopilot.llm.ApRouterNotes;
import pixelstudios.addons.autopilot.tools.ApToolOffering;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.addons.autopilot.validation.SettingsValidator;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the Auto-pilot page and its side panel show and save. */
public final class AutopilotServiceImpl implements AutopilotService {
    /** The providers offered in Connections → AI agents, from the add-on's settings.txt (outside addresses live there, never in code):
     *  {@code aiagent = Name | api style | address | plan | where to get a key}. */
    static List<Object> presets() {
        List<Object> out = new ArrayList<>();
        try {
            for (String raw : PresetDao.lines()) {
                String line = raw.strip();
                if (!line.startsWith("aiagent")) continue;
                int eq = line.indexOf('=');
                if (eq < 0 || !line.substring(0, eq).strip().equals("aiagent")) continue;
                String[] p = line.substring(eq + 1).split("\\|", -1);
                for (int i = 0; i < p.length; i++) p[i] = p[i].strip();
                if (p.length < 4 || !ProviderValidator.STYLES.contains(p[1]) || !p[2].matches("https?://.+")) continue;
                out.add(U.obj(Keys.ID, U.slug(p[0], "provider"), Keys.NAME, p[0], Keys.STYLE, p[1], Keys.URL, p[2], Keys.PLAN, ProviderValidator.PLANS.contains(p[3]) ? p[3] : "free + paid", AutopilotKeys.KEYS_AT, p.length > 4 ? p[4] : ""));
            }
        } catch (IOException e) { System.err.println("Auto-pilot presets: " + e.getMessage()); }
        return out;
    }

    /** A provider as the page sees it: no key, only whether one is saved. */
    static Map<String, Object> providerOut(Map<String, Object> p) {
        Map<String, Object> o = new LinkedHashMap<>(p);
        o.put(AutopilotKeys.HAS_KEY, ApData.hasKey(U.str(p, Keys.ID)));
        o.put(AutopilotKeys.KEY_COUNT, ApData.keyCount(U.str(p, Keys.ID)));   // how many, never the keys
        o.put(Keys.LOCAL, ApData.local(p));
        return o;
    }

    static Map<String, Object> stateMap() {
        Map<String, Object> s = ApData.settings();
        List<Object> providers = new ArrayList<>();
        for (Map<String, Object> p : ApData.providers()) providers.add(providerOut(p));
        List<Object> tools = new ArrayList<>();
        for (ApTools.Tool t : ApToolOffering.tools()) tools.add(U.obj(Keys.NAME, t.name(), Keys.GROUP, t.group(), Keys.DESCRIPTION, t.description(), Keys.MODE, ApToolOffering.mode(s, t)));
        // (2026-12-09) every group, and whether its folder (user-accessible-functionalities/…) is installed
        List<Object> groups = new ArrayList<>();
        java.util.Set<String> have = ApToolOffering.installed();
        for (ToolGroup g : ToolGroup.ALL) groups.add(U.obj(Keys.ID, g.id(), Keys.NAME, g.name(), Keys.DEFAULT, g.mode(), Keys.WHAT, g.what(), AutopilotKeys.INSTALLED, have.contains(g.id())));
        List<Object> jobs = new ArrayList<>();
        ApData.JOB_NAMES.forEach((k, v) -> jobs.add(U.obj(Keys.ID, k, Keys.NAME, v)));
        List<Object> models = new ArrayList<>();
        for (ApRouter.Pick p : ApRouter.allPicks()) models.add(U.obj(AutopilotKeys.PM, p.pm(), Keys.LABEL, ApRouter.label(p), AutopilotKeys.PAID, p.paid(), Keys.LOCAL, ApData.local(p.provider()),
                AutopilotKeys.VISION, U.truthy(p.model(), AutopilotKeys.VISION), AutopilotKeys.TOOLS, !p.model().containsKey(AutopilotKeys.TOOLS) || U.truthy(p.model(), AutopilotKeys.TOOLS), AutopilotKeys.READY, ApData.local(p.provider()) || ApData.hasKey(U.str(p.provider(), Keys.ID))));
        return U.obj(Keys.SETTINGS, s, AutopilotKeys.PROVIDERS, providers, Keys.PRESETS, presets(), AutopilotKeys.TOOLS, tools, AutopilotKeys.GROUPS, groups, Keys.JOBS, jobs, AutopilotKeys.HIDDEN_PAGE, ApPageRunner.status(), Keys.MODELS, models,
                AutopilotKeys.CHATS, ApChat.list(), AutopilotKeys.RUNNING, ApChat.running, AutopilotKeys.PAGE_JOBS, ApPageJobs.waitingJobs(),
                AutopilotKeys.TODAY, U.obj(AutopilotKeys.TOKENS, ApData.tokensToday(), AutopilotKeys.COST, ApData.spentToday()), Keys.DATA, ApData.dir().toString(), AutopilotKeys.RULES, ApData.rules());
    }

    @Override public Resp state() { return Resp.ok(stateMap()); }

    @Override public Resp saveSettings(Map<String, Object> body) {
        save(body);
        return state();
    }

    /** Saving Auto-pilot's settings: nothing is written unless everything given is right. */
    static void save(Map<String, Object> body) {
        Map<String, Object> s = ApData.read("settings.json");
        String rules = SettingsValidator.apply(s, body, name -> ApToolOffering.tool(name) != null);
        if (rules != null) ApData.saveRules(rules);
        ApData.write("settings.json", s, false);
    }

    @Override public Resp usage() {
        return Resp.ok(U.obj(AutopilotKeys.TODAY, ApData.usageToday(), AutopilotKeys.OUTLOOK, ApRouterNotes.outlook(), AutopilotKeys.DAYS, U.map(ApData.read("usage.json").get(AutopilotKeys.DAYS)), AutopilotKeys.CURRENCY, U.str(ApData.settings(), AutopilotKeys.CURRENCY)));
    }

    @Override public Resp jobs(boolean runner) {
        if (runner) ApPageRunner.polled();
        return Resp.ok(U.obj(Keys.JOBS, ApPageJobs.waitingJobs()));
    }
}
