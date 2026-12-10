package pixelstudios.bin.service;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.bin.api.BinService;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.BinDao;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Recently deleted: what is in it, bringing items back, and deleting them for good. */
public final class BinServiceImpl implements BinService {
    @Override public Resp list() {
        List<Map<String, Object>> xs = Bin.items();
        return Resp.ok(U.obj(Keys.ITEMS, new ArrayList<Object>(xs), Keys.BYTES, xs.stream().mapToLong(x -> (long) U.num(x, Keys.BYTES)).sum(), Keys.FOLDER, UserData.relative(Bin.dir())));
    }

    @Override public Resp restore(List<Object> ids) { return each(ids, true); }

    @Override public Resp delete(List<Object> ids) { return each(ids, false); }

    /** Restores (or else deletes for good) each of these; the answer says which were done and which couldn't be. */
    private static Resp each(List<Object> ids, boolean restore) {
        List<Object> done = new ArrayList<>(), failed = new ArrayList<>();
        List<Map<String, Object>> picked = new ArrayList<>();
        for (Object o : ids) {
            String id = String.valueOf(o);
            Map<String, Object> x = id.matches("d-[0-9a-f]{8}") ? StoreFiles.readJson(BinDao.itemFile(id)) : null;
            if (x == null) failed.add(U.obj(Keys.ID, id, Keys.NAME, id, Keys.ERROR, "It's no longer in Recently deleted."));
            else picked.add(x);
        }
        if (restore) picked.sort((a, b) -> Integer.compare(order(a), order(b)));   // a project before its videos, a video before its scenes
        for (Map<String, Object> x : picked) {
            String id = U.str(x, Keys.ID);
            try {
                if (restore) {
                    String bad = restoreError(x);
                    if (bad != null) { failed.add(U.obj(Keys.ID, id, Keys.NAME, U.str(x, Keys.NAME), Keys.ERROR, bad)); continue; }
                    bringBack(x);
                } else StoreFiles.deleteTree(BinDao.itemDir(id));
                done.add(id);
            } catch (IOException e) { failed.add(U.obj(Keys.ID, id, Keys.NAME, U.str(x, Keys.NAME), Keys.ERROR, e.getMessage())); }
        }
        return Resp.ok(U.obj(Keys.DONE, done, Keys.FAILED, failed));
    }

    private static int order(Map<String, Object> x) {
        return switch (U.str(x, Keys.KIND)) { case "project" -> 0; case "video" -> 1; case "clip" -> 2; default -> 3; };
    }

    /** Why this item can't go back now, or null. */
    private static String restoreError(Map<String, Object> x) {
        Map<String, Object> meta = U.map(x.get(Keys.META));
        for (Object o : U.list(x.get(Keys.FILES)))
            if (Files.exists(BinDao.original(String.valueOf(o)))) return "Something new is already where it was (" + o + ").";
        switch (U.str(x, Keys.KIND)) {
            case "video" -> { if (!U.str(meta, Keys.PROJECT).isEmpty() && !Store.PROJECTS.containsKey(U.str(meta, Keys.PROJECT))) return "Its project is deleted: restore the project first."; }
            case "clip", "post-save", "thumbnail" -> { if (!Store.REELS.containsKey(U.str(meta, Keys.REEL))) return "Its video is deleted: restore the video first."; }
            case "site" -> { if (Store.CUSTOM_SITES.containsKey(U.str(meta, Keys.ID)) || Config.BUILTIN_SITES.containsKey(U.str(meta, Keys.ID))) return "A site with its id is already here."; }   // (code review 2026-12-08 #7)
            case "idea-picture" -> { if (!Store.IDEAS.containsKey(U.str(meta, Keys.IDEA))) return "Its idea is deleted: restore the idea first."; }   // (code review 2026-12-08 #6)
            case "card", "video-card" -> { if (!("reel".equals(U.str(meta, Keys.OWNER)) ? Store.REELS : Store.PROJECTS).containsKey(U.str(meta, Keys.OWNER_ID))) return "Its " + ("reel".equals(U.str(meta, Keys.OWNER)) ? "video" : "project") + " is deleted: restore it first."; }
            default -> { }
        }
        return null;
    }

    private static void bringBack(Map<String, Object> x) throws IOException {
        Path files = BinDao.filesDir(U.str(x, Keys.ID));
        // (code review 2026-12-02 #33) all or nothing: a move that fails puts the ones already moved back in the bin, so
        // the restore can be tried again (it used to find them "already where it was")
        List<Path[]> moved = new ArrayList<>();
        try {
            for (Object o : U.list(x.get(Keys.FILES))) {
                Path from = files.resolve(String.valueOf(o)), to = BinDao.original(String.valueOf(o));
                if (!Files.exists(from)) continue;
                Files.createDirectories(to.getParent());
                Files.move(from, to);
                moved.add(new Path[] {from, to});
            }
        } catch (IOException e) {
            for (Path[] m : moved.reversed()) try { Files.move(m[1], m[0]); } catch (IOException back) { System.err.println("Couldn't put " + m[1] + " back in the bin: " + back.getMessage()); }
            throw e;
        }
        for (Path[] m : moved) StoreChanges.touch(m[1]);
        Reread.reread(x);
        StoreFiles.deleteTree(BinDao.itemDir(U.str(x, Keys.ID)));
    }
}
