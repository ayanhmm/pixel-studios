package pixelstudios.addons.watermarks.service;

import pixelstudios.addons.watermarks.api.WatermarkFolderService;
import pixelstudios.addons.watermarks.dao.WatermarkDao;
import pixelstudios.addons.watermarks.validation.WatermarkValidator;
import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The folders watermarks are sorted into. */
public final class WatermarkFolderServiceImpl implements WatermarkFolderService {
    @Override public List<String> folders() {
        List<String> out = new ArrayList<>();
        for (Object o : Store.WM_FOLDERS) if (!String.valueOf(o).isBlank() && !out.contains(String.valueOf(o))) out.add(String.valueOf(o));
        for (Object w : Brand.all()) { String f = U.str(U.map(w), Keys.FOLDER); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        return out;
    }

    @Override public Resp save(Map<String, Object> body) {
        List<String> list = folders();
        String name = U.str(body, Keys.NAME).strip(), from = U.str(body, Keys.FROM).strip();
        String bad = WatermarkValidator.folderNameError(name);
        if (bad != null) return Resp.err(400, bad);
        if (!from.isEmpty()) {   // rename: the folder keeps its place, its watermarks move with it
            int i = list.indexOf(from);
            if (i < 0) return Resp.err(404, "No such folder.");
            if (!name.equals(from) && list.contains(name)) return Resp.err(400, "There's already a folder called that.");
            list.set(i, name);
            move(from, name);
        } else if (list.contains(name)) return Resp.err(400, "There's already a folder called that.");
        else list.add(name);
        return keep(list);
    }

    @Override public Resp delete(String name) {
        List<String> list = folders();
        list.remove(name);
        move(name, "");
        return keep(list);
    }

    private static void move(String from, String to) {
        for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, Keys.FOLDER).equals(from)) { w.put(Keys.FOLDER, to); WatermarkDao.save(w); }
    }

    private static Resp keep(List<String> list) {
        Store.WM_FOLDERS.clear();
        Store.WM_FOLDERS.addAll(list);
        WatermarkDao.saveFolders(list);
        return Resp.ok(U.obj(Keys.FOLDERS, new ArrayList<Object>(list)));
    }
}
