package pixelstudios.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Per-install add-on on/off (2026-12-16, owner): {@code server.json "addons": {"allow": [], "deny": []}}, overridable in
 * user-data/configs/server/server.json (that file wins whole, as for every config file) and by the environment
 * ({@code PIXEL_STUDIOS_ADDONS_ALLOW}, {@code PIXEL_STUDIOS_ADDONS_DENY}: ids or patterns with commas; set, it replaces
 * that list). Each entry is an add-on id or a pattern where {@code *} stands for any letters ({@code publishing-*}).
 *
 * <p>An add-on is on when no id in its chain (its outer add-ons, outermost first, then its own id) matches deny, and,
 * when allow isn't empty, every id in that chain matches allow. So a nested add-on goes by its own id
 * ({@code publishing-instagram}, {@code autopilot-deleting}), a turned-off parent takes everything inside it with it, and
 * allowing an inner one needs its whole parent chain allowed too. A turned-off add-on is left out where the folders are
 * collected ({@link AddOnFolders}), before its server class is ever loaded, so it behaves exactly as if its folder were
 * missing. Nothing set: every add-on is on, as before.
 */
public final class AddOnSwitches {
    /** Every add-on on (nothing set). */
    public static final AddOnSwitches ALL = new AddOnSwitches(List.of(), List.of());

    private static final Pattern ENTRY = Pattern.compile("[a-z0-9*][a-z0-9*-]{0,60}");

    private final List<String> allow, deny;
    private final List<Pattern> allowRx, denyRx;

    public AddOnSwitches(List<String> allow, List<String> deny) {
        this.allow = List.copyOf(allow);
        this.deny = List.copyOf(deny);
        this.allowRx = patterns(this.allow);
        this.denyRx = patterns(this.deny);
    }

    public List<String> allow() { return allow; }
    public List<String> deny() { return deny; }

    /** Whether nothing is switched off by these lists. */
    public boolean all() { return allow.isEmpty() && deny.isEmpty(); }

    /** Whether the add-on whose chain of ids this is (outermost first, its own last) is on. */
    public boolean on(List<String> chain) {
        for (String id : chain) {
            if (matches(denyRx, id)) return false;
            if (!allowRx.isEmpty() && !matches(allowRx, id)) return false;
        }
        return true;
    }

    /** Why an entry can't be used, or null. */
    public static String error(String entry) {
        if (entry == null || !ENTRY.matcher(entry).matches()) return "must be an add-on id or a pattern (lower-case letters, digits, - and *), not \"" + entry + "\"";
        return null;
    }

    /** server.json's "addons" object over the environment's lists: the environment wins for a list it sets. A bad entry
     *  is refused with the place it came from, so the studio doesn't start with an add-on on that was meant to be off. */
    static AddOnSwitches read(ConfigObject addons, Map<String, String> env) {
        List<String> allow = List.of(), deny = List.of();
        if (addons != null) {
            addons.only(List.of("allow", "deny"));
            allow = clean(addons.texts("allow"), addons, "allow");
            deny = clean(addons.texts("deny"), addons, "deny");
        }
        return new AddOnSwitches(allow, deny).withEnv(env);
    }

    /** These lists with the environment's over them: PIXEL_STUDIOS_ADDONS_ALLOW / _DENY (commas), each replacing its list
     *  when set. ConfigException for a bad entry. */
    public AddOnSwitches withEnv(Map<String, String> env) {
        List<String> a = allow, d = deny;
        String ea = env.get("PIXEL_STUDIOS_ADDONS_ALLOW"), ed = env.get("PIXEL_STUDIOS_ADDONS_DENY");
        if (ea != null && !ea.isBlank()) a = fromEnv(ea, "PIXEL_STUDIOS_ADDONS_ALLOW");
        if (ed != null && !ed.isBlank()) d = fromEnv(ed, "PIXEL_STUDIOS_ADDONS_DENY");
        return a == allow && d == deny ? this : new AddOnSwitches(a, d);
    }

    private static List<String> clean(List<String> in, ConfigObject where, String field) {
        List<String> out = new ArrayList<>();
        for (String s : in) {
            String e = s.toLowerCase(Locale.ROOT);
            String bad = error(e);
            if (bad != null) throw where.bad(field, bad);
            if (!out.contains(e)) out.add(e);
        }
        return out;
    }

    private static List<String> fromEnv(String value, String name) {
        List<String> out = new ArrayList<>();
        for (String s : value.split(",")) {
            String e = s.strip().toLowerCase(Locale.ROOT);
            if (e.isEmpty()) continue;
            String bad = error(e);
            if (bad != null) throw new ConfigException(name + ": each entry " + bad);
            if (!out.contains(e)) out.add(e);
        }
        return out;
    }

    private static List<Pattern> patterns(List<String> entries) {
        List<Pattern> out = new ArrayList<>();
        for (String e : entries) {
            List<String> parts = new ArrayList<>();
            for (String part : e.split("\\*", -1)) parts.add(part.isEmpty() ? "" : Pattern.quote(part));
            out.add(Pattern.compile(String.join(".*", parts)));
        }
        return out;
    }

    private static boolean matches(List<Pattern> ps, String id) {
        for (Pattern p : ps) if (p.matcher(id).matches()) return true;
        return false;
    }
}
