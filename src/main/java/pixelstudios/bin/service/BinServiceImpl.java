package pixelstudios.bin.service;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.bin.api.BinService;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.BinDao;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Recently deleted: what is in it, bringing items back, and deleting them for good. */
public final class BinServiceImpl implements BinService {
    @Override public Response list() {
        List<Map<String, Object>> xs = Bin.items();
        return Response.ok(Util.obj(Keys.ITEMS, new ArrayList<Object>(xs), Keys.BYTES, xs.stream().mapToLong(x -> (long) Util.num(x, Keys.BYTES)).sum(), Keys.FOLDER, UserData.relative(Bin.dir())));
    }

    @Override public Response restore(List<Object> ids) { return each(ids, true); }

    @Override public Response delete(List<Object> ids) { return each(ids, false); }

    /** Restores (or else deletes for good) each of these; the answer says which were done and which couldn't be. */
    private static Response each(List<Object> ids, boolean restore) {
        List<Object> done = new ArrayList<>(), failed = new ArrayList<>();
        List<Map<String, Object>> picked = new ArrayList<>();
        for (Object o : ids) {
            String id = String.valueOf(o);
            Map<String, Object> x = id.matches("d-[0-9a-f]{8}") ? StoreFiles.readJson(BinDao.itemFile(id)) : null;
            if (x == null) failed.add(Util.obj(Keys.ID, id, Keys.NAME, id, Keys.ERROR, "It's no longer in Recently deleted."));
            else picked.add(x);
        }
        if (restore) picked.sort((a, b) -> Integer.compare(order(a), order(b)));   // a project before its videos, a video before its scenes
        for (Map<String, Object> x : picked) {
            String id = Util.str(x, Keys.ID);
            try {
                if (restore) {
                    String bad = restoreError(x);
                    if (bad != null) { failed.add(Util.obj(Keys.ID, id, Keys.NAME, Util.str(x, Keys.NAME), Keys.ERROR, bad)); continue; }
                    bringBack(x);
                } else StoreFiles.deleteTree(BinDao.itemDir(id));
                done.add(id);
            } catch (IOException e) { failed.add(Util.obj(Keys.ID, id, Keys.NAME, Util.str(x, Keys.NAME), Keys.ERROR, e.getMessage())); }
        }
        return Response.ok(Util.obj(Keys.DONE, done, Keys.FAILED, failed));
    }

    private static int order(Map<String, Object> x) {
        return switch (Util.str(x, Keys.KIND)) { case "project" -> 0; case "video" -> 1; case "clip" -> 2; default -> 3; };
    }

    /** Why this item can't go back now, or null. */
    private static String restoreError(Map<String, Object> x) {
        Map<String, Object> meta = Util.map(x.get(Keys.META));
        for (Object o : Util.list(x.get(Keys.FILES)))
            if (Files.exists(BinDao.original(String.valueOf(o)))) return "Something new is already where it was (" + o + ").";
        switch (Util.str(x, Keys.KIND)) {
            case "video" -> { if (!Util.str(meta, Keys.PROJECT).isEmpty() && !Store.PROJECTS.containsKey(Util.str(meta, Keys.PROJECT))) return "Its project is deleted: restore the project first."; }
            case "clip", "post-save", "thumbnail" -> { if (!Store.REELS.containsKey(Util.str(meta, Keys.REEL))) return "Its video is deleted: restore the video first."; }
            case "site" -> { if (Store.CUSTOM_SITES.containsKey(Util.str(meta, Keys.ID)) || Config.BUILTIN_SITES.containsKey(Util.str(meta, Keys.ID))) return "A site with its id is already here."; }   // (code review 2026-12-08 #7)
            case "idea-picture" -> { if (pixelstudios.ai.api.IdeaStore.get().one(pixelstudios.util.Who.OWNER, Util.str(meta, Keys.IDEA)).isEmpty()) return "Its idea is deleted: restore the idea first."; }   // (code review 2026-12-08 #6)
            case "card", "video-card" -> { if (!("reel".equals(Util.str(meta, Keys.OWNER)) ? Store.REELS : Store.PROJECTS).containsKey(Util.str(meta, Keys.OWNER_ID))) return "Its " + ("reel".equals(Util.str(meta, Keys.OWNER)) ? "video" : "project") + " is deleted: restore it first."; }
            default -> { }
        }
        return null;
    }

    private static void bringBack(Map<String, Object> x) throws IOException {
        Path files = BinDao.filesDir(Util.str(x, Keys.ID));
        // (code review 2026-12-02 #33) all or nothing: a move that fails puts the ones already moved back in the bin, so
        // the restore can be tried again (it used to find them "already where it was")
        List<Path[]> moved = new ArrayList<>();
        try {
            for (Object o : Util.list(x.get(Keys.FILES))) {
                Path from = files.resolve(String.valueOf(o)), to = BinDao.original(String.valueOf(o));
                if (!Files.exists(from)) continue;
                Files.createDirectories(to.getParent());
                Files.move(from, to);
                moved.add(new Path[] {from, to});
            }
        } catch (IOException e) {
            for (Path[] m : moved.reversed()) try { Files.move(m[1], m[0]); } catch (IOException back) { Log.warn("Couldn't put " + m[1] + " back in the bin: " + back.getMessage()); }
            throw e;
        }
        for (Path[] m : moved) StoreChanges.touch(m[1]);
        Reread.reread(x);
        StoreFiles.deleteTree(BinDao.itemDir(Util.str(x, Keys.ID)));
    }
}
