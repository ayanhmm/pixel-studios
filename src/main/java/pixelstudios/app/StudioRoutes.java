package pixelstudios.app;

import pixelstudios.catalog.VariantRoutes;
import pixelstudios.catalog.MovementRoutes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.Ideas;
import pixelstudios.ai.LocalModels;
import pixelstudios.ai.Reviews;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.MediaRoutes;
import pixelstudios.catalog.Poses;
import pixelstudios.connections.SiteRoutes;
import pixelstudios.connections.Sites;
import pixelstudios.app.ProjectRoutes;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.templates.TemplateRoutes;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.app.ReelRoutes;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.store.backup.Backup;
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
    static Resp locked(Req q) throws IOException {
        Map<String, Object> body = q.body();
        if (q.is("GET", "state")) return Resp.ok(ApiState.publicState());
        if (q.is("GET", "outline")) return Resp.ok(ApiState.outline(q.query().get("since")));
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
        if (q.is("GET", "ideas")) return Resp.ok(U.obj("ids", Ideas.find(q.query().getOrDefault("q", ""))));   // search all the notes

        if (q.is("GET", "docs", "human")) {   // the guide shown in Instructions (the other guides that are files of their own are add-ons')
            String name = "README.md";
            Path f = Config.APP.resolve(name);
            boolean exists = Files.exists(f);
            return Resp.ok(U.obj("name", name, "text", exists ? Files.readString(f) : "",
                    "updated", exists ? U.stamp(Files.getLastModifiedTime(f).toMillis()) : U.stamp()));
        }

        if (q.is("POST", "settings")) {
            Map<String, Object> s = StoreLoader.loadSettings();
            if (body.containsKey("watch_folders")) {
                List<Object> folders = new ArrayList<>();
                for (Object x : U.list(body.get("watch_folders"))) if (x != null && !x.toString().isBlank()) folders.add(x.toString().strip());
                s.put("watch_folders", folders);
            }
            if (body.containsKey("ffmpeg_threads")) {
                long t = body.get("ffmpeg_threads") instanceof Number n ? n.longValue() : Long.parseLong(body.get("ffmpeg_threads").toString());
                s.put("ffmpeg_threads", Math.max(1, Math.min(8, t)));
            }
            if (body.containsKey("accept_unknown_source")) s.put("accept_unknown_source", U.truthy(body.get("accept_unknown_source")));
            if (body.containsKey("custom_sizes")) {   // the owner's own sizes for crop versions: [{id, name, width, height}]
                List<Object> sizes = new ArrayList<>();
                List<String> ids = new ArrayList<>();
                for (Object o : U.list(body.get("custom_sizes"))) {
                    Map<String, Object> c = U.map(o);
                    String name = U.str(c, "name").strip(), id = U.str(c, "id");
                    if (name.isEmpty() || name.length() > 40) return Resp.err(400, "A custom size needs a name of at most 40 characters.");
                    String bad = Model.sizeError(c.get("width"), c.get("height"));
                    if (bad != null) return Resp.err(400, name + ": " + bad + ".");
                    if (!id.matches("[a-z0-9-]{1,40}") || ids.contains(id)) id = U.newId("s");
                    ids.add(id);
                    sizes.add(U.obj("id", id, "name", name, "width", (long) U.num(c, "width"), "height", (long) U.num(c, "height")));
                }
                if (sizes.size() > 50) return Resp.err(400, "At most 50 custom sizes.");
                s.put("custom_sizes", sizes);
            }
            if (body.containsKey("autosave")) {   // seconds; 0 = off
                long a = body.get("autosave") instanceof Number n ? n.longValue() : Long.parseLong(body.get("autosave").toString());
                s.put("autosave", Math.max(0, Math.min(3600, a)));
            }
            StoreFiles.writeJson(Store.settingsPath(), s);
            return Resp.ok(U.map(ApiState.publicState().get("config")));
        }
        if (q.is("POST", "reveal-data")) {
            U.run("open", Config.UD.toString());
            return Resp.ok(U.obj("ok", true));
        }

        Resp r = Sites.route(q);
        if (r == null) r = SiteRoutes.sites(q);
        if (r == null) r = Story.projectRoute(q);   // a project's common characters and places
        if (r == null) r = ProjectRoutes.projects(q);
        if (r == null) r = Reviews.route(q);   // (2026-12-09) a video's reviews: comments pinned to a time
        if (r == null) r = ReelRoutes.reels(q);
        if (r == null) r = Ideas.route(q);
        if (r == null) r = Extras.libraryRoute(q);
        if (r == null) r = Cards.route(q);   // a project's and a video's video cards
        if (r == null) r = VariantRoutes.route(q);   // (2026-12-03) an image's variants
        if (r == null) r = MediaRoutes.route(q);
        if (r == null) r = Videos.route(q);   // Catalog → Videos: rename, tags, delete
        if (r == null) r = TemplateRoutes.route(q);
        if (r == null) r = Instructions.route(q);   // the owner's own rules for AI agents (Concepts → User's instructions)
        if (r == null) r = Styles.route(q);   // User's instructions → Creation style
        if (r == null) r = Guides.route(q);   // User's instructions → Guides
        if (r == null) r = MovementRoutes.route(q);   // Catalog → Templates → Movements
        if (r == null) r = Poses.route(q);   // Catalog → Templates → Poses
        if (r == null) r = Aspects.route(q);   // Catalog → Templates → Movable aspects
        if (r == null) r = BinRoutes.route(q);   // Settings → Recently deleted
        if (r == null) r = LocalModels.route(q);   // locally hosted tools and models (Connections → Locally hosted)
        if (r == null) r = Backup.route(q);
        return r;
    }
}
