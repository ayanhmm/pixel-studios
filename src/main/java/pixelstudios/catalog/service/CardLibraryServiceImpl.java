package pixelstudios.catalog.service;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.CardLibrary;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saving and deleting one library's cards, and its folders. */
public final class CardLibraryServiceImpl implements CardLibraryService {
    private final CardLibrary lib;

    public CardLibraryServiceImpl(CardLibrary lib) { this.lib = lib; }

    @Override public Response samples() { return Response.ok(Util.obj(CatalogKeys.SAMPLES, lib.samples())); }

    @Override public Response save(String id, Map<String, Object> body) {
        Map<String, Object> was = id.isEmpty() ? null : lib.all.get(id);
        if (!id.isEmpty() && was == null) return Response.err(404, "No such " + noun() + ".");
        Map<String, Object> x = new LinkedHashMap<>(was == null ? lib.fresh : was);
        for (String k : lib.fields) if (body.containsKey(k)) x.put(k, Util.str(body, k).strip());
        String bad = lib.error(x);
        if (bad == null) bad = lib.extra.apply(body, x);
        if (bad == null && was != null && !Util.str(was, lib.key).equals(Util.str(x, lib.key))) bad = lib.moveCheck.apply(was);
        if (bad != null) return Response.err(400, bad);
        if (was == null) { x.put(Keys.ID, Util.newId(lib.idPrefix)); x.put(Keys.CREATED, Util.stamp()); }
        x.put(Keys.UPDATED, Util.stamp());
        lib.putCard(Util.str(x, Keys.ID), x);
        lib.save(x);
        lib.changed.run();
        return Response.ok(x);
    }

    @Override public Response delete(String id) {
        Map<String, Object> gone = lib.removeCard(id);
        if (gone == null) return Response.err(404, "No such " + noun() + ".");
        lib.cardGone.accept(id, null);
        Bin.put(lib.binKind, Util.str(gone, Keys.TITLE), List.of(lib.dir().resolve(id + ".json")), Util.obj(Keys.ID, id));   // into Recently deleted
        lib.changed.run();
        return Response.ok(Util.obj(Keys.OK, true));
    }

    private String noun() { return lib.api.equals("instructions") ? "instruction" : "style"; }

    /** Folders: add one (""), rename it (cards follow), or remove it (cards move to Other, or refused while it has cards). */
    @Override public Response folders(String action, Map<String, Object> body) {
        if (action.isEmpty()) {
            String t = Util.str(body, Keys.NAME).strip(), bad = lib.folderError(t);
            if (bad != null) return Response.err(400, bad);
            if (lib.folders().contains(t)) return Response.err(400, "There's already a " + lib.folder + " called “" + t + "”.");
            lib.addFolder(t); lib.saveFolders();
            return Response.ok(Util.obj(lib.foldersKey, lib.folders()));
        }
        if (!action.equals("rename") && !action.equals("remove")) return null;
        String from = Util.str(body, action.equals("rename") ? "from" : "name").strip();
        if (lib.builtin().contains(from)) return Response.err(400, "The built-in " + lib.folder + "s can't be renamed or removed.");
        if (!lib.folders().contains(from)) return Response.err(404, "No such " + lib.folder + ".");
        String to = action.equals("rename") ? Util.str(body, Keys.TO).strip() : "Other";
        if (action.equals("rename")) {
            String bad = lib.folderError(to);
            if (bad != null) return Response.err(400, bad);
            if (!to.equals(from) && lib.folders().contains(to)) return Response.err(400, "There's already a " + lib.folder + " called “" + to + "”.");
        } else if (!lib.moveOnRemove && lib.all.values().stream().anyMatch(x -> Util.str(x, lib.key).equals(from))) return Response.err(400, "Move or delete its " + noun() + "s first.");
        for (Map<String, Object> x : lib.all.values())
            if (Util.str(x, lib.key).equals(from)) { x.put(lib.key, to); x.put(Keys.UPDATED, Util.stamp()); lib.save(x); }
        if (action.equals("rename")) lib.folderRenamed.accept(from, to);
        if (action.equals("rename")) lib.renameFolder(from, to); else lib.removeFolder(from);
        lib.saveFolders(); lib.changed.run();
        return Response.ok(Util.obj(lib.foldersKey, lib.folders()));
    }
}
