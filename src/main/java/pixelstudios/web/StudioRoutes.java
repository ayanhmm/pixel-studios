package pixelstudios.web;

import pixelstudios.util.Desktop;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.SettingsDao;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.http.Routes;
import pixelstudios.ai.Ideas;
import pixelstudios.store.Store;
import pixelstudios.store.AlertLimits;
import pixelstudios.catalog.WarningList;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes that need no network. */
public final class StudioRoutes {
    /** The groups asked under the lock, in this order: the first that knows the request answers it. */
    private static final List<Routes> LOCKED = List.of(
            SiteExtraRoutes::route,
            SiteRoutes::sites,
            StoryRoutes::project,   // a project's common characters and places
            ProjectRoutes::projects,
            ReviewRoutes::route,   // (2026-12-09) a video's reviews: comments pinned to a time
            ReelRoutes::reels,
            IdeaRoutes::route,
            CaptionLibraryRoutes::route,
            CardRoutes::route,   // a project's and a video's video cards
            VariantRoutes::route,   // (2026-12-03) an image's variants
            MediaFindRoutes::route,   // (2026-12-28) one page of the pictures or sounds that match
            MediaRoutes::route,
            CatalogVideoRoutes::route,   // Catalog → Videos: rename, tags, delete
            TemplateRoutes::route,
            InstructionRoutes::instructions,   // the owner's own rules for AI agents (Concepts → User's instructions)
            InstructionRoutes::styles,   // User's instructions → Creation style
            InstructionRoutes::guides,   // User's instructions → Guides
            MovementRoutes::route,   // Catalog → Templates → Movements
            DeliveryRoutes::route,   // Catalog → Audio → Dialogue delivery
            SoundCueRoutes::route,   // (2027-01-02) Catalog → Audio → Sound cues
            PoseRoutes::route,   // Catalog → Templates → Poses
            AspectRoutes::route,   // Catalog → Templates → Movable aspects
            BinRoutes::route,   // Settings → Recently deleted
            BackupRoutes::route);

