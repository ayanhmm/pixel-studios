package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The issues of one check of a JSON import (a video's, {@link Import.Run}, or a whole project's, {@link ProjectImport.Run}):
 * each problem found, the fixes offered for it and the one chosen, plus the name matching both use (templates by their
 * nearest name).
 *
 * <p>An issue is {@code {id, where, problem, choices: [{value, label}], chosen}}. The choice is the owner's
 * ({@code choices[id]}) when it's one of the offered ones, else the default. A note is an issue with no choices
 * ({@code chosen: "ok"}). Ids and places start with {@link #prefix} and {@link #wherePrefix} (a project's videos are
 * checked as "videos[2]." / "video 3 → ").
 */
abstract class ImportIssues {
    final Map<String, Object> choices;
    public final List<Object> issues = new ArrayList<>();
    /** What this check's issue ids and places start with. */
    String prefix = "", wherePrefix = "";

    ImportIssues(Map<String, Object> choices) { this.choices = choices; }

    /** An issue and the choice made for it: the owner's (choices[id]) when it's one of the offered ones, else the default. */
    String issue(String id, String where, String problem, String dflt, String... opts) {
        List<Object> cs = new ArrayList<>();
        for (int i = 0; i + 1 < opts.length; i += 2) cs.add(Util.obj(Keys.VALUE, opts[i], Keys.LABEL, opts[i + 1]));
        String chosen = dflt;
        Object want = choices.get(prefix + id);
        if (want != null) for (Object c : cs) if (Util.str(Util.map(c), Keys.VALUE).equals(String.valueOf(want))) chosen = String.valueOf(want);
        issues.add(Util.obj(Keys.ID, prefix + id, Keys.WHERE, wherePrefix + where, Keys.PROBLEM, problem, Keys.CHOICES, cs, ImportKeys.CHOSEN, chosen));
        return chosen;
    }

    /** A problem with nothing to choose. */
    void note(String id, String where, String problem) { issue(id, where, problem, "ok"); }

    /** A template that isn't one: use the nearest by name ("use:&lt;id&gt;", the default when there's one) or leave it
     *  out ("skip", labelled skipLabel). The choice made. */
    String templateIssue(String id, String where, String problem, String name, String skipLabel) {
        String near = nearTemplate(name);
        return issue(id, where, problem, near == null ? "skip" : "use:" + near,
                near == null ? new String[]{"skip", skipLabel} : new String[]{"use:" + near, "Use “" + ImportRefs.tplName(near) + "”", "skip", skipLabel});
    }

    /** A list of templates by id or name: their ids, once each; one that isn't a template is an issue
     *  ("&lt;id&gt;[i]", at "&lt;where&gt;&lt;name&gt;") with the nearest to choose. */
    List<Object> templateIds(Object list, String id, String where) {
        List<Object> ids = new ArrayList<>();
        int i = 0;
        for (Object o : Util.list(list)) {
            String tid = TemplateNeeds.resolve(o);
            if (tid == null) {
                String c = templateIssue(id + "[" + i + "]", where + o, "No template called “" + o + "”.", String.valueOf(o), "Leave it out");
                if (c.startsWith("use:")) tid = c.substring(4);
            }
            if (tid != null && !ids.contains(tid)) ids.add(tid);
            i++;
        }
        return ids;
    }

    /** A name's letters and digits, lower case, in every script (code review 2026-12-08 #25: only a-z and 0-9 were
     *  kept, so every Hindi or Japanese name came out empty and they all matched each other). */
    static String slug(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", ""); }

    /** Two names the same once spaces, marks and case are set aside; never two names with no letters at all. */
    static boolean sameSlug(String a, String b) { String x = slug(a); return !x.isEmpty() && x.equals(slug(b)); }

    /** The template whose name is nearest: the same letters, one name starting with the other, or a couple of letters
     *  off (a typo); null when none is close. */
    static String nearTemplate(String name) {
        String s = slug(name), best = null;
        if (s.isEmpty()) return null;
        int bestD = 3;
        for (Object o : Templates.allTemplates()) {
            Map<String, Object> t = Util.map(o);
            String n = slug(Util.str(t, Keys.NAME));
            if (n.equals(s) || n.startsWith(s) || s.startsWith(n)) return Util.str(t, Keys.ID);
            int d = distance(n, s);
            if (d < bestD && d <= Math.max(1, Math.min(n.length(), s.length()) / 4)) { bestD = d; best = Util.str(t, Keys.ID); }
        }
        return best;
    }

    /** How many letters to change, add or take away to turn a into b. */
    static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
