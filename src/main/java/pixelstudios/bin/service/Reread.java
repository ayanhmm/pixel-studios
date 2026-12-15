package pixelstudios.bin.service;

import java.util.function.BiConsumer;
import pixelstudios.connections.api.SiteFiles;
import pixelstudios.projects.api.ProjectFiles;
import pixelstudios.ai.api.IdeaFiles;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.ai.Ideas;
import pixelstudios.ai.Models;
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
        Map<String, Object> meta = U.map(x.get(Keys.META));
        String id = U.str(meta, Keys.ID);
        switch (U.str(x, Keys.KIND)) {
            case "image" -> { readInto(Store::putImage, CatalogFiles.get().imageEntryFile(id)); MediaStore.writeIndex(); }
            case "audio" -> readInto(Store::putAudio, CatalogFiles.get().audioFile(id));
            case "catalog-video" -> readInto(Store::putVideo, CatalogFiles.get().videoFile(id));
            case "idea" -> readInto(Store::putIdea, IdeaFiles.get().file(id));
            case "watermark" -> readInto(Store::putWatermark, CatalogFiles.get().watermarkFile(id));
            case "project" -> readInto(Store::putProject, ProjectFiles.get().file(id));
            case "card" -> restoreCard(meta, "images");   // a video's or project's card: back into its list (the scenes that named it don't name it again)
            case "video-card" -> restoreCard(meta, "videos");   // (2026-12-02) a video card: back into its owner's Videos
            case "variant" -> Variants.restore(meta);   // (2026-12-03) back into its picture
            case "library" -> readInto(Store::putCaptionCard, VideoFiles.get().captionFile(id));   // a caption or hashtag card
            case "local-model" -> Models.reload();   // the locally hosted models add-on reads its entries again
            case "instruction" -> Instructions.load();
            case "style" -> Styles.load();
            case "guide" -> Guides.load();
            case "movement" -> Movements.load();
            case "pose" -> Poses.load();
            case "aspect" -> Aspects.load();
            case "template", "block" -> Templates.reload();
            case "video" -> {
                Map<String, Object> r = StoreLoader.readReel(VideoFiles.get().folder(U.str(meta, Keys.FOLDER)));
                if (r != null) { Store.putReel(U.str(r, Keys.ID), r); StoreChanges.touchReel(r); }
            }
            case "clip" -> {
                Map<String, Object> reel = Store.REELS.get(U.str(meta, Keys.REEL));
                Map<String, Object> c = reel == null ? null : StoreFiles.readJson(VideoFiles.get().clipFile(reel, id));
                if (c == null) return;
                List<Object> clips = U.list(reel.get(Keys.CLIPS));
                clips.removeIf(o -> U.str(U.map(o), Keys.ID).equals(id));
                clips.add(Math.max(0, Math.min(clips.size(), (int) U.num(meta, Keys.INDEX))), U.clean(c));
                reel.put(Keys.FINAL_STALE, U.truthy(reel, Keys.FINAL));
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            case "site" -> {   // (code review 2026-12-08 #7) your own site or open API, as startup reads it
                Map<String, Object> s = StoreFiles.readJson(SiteFiles.get().file(id));
                if (s == null) return;
                Map<String, Object> site = U.clean(s);
                site.put(Keys.CUSTOM, true);
                Store.putCustomSite(id, site);
            }
            case "voice-preset" -> {   // (code review 2026-12-08 #7) one of the voice studio's "your voices": back in its list
                Map<String, Object> v = U.map(meta.get(Keys.VOICE));
                Path f = BinDao.voicePresetsFile();
                List<Object> all = new ArrayList<>(U.list(StoreFiles.readJson(f, U.obj(Keys.VOICES, List.of())).get(Keys.VOICES)));
                if (v.isEmpty() || all.stream().anyMatch(o -> U.str(U.map(o), Keys.ID).equals(U.str(v, Keys.ID)))) return;
                all.add(v);
                StoreFiles.writeJson(f, U.obj(Keys.VOICES, all));
            }
            case "thumbnail" -> {   // (code review 2026-12-08 #8) a video's earlier thumbnail: its thumbnail again (the one it has now goes here)
                Map<String, Object> reel = Store.REELS.get(U.str(meta, Keys.REEL)), t = U.map(meta.get(Keys.THUMB));
                if (reel == null || t.isEmpty()) return;
                Extras.setThumb(reel, t);
            }
            case "idea-picture" -> {   // (code review 2026-12-08 #6) a picture removed from an idea: back in its pictures
                Map<String, Object> idea = Store.IDEAS.get(U.str(meta, Keys.IDEA)), pic = U.map(meta.get(Keys.PICTURE));
                if (idea == null || pic.isEmpty()) return;
                List<Object> list = new ArrayList<>(U.list(idea.get(Keys.IMAGES)));
                if (list.stream().noneMatch(o -> U.str(U.map(o), Keys.ID).equals(U.str(pic, Keys.ID)))) list.add(pic);
                idea.put(Keys.IMAGES, list);
                idea.put(Keys.UPDATED, U.stamp());
                Ideas.save(idea);
            }
            case "post-save" -> {   // (2026-12-08) a saved post-production version: back in its video's list, newest first
                Map<String, Object> reel = Store.REELS.get(U.str(meta, Keys.REEL)), v = U.map(meta.get(Keys.SAVE));
                if (reel == null || v.isEmpty()) return;
                List<Object> list = new ArrayList<>(U.list(reel.get(Keys.POST_SAVES)));
                list.removeIf(o -> U.str(U.map(o), Keys.ID).equals(U.str(v, Keys.ID)));
                list.add(v);
                list.sort((a, b) -> U.str(U.map(b), Keys.BUILT).compareTo(U.str(U.map(a), Keys.BUILT)));
                reel.put(Keys.POST_SAVES, list);
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            default -> { }
        }
    }
    /** A card back into its owner's (video's or project's) list of that name, unless one with its id is there. */
    private static void restoreCard(Map<String, Object> meta, String key) {
        boolean reel = "reel".equals(U.str(meta, Keys.OWNER));
        Map<String, Object> owner = reel ? Store.REELS.get(U.str(meta, Keys.OWNER_ID)) : Store.PROJECTS.get(U.str(meta, Keys.OWNER_ID));
        Map<String, Object> card = U.map(meta.get(Keys.CARD));
        if (owner == null || card.isEmpty()) return;
        List<Object> items = new ArrayList<>(U.list(owner.get(key)));
        if (items.stream().noneMatch(o -> U.str(U.map(o), Keys.ID).equals(U.str(card, Keys.ID)))) items.add(card);
        owner.put(key, items);
        Cards.save(owner, reel);
        // (code review 2026-12-08 #9) the scenes that showed it as their background show it again (unless they have another one now)
        for (Map<String, Object> u : U.maps(meta.get(Keys.USED_BY))) {
            Map<String, Object> r = Store.REELS.get(U.str(u, Keys.REEL));
            Map<String, Object> c = r == null ? null : U.maps(r.get(Keys.CLIPS)).stream().filter(x -> U.str(x, Keys.ID).equals(U.str(u, Keys.CLIP))).findFirst().orElse(null);
            if (c == null || U.truthy(U.map(c.get(Keys.BG)), Keys.VIDEO)) continue;
            Map<String, Object> bg = new LinkedHashMap<>(U.map(c.get(Keys.BG)));
            bg.put(Keys.VIDEO, U.str(card, Keys.ID));
            c.put(Keys.BG, bg);
            StoreSaves.saveClip(r, c);
        }
    }
    private static void readInto(BiConsumer<String, Map<String, Object>> put, Path f) { StoreLoader.loadFile(f, "id", put); }
}
