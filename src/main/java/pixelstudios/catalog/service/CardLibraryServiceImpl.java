package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.util.U;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saving and deleting one library's cards, and its folders. */
public final class CardLibraryServiceImpl implements CardLibraryService {
    private final CardLibrary lib;

    public CardLibraryServiceImpl(CardLibrary lib) { this.lib = lib; }

    @Override public Resp samples() { return Resp.ok(U.obj(CatalogKeys.SAMPLES, lib.samples())); }

    @Override public Resp save(String id, Map<String, Object> body) {
        Map<String, Object> was = id.isEmpty() ? null : lib.all.get(id);
        if (!id.isEmpty() && was == null) return Resp.err(404, "No such " + noun() + ".");
        Map<String, Object> x = new LinkedHashMap<>(was == null ? lib.fresh : was);
        for (String k : lib.fields) if (body.containsKey(k)) x.put(k, U.str(body, k).strip());
        String bad = lib.error(x);
        if (bad == null) bad = lib.extra.apply(body, x);
        if (bad == null && was != null && !U.str(was, lib.key).equals(U.str(x, lib.key))) bad = lib.moveCheck.apply(was);
        if (bad != null) return Resp.err(400, bad);
        if (was == null) { x.put(Keys.ID, U.newId(lib.idPrefix)); x.put(Keys.CREATED, U.stamp()); }
        x.put(Keys.UPDATED, U.stamp());
        lib.all.put(U.str(x, Keys.ID), x);
        lib.save(x);
        lib.changed.run();
        return Resp.ok(x);
    }

    @Override public Resp delete(String id) {
        Map<String, Object> gone = lib.all.remove(id);
        if (gone == null) return Resp.err(404, "No such " + noun() + ".");
        lib.cardGone.accept(id, null);
        Bin.put(lib.binKind, U.str(gone, Keys.TITLE), List.of(lib.dir().resolve(id + ".json")), U.obj(Keys.ID, id));   // into Recently deleted
        lib.changed.run();
        return Resp.ok(U.obj(Keys.OK, true));
    }

    private String noun() { return lib.api.equals("instructions") ? "instruction" : "style"; }

    /** Folders: add one (""), rename it (cards follow), or remove it (cards move to Other, or refused while it has cards). */
    @Override public Resp folders(String action, Map<String, Object> body) {
        if (action.isEmpty()) {
            String t = U.str(body, Keys.NAME).strip(), bad = lib.folderError(t);
            if (bad != null) return Resp.err(400, bad);
            if (lib.folders().contains(t)) return Resp.err(400, "There's already a " + lib.folder + " called “" + t + "”.");
            lib.own.add(t); lib.saveFolders();
            return Resp.ok(U.obj(lib.foldersKey, lib.folders()));
        }
        if (!action.equals("rename") && !action.equals("remove")) return null;
        String from = U.str(body, action.equals("rename") ? "from" : "name").strip();
        if (lib.builtin.contains(from)) return Resp.err(400, "The built-in " + lib.folder + "s can't be renamed or removed.");
        if (!lib.folders().contains(from)) return Resp.err(404, "No such " + lib.folder + ".");
        String to = action.equals("rename") ? U.str(body, Keys.TO).strip() : "Other";
        if (action.equals("rename")) {
            String bad = lib.folderError(to);
            if (bad != null) return Resp.err(400, bad);
            if (!to.equals(from) && lib.folders().contains(to)) return Resp.err(400, "There's already a " + lib.folder + " called “" + to + "”.");
        } else if (!lib.moveOnRemove && lib.all.values().stream().anyMatch(x -> U.str(x, lib.key).equals(from))) return Resp.err(400, "Move or delete its " + noun() + "s first.");
        for (Map<String, Object> x : lib.all.values())
            if (U.str(x, lib.key).equals(from)) { x.put(lib.key, to); x.put(Keys.UPDATED, U.stamp()); lib.save(x); }
        if (action.equals("rename")) lib.folderRenamed.accept(from, to);
        int at = lib.own.indexOf(from);
        if (action.equals("rename")) { if (at >= 0) lib.own.set(at, to); else lib.own.add(to); } else lib.own.remove(from);
        lib.saveFolders(); lib.changed.run();
        return Resp.ok(U.obj(lib.foldersKey, lib.folders()));
    }
}
