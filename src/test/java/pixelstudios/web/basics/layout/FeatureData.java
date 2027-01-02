package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The layout rule "each feature owns its data": a feature's DAO in store.dao is used only by that feature. */
public final class FeatureData {
    private FeatureData() {}

    /** Each DAO in store.dao → the one feature that may use it (besides app and store). */
    private static final Map<String, String> OWNERS = Map.ofEntries(Map.entry("CatalogDao", "catalog"), Map.entry("VideoDao", "videos"), Map.entry("ProjectDao", "projects"), Map.entry("IdeaDao", "ai"), Map.entry("SiteDao", "connections"), Map.entry("TemplateDao", "templates"), Map.entry("ModelDao", "ai"), Map.entry("BinDao", "bin"), Map.entry("SettingsDao", "web"), Map.entry("MediaListDao", "catalog"), Map.entry("QueueDao", "queues"));   // (2026-12-29) QueueDao: the waiting lines
    /** The DAOs everyone may use. */
    private static final Set<String> SHARED = Set.of("UserData", "AddOnDao", "EntryFolder");   // EntryFolder: the shape of a folder, no data of its own
    /** (2027-01-02, the storage layer) The only files outside the store that may use IdeaDao: the ideas' store, and the
     *  files Recently deleted and backups move (IdeaFiles). Everyone else asks ai.api.IdeaStore. */
    private static final Set<String> IDEA_FILES = Set.of("src/main/java/pixelstudios/ai/JsonIdeaStore.java", "src/main/java/pixelstudios/ai/IdeaFilesImpl.java");
    private static final Pattern DAO = Pattern.compile("\\bpixelstudios\\.store\\.dao\\.(\\w+|\\*)");

    /** What is wrong with one file's use of the DAOs. {@code pkg} is its package, without "pixelstudios.". */
    public static List<String> of(String path, String pkg, String javaText) {
        List<String> out = new ArrayList<>();
        Set<String> used = new TreeSet<>();
        Matcher m = DAO.matcher(Sources.code(javaText));
        while (m.find()) used.add(m.group(1));
        if (used.contains("IdeaDao") && !within(pkg, "store") && !IDEA_FILES.contains(path))
            out.add(path + " uses store.dao.IdeaDao; ideas are kept by ai.api.IdeaStore (only it and IdeaFiles know their files)");
        if (within(pkg, "app") || within(pkg, "store")) return out;
        for (String dao : used) {
            String owner = OWNERS.get(dao);
            if (dao.equals("IdeaDao")) continue;   // checked above
            if (!SHARED.contains(dao) && (owner == null || !within(pkg, owner)))
                out.add(path + " uses store.dao." + dao + (owner == null ? "" : ", which is " + owner + "'s own data; ask through " + owner + "'s api package"));
        }
        return out;
    }

    private static boolean within(String pkg, String feature) { return pkg.equals(feature) || pkg.startsWith(feature + "."); }

    /** Every break of the rule, in the studio and the add-ons; and any DAO nobody is named the owner of. */
    public static List<String> problems() throws IOException {
        List<String> out = new ArrayList<>();
        List<Sources.Source> all = new ArrayList<>(Sources.core());
        all.addAll(Sources.addOns());
        for (Sources.Source s : all) out.addAll(of(s.path(), s.declared(), Files.readString(TestEnvironment.ROOT.resolve(s.path()))));
        for (Sources.Source s : Sources.core()) {
            String name = s.path().substring(s.path().lastIndexOf('/') + 1, s.path().length() - ".java".length());
            if (s.declared().equals("store.dao") && !SHARED.contains(name) && !OWNERS.containsKey(name))
                out.add(s.path() + " has no owner; name its feature in the layout guard (FeatureData)");
        }
        return out;
    }
}
