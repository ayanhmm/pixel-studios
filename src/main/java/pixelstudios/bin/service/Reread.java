package pixelstudios.bin.service;

import java.util.function.BiConsumer;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.connections.api.SiteFiles;
import pixelstudios.projects.api.ProjectFiles;
import pixelstudios.videos.api.VideoFiles;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.util.Keys;
import pixelstudios.ai.api.IdeaStore;
import pixelstudios.util.Who;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.SoundCues;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.VoiceSamples;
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
import pixelstudios.util.Util;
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
        Map<String, Object> meta = Util.map(x.get(Keys.META));
        String id = Util.str(meta, Keys.ID);
        switch (Util.str(x, Keys.KIND)) {
            case "image" -> { readInto(Store::putImage, CatalogFiles.get().imageEntryFile(id)); MediaStore.writeIndex(); }
            case "audio" -> readInto(Store::putAudio, CatalogFiles.get().audioFile(id));
            case "catalog-video" -> readInto(Store::putVideo, CatalogFiles.get().videoFile(id));
            case "idea" -> IdeaStore.get().reread(id);   // (2027-01-02) its file is back: the store reads it again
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
            case "delivery" -> Deliveries.load();
            case SoundCues.BIN_KIND -> SoundCues.load();   // (2027-01-02) a sound cue of the person's
            case VoiceSamples.BIN_KIND -> VoiceSamples.load();
            case "aspect" -> Aspects.load();
            case "template", "block" -> Templates.reload();
            case "video" -> {
                Map<String, Object> r = StoreLoader.readReel(VideoFiles.get().folder(Util.str(meta, Keys.FOLDER)));
                if (r != null) { Store.putReel(Util.str(r, Keys.ID), r); StoreChanges.touchReel(r); }
            }
            case "clip" -> {
                Map<String, Object> reel = Store.REELS.get(Util.str(meta, Keys.REEL));
                Map<String, Object> c = reel == null ? null : StoreFiles.readJson(VideoFiles.get().clipFile(reel, id));
                if (c == null) return;
                SceneScript.Before was = SceneScript.before(reel);
                List<Object> clips = Util.list(reel.get(Keys.CLIPS));
                clips.removeIf(o -> Util.str(Util.map(o), Keys.ID).equals(id));
                clips.add(Math.max(0, Math.min(clips.size(), (int) Util.num(meta, Keys.INDEX))), Util.clean(c));
                reel.put(Keys.FINAL_STALE, Util.truthy(reel, Keys.FINAL));
                StoreSaves.saveReel(reel);
                SceneScript.follow(reel, was);
                StoreChanges.touchReel(reel);
            }
            case "site" -> {   // (code review 2026-12-08 #7) your own site or open API, as startup reads it
                Map<String, Object> s = StoreFiles.readJson(SiteFiles.get().file(id));
                if (s == null) return;
                Map<String, Object> site = Util.clean(s);
                site.put(Keys.CUSTOM, true);
                Store.putCustomSite(id, site);
            }
            case "voice-preset" -> {   // (code review 2026-12-08 #7) one of the voice studio's "your voices": back in its list
                Map<String, Object> v = Util.map(meta.get(Keys.VOICE));
                Path f = BinDao.voicePresetsFile();
                List<Object> all = new ArrayList<>(Util.list(StoreFiles.readJson(f, Util.obj(Keys.VOICES, List.of())).get(Keys.VOICES)));
                if (v.isEmpty() || all.stream().anyMatch(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(v, Keys.ID)))) return;
                all.add(v);
                StoreFiles.writeJson(f, Util.obj(Keys.VOICES, all));
            }
            case "thumbnail" -> {   // (code review 2026-12-08 #8) a video's earlier thumbnail: its thumbnail again (the one it has now goes here)
                Map<String, Object> reel = Store.REELS.get(Util.str(meta, Keys.REEL)), t = Util.map(meta.get(Keys.THUMB));
                if (reel == null || t.isEmpty()) return;
                Extras.setThumb(reel, t);
            }
            case "idea-picture" -> {   // (code review 2026-12-08 #6) a picture removed from an idea: back in its pictures
                IdeaStore.Stored now = IdeaStore.get().one(Who.OWNER, Util.str(meta, Keys.IDEA)).orElse(null);
                Map<String, Object> pic = Util.map(meta.get(Keys.PICTURE));
                if (now == null || pic.isEmpty()) return;
                Map<String, Object> idea = now.idea();
                List<Object> list = new ArrayList<>(Util.list(idea.get(Keys.IMAGES)));
                if (list.stream().noneMatch(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(pic, Keys.ID)))) list.add(pic);
                idea.put(Keys.IMAGES, list);
                idea.put(Keys.UPDATED, Util.stamp());
                IdeaStore.get().save(Who.OWNER, idea, now.version());
            }
            case "post-save" -> {   // (2026-12-08) a saved post-production version: back in its video's list, newest first
                Map<String, Object> reel = Store.REELS.get(Util.str(meta, Keys.REEL)), v = Util.map(meta.get(Keys.SAVE));
                if (reel == null || v.isEmpty()) return;
                List<Object> list = new ArrayList<>(Util.list(reel.get(Keys.POST_SAVES)));
                list.removeIf(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(v, Keys.ID)));
                list.add(v);
                list.sort((a, b) -> Util.str(Util.map(b), Keys.BUILT).compareTo(Util.str(Util.map(a), Keys.BUILT)));
                reel.put(Keys.POST_SAVES, list);
                StoreSaves.saveReel(reel);
                StoreChanges.touchReel(reel);
            }
            default -> { }
        }
    }
    /** A card back into its owner's (video's or project's) list of that name, unless one with its id is there. */
    private static void restoreCard(Map<String, Object> meta, String key) {
        boolean reel = "reel".equals(Util.str(meta, Keys.OWNER));
        Map<String, Object> owner = reel ? Store.REELS.get(Util.str(meta, Keys.OWNER_ID)) : Store.PROJECTS.get(Util.str(meta, Keys.OWNER_ID));
        Map<String, Object> card = Util.map(meta.get(Keys.CARD));
        if (owner == null || card.isEmpty()) return;
        List<Object> items = new ArrayList<>(Util.list(owner.get(key)));
        if (items.stream().noneMatch(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(card, Keys.ID)))) items.add(card);
        owner.put(key, items);
        Cards.save(owner, reel);
        // (code review 2026-12-08 #9) the scenes that showed it as their background show it again (unless they have another one now)
        for (Map<String, Object> u : Util.maps(meta.get(Keys.USED_BY))) {
            Map<String, Object> r = Store.REELS.get(Util.str(u, Keys.REEL));
            Map<String, Object> c = r == null ? null : Util.maps(r.get(Keys.CLIPS)).stream().filter(x -> Util.str(x, Keys.ID).equals(Util.str(u, Keys.CLIP))).findFirst().orElse(null);
            if (c == null || Util.truthy(Util.map(c.get(Keys.BG)), Keys.VIDEO)) continue;
            Map<String, Object> bg = new LinkedHashMap<>(Util.map(c.get(Keys.BG)));
            bg.put(Keys.VIDEO, Util.str(card, Keys.ID));
            c.put(Keys.BG, bg);
            StoreSaves.saveClip(r, c);
        }
    }
    private static void readInto(BiConsumer<String, Map<String, Object>> put, Path f) { StoreLoader.loadFile(f, "id", put); }
}