    // ------------------------------------------------------------ routes that need no network
    public static Response locked(Request q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Response.ok(ApiState.publicState(List.of("1", "true").contains(String.valueOf(q.query().get(Keys.LIGHT)))));   // (2026-12-28) ?light=1: each video as a list shows it
        if (q.is("GET", "outline")) return Response.ok(ApiState.outline(q.query().get(Keys.SINCE)));
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels") && Store.REELS.containsKey(q.parts().get(1)))
            Media.ensureProbed(Store.REELS.get(q.parts().get(1)));   // whenever it's fetched, missing lengths are read and saved
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels")) {   // one video in full
            Map<String, Object> reel = Store.REELS.get(q.parts().get(1));
            return reel == null ? Response.err(404, "No such video.") : Response.ok(Model.reelOut(reel));
        }
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("ideas")) {   // one idea in full
            return pixelstudios.ai.api.IdeaStore.get().one(pixelstudios.util.Who.OWNER, q.parts().get(1))
                    .map(s -> Response.ok(s.idea())).orElseGet(() -> Response.err(404, "No such idea."));
        }
        if (q.is("GET", "ideas")) return Response.ok(Util.obj(Keys.IDS, Ideas.find(q.query().getOrDefault(Keys.Q, ""))));   // search all the notes

        if (q.is("GET", "docs", "human")) {   // the guide shown in Instructions: README.md and docs/guide/ (the other guides that are files of their own are add-ons')
            long updated = HumanGuide.updated();
            return Response.ok(Util.obj(Keys.NAME, HumanGuide.FRONT, Keys.TEXT, HumanGuide.text(),
                    Keys.UPDATED, updated > 0 ? Util.stamp(updated) : Util.stamp()));
        }

        if (q.is("POST", "settings")) {
            Map<String, Object> s = StoreLoader.loadSettings();
            if (body.containsKey(Keys.WATCH_FOLDERS)) {
                List<Object> folders = new ArrayList<>();
                for (Object x : Util.list(body.get(Keys.WATCH_FOLDERS))) if (x != null && !x.toString().isBlank()) folders.add(x.toString().strip());
                s.put(Keys.WATCH_FOLDERS, folders);
            }
            if (body.containsKey(Keys.FFMPEG_THREADS)) {
                long t = body.get(Keys.FFMPEG_THREADS) instanceof Number n ? n.longValue() : Long.parseLong(body.get(Keys.FFMPEG_THREADS).toString());
                s.put(Keys.FFMPEG_THREADS, Math.max(1, Math.min(8, t)));
            }
            if (body.containsKey(Keys.ACCEPT_UNKNOWN_SOURCE)) s.put(Keys.ACCEPT_UNKNOWN_SOURCE, Util.truthy(body.get(Keys.ACCEPT_UNKNOWN_SOURCE)));
            if (body.containsKey(Keys.CUSTOM_SIZES)) {   // the owner's own sizes for crop versions: [{id, name, width, height}]
                List<Object> sizes = new ArrayList<>();
                List<String> ids = new ArrayList<>();
                for (Object o : Util.list(body.get(Keys.CUSTOM_SIZES))) {
                    Map<String, Object> c = Util.map(o);
                    String name = Util.str(c, Keys.NAME).strip(), id = Util.str(c, Keys.ID);
                    if (name.isEmpty() || name.length() > 40) return Response.err(400, "A custom size needs a name of at most 40 characters.");
                    String bad = Model.sizeError(c.get(Keys.WIDTH), c.get(Keys.HEIGHT));
                    if (bad != null) return Response.err(400, name + ": " + bad + ".");
                    if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = Util.newId("s");
                    ids.add(id);
                    sizes.add(Util.obj(Keys.ID, id, Keys.NAME, name, Keys.WIDTH, (long) Util.num(c, Keys.WIDTH), Keys.HEIGHT, (long) Util.num(c, Keys.HEIGHT)));
                }
                if (sizes.size() > 50) return Response.err(400, "At most 50 custom sizes.");
                s.put(Keys.CUSTOM_SIZES, sizes);
            }
            if (body.containsKey(Keys.AUTOSAVE)) {   // seconds; 0 = off
                long a = body.get(Keys.AUTOSAVE) instanceof Number n ? n.longValue() : Long.parseLong(body.get(Keys.AUTOSAVE).toString());
                s.put(Keys.AUTOSAVE, Math.max(0, Math.min(3600, a)));
            }
            if (body.containsKey(AlertLimits.KEY)) {   // (2027-01-02) the owner's alert limits, {alert id: {limit: number, or null for the list's}}
                Map<String, Object> limits = new java.util.LinkedHashMap<>(Util.map(s.get(AlertLimits.KEY)));
                for (var a : Util.map(body.get(AlertLimits.KEY)).entrySet()) {
                    Map<String, Object> mine = new java.util.LinkedHashMap<>(Util.map(limits.get(a.getKey())));
                    for (var l : Util.map(a.getValue()).entrySet()) {
                        if (l.getValue() == null) { mine.remove(l.getKey()); continue; }
                        String bad = WarningList.limitError(a.getKey(), l.getKey(), l.getValue());
                        if (bad != null) return Response.err(400, bad);
                        mine.put(l.getKey(), Util.round3(((Number) l.getValue()).doubleValue()));
                    }
                    if (mine.isEmpty()) limits.remove(a.getKey()); else limits.put(a.getKey(), mine);
                }
                s.put(AlertLimits.KEY, limits);
            }
            StoreFiles.writeJson(SettingsDao.file(), s);
            AlertLimits.reset();
            return Response.ok(Util.map(ApiState.publicState().get(Keys.CONFIG)));
        }
        if (q.is("POST", "reveal-data")) {
            Desktop.folder(Config.ud());
            return Response.ok(Util.obj(Keys.OK, true));
        }

        return Routes.first(LOCKED, q);
    }
}
