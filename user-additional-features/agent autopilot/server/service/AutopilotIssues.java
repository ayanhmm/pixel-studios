package pixelstudios.addons.autopilot.service;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-21, owner: "for raising issues, add that as a tool … link to a Google form which the tool can fill … Make sure
 * that link is not defined in code, but rather read from a .env file or whatever file you want.")
 * An issue is always kept in Auto-pilot's own data (issues/iss-….json), so nothing is lost while no form is set up. It is
 * also sent to the form only when resources/configs/issues.json (or the owner's copy in
 * user-data/configs/addons/agent autopilot/issues.json, which replaces it) says "send": true and gives a real https
 * form address. The shipped file holds a placeholder address and "send": false; no address is written in the code.
 */
public final class AutopilotIssues {
    private AutopilotIssues() {}

    static final int TITLE_MAX = 120, DETAILS_MAX = 8000, SOURCE_MAX = 200;
    /** A shipped placeholder address holds this word; such an address is never sent to. */
    static final String PLACEHOLDER = "REPLACE";

    /** The settings: send (boolean), form_url, fields {title, details, source} → the form's own field names. */
    public static Map<String, Object> config() {
        try {
            Path shipped = AddOns.folder("agent-autopilot").resolve("resources").resolve("configs").resolve("issues.json");
            Path mine = Config.ud() == null ? null : Config.ud().resolve("configs").resolve("addons").resolve("agent autopilot").resolve("issues.json");
            Path use = mine != null && Files.isRegularFile(mine) ? mine : shipped;
            if (Files.isRegularFile(use)) return Util.map(Json.parse(Files.readString(use)));
        } catch (IOException | RuntimeException e) { Log.warn("Auto-pilot issues.json can't be read: " + e.getMessage()); }
        return new LinkedHashMap<>();
    }

    /** Whether the settings let an issue be sent (send is on and the address is a real https one). */
    static boolean canSend(Map<String, Object> cfg) {
        String url = Util.str(cfg, "form_url").strip();
        return Util.truthy(cfg, "send") && url.startsWith("https://") && !url.contains(PLACEHOLDER) && !url.matches(".*\\s.*");
    }

    /** Raise an issue: {title, details, source?}. Kept always; sent to the form when the settings allow. */
    public static Map<String, Object> raise(Map<String, Object> b) {
        String title = Util.str(b, Keys.TITLE).strip(), details = Util.str(b, "details").strip(), source = Util.str(b, "source").strip();
        if (title.isEmpty()) throw new IllegalArgumentException("Give the issue a title: one line on what went wrong.");
        if (details.isEmpty()) throw new IllegalArgumentException("Give the issue's details: what happened, where it got stuck and what was expected.");
        if (title.length() > TITLE_MAX) throw new IllegalArgumentException("The title is longer than " + TITLE_MAX + " characters.");
        if (details.length() > DETAILS_MAX) throw new IllegalArgumentException("The details are longer than " + DETAILS_MAX + " characters.");
        if (source.length() > SOURCE_MAX) throw new IllegalArgumentException("The source is longer than " + SOURCE_MAX + " characters.");
        Map<String, Object> cfg = config();
        Map<String, Object> issue = Util.obj(Keys.ID, Util.newId("iss"), Keys.TITLE, title, "details", details, "source", source, Keys.AT, Util.stamp(), "sent", false);
        String result;
        if (!canSend(cfg)) result = "Kept in the studio; no issue form is set up yet (issues.json), so it wasn't sent anywhere.";
        else {
            Map<String, Object> f = Util.map(cfg.get("fields"));
            Map<String, String> form = new LinkedHashMap<>();
            form.put(fieldName(f, "title"), title);
            form.put(fieldName(f, "details"), details);
            if (!source.isEmpty()) form.put(fieldName(f, "source"), source);
            try {
                Net.Res r = Net.request("POST", Util.str(cfg, "form_url").strip(), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                        Net.bytes(Net.form(form).getBytes(StandardCharsets.UTF_8)), 30);
                boolean ok = r.status() >= 200 && r.status() < 300;   // a redirect (not followed) may be a sign-in page: not sent
                issue.put("sent", ok);
                result = ok ? "Kept in the studio and sent to the issue form." : "Kept in the studio; the issue form answered " + r.status() + ", so it may not have been sent.";
            } catch (Net.PubError e) { result = "Kept in the studio; sending it to the issue form failed (" + Util.cut(e.getMessage(), 160) + ")."; }
        }
        issue.put(Keys.STATUS, result);
        synchronized (AutopilotData.LOCK) { AutopilotData.write("issues/" + Util.str(issue, Keys.ID) + ".json", issue, false); }
        return issue;
    }

    private static String fieldName(Map<String, Object> f, String k) { String n = Util.str(f, k).strip(); return n.isEmpty() ? k : n; }

    /** The issues raised, newest first (title, when, whether sent). */
    public static List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        Path d = AutopilotData.dir().resolve("issues");
        try {
            if (Files.isDirectory(d)) try (var ds = Files.newDirectoryStream(d, "iss-*.json")) {
                for (Path p : ds) {
                    Map<String, Object> i = AutopilotData.read("issues/" + p.getFileName());
                    if (!i.isEmpty()) out.add(Util.obj(Keys.ID, Util.str(i, Keys.ID), Keys.TITLE, Util.str(i, Keys.TITLE), Keys.AT, Util.str(i, Keys.AT), "sent", Util.truthy(i, "sent"), Keys.STATUS, Util.str(i, Keys.STATUS)));
                }
            }
        } catch (IOException e) { Log.warn("Auto-pilot issues: " + e.getMessage()); }
        out.sort((a, b) -> Util.str(b, Keys.AT).compareTo(Util.str(a, Keys.AT)));
        return out;
    }
}
