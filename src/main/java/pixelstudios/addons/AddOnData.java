package pixelstudios.addons;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.config.Config;
import pixelstudios.config.AddOnFolders;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;

/** What the installed add-ons add to the studio: their files, fields, movements, poses and settings. */
public final class AddOnData {
    private AddOnData() {}

    /** The folder an installed add-on lets files of this extension be fetched from (/user-data/…), or null. */
    public static Path served(String ext) {
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) { Path p = a.server().served().get(ext); if (p != null) return p; }
        return null;
    }
    /** What the installed add-ons keep of this video outside its folder. */
    public static List<Path> reelFiles(Map<String, Object> reel) {
        List<Path> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null) out.addAll(a.server().reelFiles(reel));
        return out;
    }
    public static List<Path> backupDirs() {
        List<Path> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().backupDirs());
        return out;
    }
    /** The user-data paths (relative, "/") under which an installed add-on's backed-up catalog may be written back. */
    public static List<String> backupRels() {
        Path ud = Config.ud().toAbsolutePath().normalize();
        List<String> out = new ArrayList<>();
        for (Path p : backupDirs()) { Path n = p.toAbsolutePath().normalize(); if (n.startsWith(ud) && !n.equals(ud)) out.add(ud.relativize(n).toString().replace('\\', '/') + "/"); }
        return out;
    }
    /** (2026-12-08) The top folders of user-data the installed add-ons keep their files in (from what they serve), e.g. "film-editor". */
    public static java.util.Set<String> dataRoots() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        Path ud = Config.ud().toAbsolutePath().normalize();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null)
            for (Path p : a.server().served().values()) {
                Path n = p.toAbsolutePath().normalize();
                if (n.startsWith(ud) && !n.equals(ud)) out.add(ud.relativize(n).getName(0).toString());
            }
        return out;
    }
    public static Map<String, Object> config() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.putAll(a.server().config());
        return out;
    }
    /** The movable aspects the installed add-ons bring. */
    public static List<Map<String, Object>> aspects() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().aspects());
        return out;
    }
    /** The movements the installed add-ons bring. */
    public static List<Map<String, Object>> movements() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().movements());
        return out;
    }
    /** (2026-12-09) The video fields the installed add-ons keep (cover…). */
    public static java.util.Set<String> videoFields() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().videoFields());
        return out;
    }
    /** What's wrong with an add-on's video field (null: fine, or no installed add-on knows it: then it's kept as it is). */
    public static String videoFieldError(String field, Object v) {
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null && a.server().videoFields().contains(field)) return a.server().videoFieldError(field, v);
        return null;
    }
    private static AddOns.Server fieldOwner(String field) {
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null && a.server().videoFields().contains(field)) return a.server();
        return null;
    }
    public static Object videoFieldOut(String field, Object v, Map<String, Object> reel) { AddOns.Server o = fieldOwner(field); return o == null ? v : o.videoFieldOut(field, v, reel); }
    public static Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        AddOns.Server o = fieldOwner(field); return o == null ? v : o.videoFieldIn(field, v, reel, sceneIds, checking, problems);
    }
    /** The poses the installed add-ons bring. */
    public static List<Map<String, Object>> poses() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.problem() == null) out.addAll(a.server().poses());
        return out;
    }
    public static boolean isUpload(String method, List<String> parts) {
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.server() != null && a.server().isUpload(method, parts)) return true;
        return false;
    }
    /** (2026-12-12) What an add-on's settings on a block are called: a key that starts with this. A template or scene
     *  keeps such a value, unchecked, while no installed add-on knows it (the studio draws it as before). */
    public static final String SETTING_PREFIX = "fx_";
    /** The settings the installed add-ons add to a kind of block (the motion effects' letters on big text…): each one's
     *  addon.json "block_settings": {kind: [setting like a block's own: key (fx_…), label, type, default, min, max, step,
     *  unit, options, skip_motions]}, in the add-ons' "order" (a number; without one, after, as loaded). Each copy names
     *  its add-on (addon) for the Settings tab. A key a block or an earlier add-on has already: left out. Only number,
     *  colour and select settings, with an fx_ key. skip_motions: the block motions it's left off (on "none", where
     *  nothing is drawn, an effect does nothing). Worked out once per set of add-ons loaded (read-only copies). */
    public static List<Map<String, Object>> blockSettings(String kind) { return cached().byKind.getOrDefault(kind, List.of()); }
    /** The same for one block: those its motion (a block's "motion") isn't skipped for. */
    public static List<Map<String, Object>> blockSettings(String kind, String motion) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> s : blockSettings(kind)) if (!Util.list(s.get(Keys.SKIP_MOTIONS)).contains(motion)) out.add(s);
        return out;
    }
    /** Whether an installed add-on adds this setting to some kind of block. */
    public static boolean knowsSetting(String key) { return cached().keys.contains(key); }
    /** A block's settings with the installed add-ons' for its kind and motion after them (those it has already left out). */
    public static List<Object> withBlockSettings(String kind, String motion, List<Map<String, Object>> own) {
        List<Object> out = new ArrayList<>(own);
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (Map<String, Object> s : own) keys.add(Util.str(s, Keys.KEY));
        for (Map<String, Object> s : blockSettings(kind, motion)) if (!keys.contains(Util.str(s, Keys.KEY))) out.add(s);
        return out;
    }
    /** (code review 2026-12-15 #4) A value of an add-on's setting that no installed add-on knows is kept unchecked, but only
     *  as a plain value: a number, a short text or true/false. Its problem, or null. */
    public static String unknownSettingError(Object v) {
        if (v instanceof Number || v instanceof Boolean) return null;
        if (v instanceof String t) return t.length() <= 200 ? null : "is too long (an add-on's setting is at most 200 letters)";
        return "must be a number, a short text or true/false";
    }

    private record SettingsCache(List<AddOns.AddOn> of, Map<String, List<Map<String, Object>>> byKind, java.util.Set<String> keys) {}
    private static volatile SettingsCache settingsCache = new SettingsCache(List.of(), Map.of(), java.util.Set.of());
    /** (code review 2026-12-15 #11) the add-ons' block settings, worked out again only when the add-ons loaded change. */
    private static SettingsCache cached() {
        List<AddOns.AddOn> now = new ArrayList<>(AddOns.ON.values());
        SettingsCache c = settingsCache;
        boolean same = now.size() == c.of().size();
        for (int i = 0; same && i < now.size(); i++) same = now.get(i) == c.of().get(i);
        if (same) return c;
        Map<String, List<Map<String, Object>>> byKind = new LinkedHashMap<>();
        java.util.Set<String> keys = new java.util.HashSet<>();
        List<AddOns.AddOn> ons = new ArrayList<>(now);
        ons.sort(java.util.Comparator.comparingDouble(a -> a.manifest().get(Keys.ORDER) instanceof Number n ? n.doubleValue() : 1000));   // its "order", else as loaded
        for (AddOns.AddOn a : ons) {
            if (a.problem() != null) continue;
            for (Map.Entry<String, Object> kinds : Util.map(a.manifest().get(Keys.BLOCK_SETTINGS)).entrySet()) {
                List<Map<String, Object>> list = byKind.computeIfAbsent(kinds.getKey(), k -> new ArrayList<>());
                for (Map<String, Object> s : Util.maps(kinds.getValue())) {
                    String key = Util.str(s, Keys.KEY);
                    keys.add(key);
                    if (!key.matches(SETTING_PREFIX + "[a-z0-9_]{1,40}") || !List.of("number", "colour", "select").contains(Util.str(s, Keys.TYPE)) || list.stream().anyMatch(x -> Util.str(x, Keys.KEY).equals(key))) continue;
                    Map<String, Object> copy = new LinkedHashMap<>(s);
                    copy.put(Keys.ADDON, a.name());
                    list.add(java.util.Collections.unmodifiableMap(copy));
                }
            }
        }
        byKind.replaceAll((k, v) -> List.copyOf(v));
        c = new SettingsCache(List.copyOf(now), Map.copyOf(byKind), java.util.Set.copyOf(keys));
        settingsCache = c;
        return c;
    }
    /** For the page: each one, its scripts and styles to load. */
    public static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) {
            List<Object> scripts = new ArrayList<>(), styles = new ArrayList<>();
            for (Object s : Util.list(a.manifest().get(Keys.SCRIPTS))) scripts.add("/addons/" + a.id() + "/" + s);
            for (Object s : Util.list(a.manifest().get(Keys.STYLES))) styles.add("/addons/" + a.id() + "/" + s);
            Map<String, Object> o = Util.obj(Keys.ID, a.id(), Keys.NAME, a.name(), Keys.FOLDER, AddOnFolders.dir().relativize(a.folder()).toString().replace('\\', '/'), Keys.WHAT, Util.str(a.manifest(), Keys.WHAT), Keys.SCRIPTS, scripts, Keys.STYLES, styles);
            if (a.manifest().get(Keys.BLOCK_SETTINGS) instanceof Map<?, ?> bs && !bs.isEmpty()) o.put(Keys.BLOCK_SETTINGS, bs);   // (what it adds to blocks: agents read it here)
            if (a.manifest().get(Keys.VIDEO_STYLE) instanceof Map<?, ?> vs && !vs.isEmpty()) {   // (2026-12-27) a video style's settings, card and order (the video styles add-on reads them)
                o.put(Keys.VIDEO_STYLE, vs);
            }
            if (a.manifest().get(Keys.ORDER) instanceof Number n) o.put(Keys.ORDER, n);   // (2027-01-02) its order, for any add-on listed in order (video styles, motion effects, smart overlays)
            if (a.manifest().get("block_name") instanceof String bn && !bn.isBlank()) o.put("block_name", bn);   // (a smart overlay whose card's name differs from the add-on's)
            if (a.problem() != null) o.put(Keys.PROBLEM, a.problem());
            out.add(o);
        }
        return out;
    }
    /** (2026-12-31) The help texts of an installed add-on: the file its addon.json names as "help_texts", inside its folder. */
    public record HelpFile(String id, Path file, String shown) {}
    public static List<HelpFile> helpFiles() {
        List<HelpFile> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) {
            if (a.problem() != null || !(a.manifest().get(Keys.HELP_TEXTS) instanceof String rel) || rel.isBlank()) continue;
            Path f = a.folder().resolve(rel).normalize();
            if (!f.startsWith(a.folder().normalize()) || !Files.isRegularFile(f)) continue;
            out.add(new HelpFile(a.id(), f, AddOnFolders.dir().relativize(a.folder()).toString().replace('\\', '/') + "/" + rel));
        }
        return out;
    }
    /** A page file of an add-on (/addons/<id>/<path>), inside its folder only (never its server code or its user-data/); null when there's none. */
    public static Path file(String id, String rel) {
        AddOns.AddOn a = AddOns.ON.get(id);
        if (a == null || rel.isBlank()) return null;
        Path f = a.folder().resolve(rel).normalize();
        if (!f.startsWith(a.folder().normalize()) || !Files.isRegularFile(f)) return null;
        for (Path part : a.folder().normalize().relativize(f)) if (part.toString().equals("server") || part.toString().equals("user-data")) return null;   // (its own, or an add-on's inside it)
        return f;
    }
}
