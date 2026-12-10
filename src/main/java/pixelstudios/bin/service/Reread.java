package pixelstudios.bin.service;

import pixelstudios.ai.Ideas;
import pixelstudios.ai.LocalModels;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Variants;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.dao.BinDao;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.store.dao.ProjectDao;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.templates.Templates;
import pixelstudios.util.U;
import pixelstudios.videos.Extras;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reading a restored item back into the studio. */
final class Reread {
    private Reread() {}

    /** Reads what came back into the studio, the way it reads it on start. */
    static void reread(Map<String, Object> x) {
        Map<String, Object> meta = U.map(x.get("meta"));
        String id = U.str(meta, "id");
        switch (U.str(x, "kind")) {
            case "image" -> { readInto(Store.IMAGES, CatalogDao.imageEntryFile(id)); MediaStore.writeIndex(); }
            case "audio" -> readInto(Store.AUDIO, CatalogDao.audioFile(id));
            case "catalog-video" -> readInto(Store.VIDEOS, CatalogDao.videoFile(id));
            case "idea" -> readInto(Store.IDEAS, IdeaDao.file(id));
            case "watermark" -> readInto(Store.WATERMARKS, CatalogDao.watermarkFile(id));
            case "project" -> readInto(Store.PROJECTS, ProjectDao.file(id));
            case "card" -> restoreCard(meta, "images");   // a video's or project's card: back into its list (the scenes that named it don't name it again)
            case "video-card" -> restoreCard(meta, "videos");   // (2026-12-02) a video card: back into its owner's Videos
            case "variant" -> Variants.restore(meta);   // (2026-12-03) back into its picture
            case "library" -> readInto(Store.LIBRARY, CatalogDao.captionFile(id));   // a caption or hashtag card
            case "local-model" -> LocalModels.load();
            case "instruction" -> Instructions.load();
            case "style" -> Styles.load();
            case "guide" -> Guides.load();
            case "movement" -> Movements.load();
            case "pose" -> Poses.load();
            case "aspect" -> Aspects.load();
            case "template", "block" -> Templates.reload();
            case "video" -> {
                Map<String, Object> r = StoreLoader.readReel(VideoDao.folder(U.str(meta, "folder")));
                if (r != null) { Store.REELS.put(U.str(r, "id"), r); StoreChanges.touchReel(r); }
            }
            case "clip" -> {
                Map<String, Object> reel = Store.REELS.get(U.str(meta, "reel"));
                Map<String, Object> c = reel == null ? null : StoreFiles.readJson(VideoDao.clipFile(reel, id));
                if (c == null) return;
                List<Object> clips = U.list(reel.get("clips"));
                clips.removeIf(o -> U.str(U.map(o), "id").equals(id));
                clips.add(Math.max(0, Math.min(clips.size(), (int) U.num(meta, "index"))), U.clean(c));
                reel.put("final_stale", U.truthy(reel, "final"));
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            case "site" -> {   // (code review 2026-12-08 #7) your own site or open API, as startup reads it
                Map<String, Object> s = StoreFiles.readJson(SiteDao.file(id));
                if (s == null) return;
                Map<String, Object> site = U.clean(s);
                site.put("custom", true);
                Store.CUSTOM_SITES.put(id, site);
            }
            case "voice-preset" -> {   // (code review 2026-12-08 #7) one of the voice studio's "your voices": back in its list
                Map<String, Object> v = U.map(meta.get("voice"));
                Path f = BinDao.voicePresetsFile();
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
            Map<String, Object> bg = new LinkedHashMap<>(U.map(c.get("bg")));
            bg.put("video", U.str(card, "id"));
            c.put("bg", bg);
            StoreSaves.saveClip(r, c);
        }
    }
    private static void readInto(Map<String, Map<String, Object>> map, Path f) { StoreLoader.loadFile(f, "id", map); }
}
