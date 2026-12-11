package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.SettingsDao;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.Ideas;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes that need no network. */
public final class StudioRoutes {
    // ------------------------------------------------------------ routes that need no network
    public static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(ApiState.publicState());
        if (q.is("GET", "outline")) return Resp.ok(ApiState.outline(q.query().get(Keys.SINCE)));
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels") && Store.REELS.containsKey(q.parts().get(1)))
            Media.ensureProbed(Store.REELS.get(q.parts().get(1)));   // whenever it's fetched, missing lengths are read and saved
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("reels")) {   // one video in full
            Map<String, Object> reel = Store.REELS.get(q.parts().get(1));
            return reel == null ? Resp.err(404, "No such video.") : Resp.ok(Model.reelOut(reel));
        }
        if (q.method().equals("GET") && q.parts().size() == 2 && q.parts().get(0).equals("ideas")) {   // one idea in full
            Map<String, Object> idea = Store.IDEAS.get(q.parts().get(1));
            return idea == null ? Resp.err(404, "No such idea.") : Resp.ok(idea);
        }
        if (q.is("GET", "ideas")) return Resp.ok(U.obj(Keys.IDS, Ideas.find(q.query().getOrDefault(Keys.Q, ""))));   // search all the notes

        if (q.is("GET", "docs", "human")) {   // the guide shown in Instructions (the other guides that are files of their own are add-ons')
            String name = "README.md";
            Path f = Config.app().resolve(name);
            boolean exists = Files.exists(f);
            return Resp.ok(U.obj(Keys.NAME, name, Keys.TEXT, exists ? Files.readString(f) : "",
                    Keys.UPDATED, exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
        }

        if (q.is("POST", "settings")) {
            Map<String, Object> s = StoreLoader.loadSettings();
            if (body.containsKey(Keys.WATCH_FOLDERS)) {
                List<Object> folders = new ArrayList<>();
                for (Object x : U.list(body.get(Keys.WATCH_FOLDERS))) if (x != null && !x.toString().isBlank()) folders.add(x.toString().strip());
                s.put(Keys.WATCH_FOLDERS, folders);
            }
            if (body.containsKey(Keys.FFMPEG_THREADS)) {
                long t = body.get(Keys.FFMPEG_THREADS) instanceof Number n ? n.longValue() : Long.parseLong(body.get(Keys.FFMPEG_THREADS).toString());
                s.put(Keys.FFMPEG_THREADS, Math.max(1, Math.min(8, t)));
            }
            if (body.containsKey(Keys.ACCEPT_UNKNOWN_SOURCE)) s.put(Keys.ACCEPT_UNKNOWN_SOURCE, U.truthy(body.get(Keys.ACCEPT_UNKNOWN_SOURCE)));
            if (body.containsKey(Keys.CUSTOM_SIZES)) {   // the owner's own sizes for crop versions: [{id, name, width, height}]
                List<Object> sizes = new ArrayList<>();
                List<String> ids = new ArrayList<>();
                for (Object o : U.list(body.get(Keys.CUSTOM_SIZES))) {
                    Map<String, Object> c = U.map(o);
                    String name = U.str(c, Keys.NAME).strip(), id = U.str(c, Keys.ID);
                    if (name.isEmpty() || name.length() > 40) return Resp.err(400, "A custom size needs a name of at most 40 characters.");
                    String bad = Model.sizeError(c.get(Keys.WIDTH), c.get(Keys.HEIGHT));
                    if (bad != null) return Resp.err(400, name + ": " + bad + ".");
                    if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("s");
                    ids.add(id);
                    sizes.add(U.obj(Keys.ID, id, Keys.NAME, name, Keys.WIDTH, (long) U.num(c, Keys.WIDTH), Keys.HEIGHT, (long) U.num(c, Keys.HEIGHT)));
                }
                if (sizes.size() > 50) return Resp.err(400, "At most 50 custom sizes.");
                s.put(Keys.CUSTOM_SIZES, sizes);
            }
            if (body.containsKey(Keys.AUTOSAVE)) {   // seconds; 0 = off
                long a = body.get(Keys.AUTOSAVE) instanceof Number n ? n.longValue() : Long.parseLong(body.get(Keys.AUTOSAVE).toString());
                s.put(Keys.AUTOSAVE, Math.max(0, Math.min(3600, a)));
            }
            StoreFiles.writeJson(SettingsDao.file(), s);
            return Resp.ok(U.map(ApiState.publicState().get(Keys.CONFIG)));
        }
        if (q.is("POST", "reveal-data")) {
            U.run("open", Config.ud().toString());
            return Resp.ok(U.obj(Keys.OK, true));
        }

        Resp r = SiteExtraRoutes.route(q);
        if (r == null) r = SiteRoutes.sites(q);
        if (r == null) r = StoryRoutes.project(q);   // a project's common characters and places
        if (r == null) r = ProjectRoutes.projects(q);
        if (r == null) r = ReviewRoutes.route(q);   // (2026-12-09) a video's reviews: comments pinned to a time
        if (r == null) r = ReelRoutes.reels(q);
        if (r == null) r = IdeaRoutes.route(q);
        if (r == null) r = CaptionLibraryRoutes.route(q);
        if (r == null) r = CardRoutes.route(q);   // a project's and a video's video cards
        if (r == null) r = VariantRoutes.route(q);   // (2026-12-03) an image's variants
        if (r == null) r = MediaRoutes.route(q);
        if (r == null) r = CatalogVideoRoutes.route(q);   // Catalog → Videos: rename, tags, delete
        if (r == null) r = TemplateRoutes.route(q);
        if (r == null) r = InstructionRoutes.instructions(q);   // the owner's own rules for AI agents (Concepts → User's instructions)
        if (r == null) r = InstructionRoutes.styles(q);   // User's instructions → Creation style
        if (r == null) r = InstructionRoutes.guides(q);   // User's instructions → Guides
        if (r == null) r = MovementRoutes.route(q);   // Catalog → Templates → Movements
        if (r == null) r = PoseRoutes.route(q);   // Catalog → Templates → Poses
        if (r == null) r = AspectRoutes.route(q);   // Catalog → Templates → Movable aspects
        if (r == null) r = BinRoutes.route(q);   // Settings → Recently deleted
        if (r == null) r = LocalModelRoutes.route(q);   // locally hosted tools and models (Connections → Locally hosted)
        if (r == null) r = BackupRoutes.route(q);
        return r;
    }
}
