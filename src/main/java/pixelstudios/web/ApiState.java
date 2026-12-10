package pixelstudios.web;

import pixelstudios.store.dao.VideoDao;
import pixelstudios.projects.ProjectFolders;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.SiteData;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.Generate;
import pixelstudios.ai.Ideas;
import pixelstudios.ai.LocalModels;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Sites;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreLoader;
import pixelstudios.templates.Templates;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.catalog.Videos;
import pixelstudios.voices.Voice;
import pixelstudios.config.Config;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Fonts;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The state and outline the page asks for. */
public final class ApiState {
    // ------------------------------------------------------------ state
    /** Everything, in full (agents and tests use this; the page polls the lighter GET /api/outline). */
    public static Map<String, Object> publicState() {
        Map<String, Object> st = baseState();
        List<Object> reelsOut = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) reelsOut.add(Model.reelOut(r));
        st.put("reels", reelsOut);
        st.put("ideas", Ideas.list());
        return st;
    }

    private static List<Map<String, Object>> reelsNewestFirst() {
        List<Map<String, Object>> reels = new ArrayList<>(Store.REELS.values());
        reels.sort(Comparator.comparing((Map<String, Object> x) -> U.str(x, "created")).reversed());
        return reels;
    }

    /** When the page's code last changed (static/js/): an open page that loaded older code offers to reload. */
    static long pageVersion() {
        long newest = 0;
        for (Path root : List.of(Config.STATIC.resolve("js"))) {
            if (!Files.exists(root)) continue;
            try (var files = Files.walk(root)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) newest = Math.max(newest, Files.getLastModifiedTime(f).toMillis());
            } catch (IOException e) { /* a file being replaced: the next look sees it */ }
        }
        return newest;
    }

    /** Sites, projects, accounts and settings: small, so always sent whole. */
    private static Map<String, Object> baseState() {
        Map<String, Object> s = StoreLoader.loadSettings();
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : SiteData.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put("match_domains", Config.sortedDomains(x));
            if (Config.BY_MEDIA.contains(Config.siteKind(x))) o.put("media", Config.siteMedia(x));   // what a scorer or remover works on
            // where its watermark is: the owner's own areas, else the researched default (with a note on how sure it is)
            String sid = U.str(x, "id");
            Map<String, Object> dflt = U.map(SiteData.watermarkDefaults().get(sid));
            o.put("watermarks", SiteData.siteAreas(sid));
            o.put("watermarks_own", Store.SITE_MARKS.containsKey(sid));
            o.put("watermarks_default", U.list(dflt.get("areas")));
            o.put("watermarks_note", U.str(dflt, "note"));
            o.put("watermarks_by_shape", Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));   // its own areas for one shape of video
            double[] tr = SiteData.siteTrim(sid);
            o.put("trim_start", tr[0]);
            o.put("trim_end", tr[1]);
            o.put("times", SiteData.siteTimes(sid));   // the parts of its videos with a mark on the whole picture
            o.put("times_note", U.str(dflt, "times_note"));
            o.put("trim_own", Store.SITE_TRIMS.containsKey(sid));
            Sites.addOut(sid, o);   // its limit, how much of it is used, its icon
            sites.add(o);
        }
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        List<Object> order = U.list(Store.LAYOUT.get("order"));   // the owner's order (drag and drop); new ones go last, oldest first
        projects.sort(Comparator.comparing((Map<String, Object> p) -> { int i = order.indexOf(U.str(p, "id")); return i < 0 ? Integer.MAX_VALUE : i; })
                .thenComparing(p -> U.str(p, "created")));
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("sites", sites);
        List<Object> projOut = new ArrayList<>();
        for (Map<String, Object> p : projects) projOut.add(Cards.decorate(p));   // its cards say whether they need generating
        st.put("projects", projOut);
        st.put("folders", ProjectFolders.all());
        List<Object> marks = new ArrayList<>();
        for (Object w : Brand.all()) marks.add(Brand.out(U.map(w)));
        st.put("watermarks", marks);   // the saved ones; making and stamping them is the watermarks add-on's
        st.put("watermark_folders", AddOns.watermarks() == null ? List.of() : AddOns.watermarks().folders());
        st.put("watermark_fonts", Fonts.out());   // templates' font settings too
        st.put("render_options", Scenes.options());
        st.put("addons", AddOnData.out());   // (2026-12-03) the add-ons installed (user-additional-features/)
        st.put("voice_emotions", Voice.DEFAULT_EMOTIONS);   // the emotion table every project starts with
        st.put("templates", Templates.out());
        st.put("local_models", LocalModels.list());
        st.put("instructions", Instructions.list());   // Concepts → User's instructions
        st.put("instruction_topics", Instructions.topics());
        st.put("styles", Styles.list());   // User's instructions → Creation style
        st.put("guides", Guides.list());   // User's instructions → Guides (2026-12-01)
        st.put("guide_topics", Guides.topics());
        st.put("style_headers", Styles.headers());   // blocks and templates (Resources → Templates)
        st.put("library", Extras.library());
        List<Object> aud = new ArrayList<>(), imgs = new ArrayList<>();
        for (Object a : Library.list(Store.AUDIO)) aud.add(Library.audioOut(U.map(a)));
        for (Object a : Library.list(Store.IMAGES)) imgs.add(Library.imageOut(U.map(a)));
        st.put("audio", aud);
        st.put("images", imgs);
        st.put("image_tabs", MediaDetails.mediaTabs("images"));   // Catalog → Images, Audios, Videos: the owner's tabs beside "All …"
        st.put("audio_tabs", MediaDetails.mediaTabs("audio"));
        st.put("video_tabs", MediaDetails.mediaTabs("videos"));
        st.put("movements", Movements.list());   // Catalog → Templates → Movements
        st.put("poses", Poses.list());   // Catalog → Templates → Poses (2026-12-09)
        st.put("aspects", Aspects.list());   // Catalog → Templates → Movable aspects
        st.put("videos", Videos.all());   // Catalog → Videos
        st.put("generators", Generate.generators());   // what can get a scene's picture or video from a prompt (BG / Images → Generate)
        st.put("video_qualities", Videos.QUALITIES);
        st.put("accounts", Accounts.allOut());
        for (AddOns.Platform p : AddOns.platforms()) st.putAll(p.state());   // (YouTube: its Google app)
        st.put("config", U.obj("watch_folders", s.get("watch_folders"), "ffmpeg_threads", s.get("ffmpeg_threads"),
                "accept_unknown_source", s.getOrDefault("accept_unknown_source", true), "autosave", s.get("autosave"),
                "custom_sizes", U.list(s.get("custom_sizes")), "unsaved", (long) StoreChanges.unsaved(), "saved_at", StoreChanges.savedAt(),
                "inbox", VideoDao.downloads(null).toString(), "user_data", Config.UD.toString(), "app_dir", Config.APP.toString(), "page_version", pageVersion()));
        U.map(st.get("config")).putAll(AddOnData.config());   // what add-ons add (the script inbox's count)
        return st;
    }

    /**
     * What the page polls: everything it needs for lists, without the heavy parts (clips in full, scripts, publish
     * details, idea notes), which it fetches per item. With since=<rev> it answers {same: true} when nothing changed,
     * and otherwise only the videos that changed (reel_ids lists them all, in order, so the page can drop deleted ones).
     */
    static Map<String, Object> outline(String sinceText) {
        long rev = StoreChanges.REV.get(), since;
        try { since = sinceText == null ? 0 : Long.parseLong(sinceText); } catch (NumberFormatException e) { since = 0; }
        if (since == rev) return U.obj("same", true, "rev", rev);
        boolean full = since < StoreChanges.START || since > rev || since < StoreChanges.globalRev();
        Map<String, Object> st = baseState();
        List<Object> ids = new ArrayList<>(), out = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) {
            ids.add(r.get("id"));
            if (full || StoreChanges.reelRev(r) > since) out.add(Model.reelLight(r));
        }
        st.put("rev", rev);
        st.put("full", full);
        st.put("reel_ids", ids);
        st.put("reels", out);
        st.put("ideas", Ideas.light());
        return st;
    }

    /** A file saved from a search keeps the words searched (body.q) as an alias, so searching them again finds it. */
    public static Resp withAlias(Resp r, String key, Map<String, Map<String, Object>> all, Map<String, Object> body) {
        if (r == null || r.status() != 200 || U.str(body, "q").isBlank()) return r;
        Map<String, Object> out = U.map(U.map(r.body()).get(key));
        synchronized (Store.LOCK) {
            Map<String, Object> e = all.get(U.str(out, "id"));
            if (e == null || !MediaDetails.addAlias(e, U.str(body, "q"))) return r;
            if (key.equals("image")) MediaStore.saveImageAndIndex(e); else if (key.equals("audio")) MediaStore.saveAudio(e); else Videos.save(e);
            out.put("aliases", e.get("aliases"));
        }
        return r;
    }
}
