package pixelstudios.projects;

import pixelstudios.util.Keys;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The folders projects are sorted into. */
public final class ProjectFolders {
    private ProjectFolders() {}

    /** Folder names in menu order: the saved list (empty folders too), then any other folder a project names, A to Z. */
    public static List<Object> all() {
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(Store.LAYOUT.get(Keys.FOLDERS))) { String f = String.valueOf(o).trim(); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        List<String> more = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) { String f = Util.str(p, Keys.FOLDER).trim(); if (!f.isEmpty() && !out.contains(f) && !more.contains(f)) more.add(f); }
        more.sort(String.CASE_INSENSITIVE_ORDER);
        out.addAll(more);
        return out;
    }
}
