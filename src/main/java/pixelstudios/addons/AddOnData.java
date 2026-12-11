package pixelstudios.addons;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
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
    /** For the page: each one, its scripts and styles to load. */
    public static List<Object> out() {
        List<Object> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) {
            List<Object> scripts = new ArrayList<>(), styles = new ArrayList<>();
            for (Object s : U.list(a.manifest().get(Keys.SCRIPTS))) scripts.add("/addons/" + a.id() + "/" + s);
            for (Object s : U.list(a.manifest().get(Keys.STYLES))) styles.add("/addons/" + a.id() + "/" + s);
            Map<String, Object> o = U.obj(Keys.ID, a.id(), Keys.NAME, a.name(), Keys.FOLDER, AddOnFolders.dir().relativize(a.folder()).toString(), Keys.WHAT, U.str(a.manifest(), Keys.WHAT), Keys.SCRIPTS, scripts, Keys.STYLES, styles);
            if (a.problem() != null) o.put(Keys.PROBLEM, a.problem());
            out.add(o);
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
