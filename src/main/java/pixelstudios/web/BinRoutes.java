package pixelstudios.web;

import pixelstudios.videos.Extras;
import pixelstudios.util.U;
import pixelstudios.templates.Templates;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.Store;
import pixelstudios.store.Layout;
import pixelstudios.store.Bin;
import pixelstudios.instructions.Styles;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Guides;
import pixelstudios.http.Resp;
import pixelstudios.http.Req;
import pixelstudios.config.Config;
import pixelstudios.catalog.Variants;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Aspects;
import pixelstudios.ai.LocalModels;
import pixelstudios.ai.Ideas;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;

/** Recently deleted: the routes, and bringing an item back into the studio. */
public final class BinRoutes {
    private BinRoutes() {}

    /** Why this item can't go back now, or null. */
    static String restoreError(Map<String, Object> x) {
        Map<String, Object> meta = U.map(x.get("meta"));
        for (Object o : U.list(x.get("files")))
            if (Files.exists(Config.UD.resolve(String.valueOf(o)))) return "Something new is already where it was (" + o + ").";
        switch (U.str(x, "kind")) {
            case "video" -> { if (!U.str(meta, "project").isEmpty() && !Store.PROJECTS.containsKey(U.str(meta, "project"))) return "Its project is deleted: restore the project first."; }
            case "clip", "post-save", "thumbnail" -> { if (!Store.REELS.containsKey(U.str(meta, "reel"))) return "Its video is deleted: restore the video first."; }
            case "site" -> { if (Store.CUSTOM_SITES.containsKey(U.str(meta, "id")) || Config.BUILTIN_SITES.containsKey(U.str(meta, "id"))) return "A site with its id is already here."; }   // (code review 2026-12-08 #7)
            case "idea-picture" -> { if (!Store.IDEAS.containsKey(U.str(meta, "idea"))) return "Its idea is deleted: restore the idea first."; }   // (code review 2026-12-08 #6)
            case "card", "video-card" -> { if (!("reel".equals(U.str(meta, "owner")) ? Store.REELS : Store.PROJECTS).containsKey(U.str(meta, "owner_id"))) return "Its " + ("reel".equals(U.str(meta, "owner")) ? "video" : "project") + " is deleted: restore it first."; }
            default -> { }
        }
        return null;
    }
    static void restore(Map<String, Object> x) throws IOException {
        Path files = Bin.dir().resolve(U.str(x, "id")).resolve("files");
        // (code review 2026-12-02 #33) all or nothing: a move that fails puts the ones already moved back in the bin, so
        // the restore can be tried again (it used to find them "already where it was")
        List<Path[]> moved = new ArrayList<>();
        try {
            for (Object o : U.list(x.get("files"))) {
                Path from = files.resolve(String.valueOf(o)), to = Config.UD.resolve(String.valueOf(o));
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
        reread(x);
        StoreFiles.deleteTree(Bin.dir().resolve(U.str(x, "id")));
    }
    /** A card back into its owner's (video's or project's) list of that name, unless one with its id is there. */
    private static void restoreCard(Map<String, Object> meta, String key) {
        boolean reel = "reel".equals(U.str(meta, "owner"));
        Map<String, Object> owner = reel ? Store.REELS.get(U.str(meta, "owner_id")) : Store.PROJECTS.get(U.str(meta, "owner_id"));
        Map<String, Object> card = U.map(meta.get("card"));
        if (owner == null || card.isEmpty()) return;
        List<Object> items = new ArrayList<>(U.list(owner.get(key)));
        if (items.stream().noneMatch(o -> U.str(U.map(o), "id").equals(U.str(card, "id")))) items.add(card);
        owner.put(key, items);
        Cards.save(owner, reel);
        // (code review 2026-12-08 #9) the scenes that showed it as their background show it again (unless they have another one now)
        for (Map<String, Object> u : U.maps(meta.get("used_by"))) {
            Map<String, Object> r = Store.REELS.get(U.str(u, "reel"));
            Map<String, Object> c = r == null ? null : U.maps(r.get("clips")).stream().filter(x -> U.str(x, "id").equals(U.str(u, "clip"))).findFirst().orElse(null);
            if (c == null || U.truthy(U.map(c.get("bg")), "video")) continue;
            Map<String, Object> bg = new java.util.LinkedHashMap<>(U.map(c.get("bg")));
            bg.put("video", U.str(card, "id"));
            c.put("bg", bg);
            StoreSaves.saveClip(r, c);
        }
    }
    /** Reads what came back into the studio, the way it reads it on start. */
    static void reread(Map<String, Object> x) {
        Map<String, Object> meta = U.map(x.get("meta"));
        String id = U.str(meta, "id");
        switch (U.str(x, "kind")) {
            case "image" -> { readInto(Store.IMAGES, Layout.dir("image-library").resolve(id + ".json")); MediaStore.writeIndex(); }
            case "audio" -> readInto(Store.AUDIO, Layout.dir("audio").resolve(id + ".json"));
            case "catalog-video" -> readInto(Store.VIDEOS, Layout.dir("videos").resolve(id + ".json"));
            case "idea" -> readInto(Store.IDEAS, Layout.dir("ideas").resolve(id + ".json"));
            case "watermark" -> readInto(Store.WATERMARKS, Layout.dir("watermarks").resolve(id + ".json"));
            case "project" -> readInto(Store.PROJECTS, Store.projectPath(id));
            case "card" -> restoreCard(meta, "images");   // a video's or project's card: back into its list (the scenes that named it don't name it again)
            case "video-card" -> restoreCard(meta, "videos");   // (2026-12-02) a video card: back into its owner's Videos
            case "variant" -> Variants.restore(meta);   // (2026-12-03) back into its picture
            case "library" -> readInto(Store.LIBRARY, Layout.dir("library").resolve(id + ".json"));   // a caption or hashtag card
            case "local-model" -> LocalModels.load();
            case "instruction" -> Instructions.load();
            case "style" -> Styles.load();
            case "guide" -> Guides.load();
            case "movement" -> Movements.load();
            case "pose" -> Poses.load();
            case "aspect" -> Aspects.load();
            case "template", "block" -> Templates.reload();
            case "video" -> {
                Map<String, Object> r = StoreLoader.readReel(Layout.dir("reels").resolve(U.str(meta, "folder")));
                if (r != null) { Store.REELS.put(U.str(r, "id"), r); StoreChanges.touchReel(r); }
            }
            case "clip" -> {
                Map<String, Object> reel = Store.REELS.get(U.str(meta, "reel"));
                Map<String, Object> c = reel == null ? null : StoreFiles.readJson(Store.clipPath(reel, id));
                if (c == null) return;
                List<Object> clips = U.list(reel.get("clips"));
                clips.removeIf(o -> U.str(U.map(o), "id").equals(id));
                clips.add(Math.max(0, Math.min(clips.size(), (int) U.num(meta, "index"))), U.clean(c));
                reel.put("final_stale", U.truthy(reel, "final"));
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            case "site" -> {   // (code review 2026-12-08 #7) your own site or open API, as startup reads it
                Map<String, Object> s = StoreFiles.readJson(Store.customSitePath(id));
                if (s == null) return;
                Map<String, Object> site = U.clean(s);
                site.put("custom", true);
                Store.CUSTOM_SITES.put(id, site);
            }
            case "voice-preset" -> {   // (code review 2026-12-08 #7) one of the voice studio's "your voices": back in its list
                Map<String, Object> v = U.map(meta.get("voice"));
                Path f = Layout.dir("settings.json").getParent().resolve("voice-studio-voices.json");
                List<Object> all = new ArrayList<>(U.list(StoreFiles.readJson(f, U.obj("voices", List.of())).get("voices")));
                if (v.isEmpty() || all.stream().anyMatch(o -> U.str(U.map(o), "id").equals(U.str(v, "id")))) return;
                all.add(v);
                StoreFiles.writeJson(f, U.obj("voices", all));
            }
            case "thumbnail" -> {   // (code review 2026-12-08 #8) a video's earlier thumbnail: its thumbnail again (the one it has now goes here)
                Map<String, Object> reel = Store.REELS.get(U.str(meta, "reel")), t = U.map(meta.get("thumb"));
                if (reel == null || t.isEmpty()) return;
                Extras.setThumb(reel, t);
            }
            case "idea-picture" -> {   // (code review 2026-12-08 #6) a picture removed from an idea: back in its pictures
                Map<String, Object> idea = Store.IDEAS.get(U.str(meta, "idea")), pic = U.map(meta.get("picture"));
                if (idea == null || pic.isEmpty()) return;
                List<Object> list = new ArrayList<>(U.list(idea.get("images")));
                if (list.stream().noneMatch(o -> U.str(U.map(o), "id").equals(U.str(pic, "id")))) list.add(pic);
                idea.put("images", list);
                idea.put("updated", U.stamp());
                Ideas.save(idea);
            }
            case "post-save" -> {   // (2026-12-08) a saved post-production version: back in its video's list, newest first
                Map<String, Object> reel = Store.REELS.get(U.str(meta, "reel")), v = U.map(meta.get("save"));
                if (reel == null || v.isEmpty()) return;
                List<Object> list = new ArrayList<>(U.list(reel.get("post_saves")));
                list.removeIf(o -> U.str(U.map(o), "id").equals(U.str(v, "id")));
                list.add(v);
                list.sort((a, b) -> U.str(U.map(b), "built").compareTo(U.str(U.map(a), "built")));
                reel.put("post_saves", list);
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            default -> { }
        }
    }
    private static void readInto(Map<String, Map<String, Object>> map, Path f) { StoreLoader.loadFile(f, "id", map); }
    public static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("bin")) return null;
        if (p.size() == 1 && q.method().equals("GET")) {
            List<Map<String, Object>> xs = Bin.items();
            return Resp.ok(U.obj("items", new ArrayList<Object>(xs), "bytes", xs.stream().mapToLong(x -> (long) U.num(x, "bytes")).sum(), "folder", Store.udRel(Bin.dir())));
        }
        if (p.size() != 2 || !q.method().equals("POST") || !List.of("restore", "delete").contains(p.get(1))) return null;
        boolean restore = p.get(1).equals("restore");
        List<Object> done = new ArrayList<>(), failed = new ArrayList<>();
        List<Map<String, Object>> picked = new ArrayList<>();
        for (Object o : U.list(q.body().get("ids"))) {
            String id = String.valueOf(o);
            Map<String, Object> x = id.matches("d-[0-9a-f]{8}") ? StoreFiles.readJson(Bin.dir().resolve(id).resolve("item.json")) : null;
            if (x == null) failed.add(U.obj("id", id, "name", id, "error", "It's no longer in Recently deleted."));
            else picked.add(x);
        }
        if (restore) picked.sort((a, b) -> Integer.compare(order(a), order(b)));   // a project before its videos, a video before its scenes
        for (Map<String, Object> x : picked) {
            String id = U.str(x, "id");
            try {
                if (restore) {
                    String bad = restoreError(x);
                    if (bad != null) { failed.add(U.obj("id", id, "name", U.str(x, "name"), "error", bad)); continue; }
                    restore(x);
                } else StoreFiles.deleteTree(Bin.dir().resolve(id));
                done.add(id);
            } catch (IOException e) { failed.add(U.obj("id", id, "name", U.str(x, "name"), "error", e.getMessage())); }
        }
        return Resp.ok(U.obj("done", done, "failed", failed));
    }
    private static int order(Map<String, Object> x) {
        return switch (U.str(x, "kind")) { case "project" -> 0; case "video" -> 1; case "clip" -> 2; default -> 3; };
    }
}
