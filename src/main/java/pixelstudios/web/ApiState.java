package pixelstudios.web;

import pixelstudios.videos.api.VideoFiles;
import pixelstudios.util.Keys;
import pixelstudios.projects.ProjectFolders;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.SiteData;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.Generate;
import pixelstudios.ai.Ideas;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.catalog.Poses;
import pixelstudios.store.Accounts;
import pixelstudios.connections.Sites;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.AlertLimits;
import pixelstudios.templates.Templates;
import pixelstudios.videos.Extras;
import pixelstudios.videos.Model;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.config.Fonts;
import pixelstudios.util.Util;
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
    public static Map<String, Object> publicState() { return publicState(false); }

    /**
     * (2026-12-28) light (GET /api/state?light=1): the same, but each video and idea as a list shows it (GET /api/outline's
     * form: clips as {id, status}, no script, short publish details, light: true); GET /api/reels/<id> has the rest.
     * The full answer stays the default: outside agents read it.
     */
    public static Map<String, Object> publicState(boolean light) {
        Map<String, Object> st = baseState();
        List<Object> reelsOut = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) reelsOut.add(light ? Model.reelLight(r) : Model.reelOut(r));
        st.put(Keys.REELS, reelsOut);
        st.put(Keys.IDEAS, light ? Ideas.light() : Ideas.list());
        if (light) st.put(Keys.LIGHT, true);
        return st;
    }

    private static List<Map<String, Object>> reelsNewestFirst() {
        List<Map<String, Object>> reels = new ArrayList<>(Store.REELS.values());
        reels.sort(Comparator.comparing((Map<String, Object> x) -> Util.str(x, Keys.CREATED)).reversed());
        return reels;
    }

    /** When the page's code last changed (static/js/): an open page that loaded older code offers to reload. */
    static long pageVersion() {
        // (review 2026-12-23) Kept for a few seconds: this walks every file in static/js (about 100 of them) and asks
        // each its time, and it ran on every answer that wasn't "nothing changed" — with the page asking every 2 s.
        // It only moves when someone edits the page's code, so a short memory costs nothing and saves the walk.
        long now = System.nanoTime();
        long[] seen = PAGE_VERSION;
        if (seen[1] != 0 && now - seen[1] < PAGE_VERSION_FOR) return seen[0];
        long found = walkPageVersion();
        synchronized (PAGE_VERSION) { PAGE_VERSION[0] = found; PAGE_VERSION[1] = now; }
        return found;
    }

    /** {newest file time, when we looked}; looked up again after PAGE_VERSION_FOR. */
    private static final long[] PAGE_VERSION = new long[2];
    private static final long PAGE_VERSION_FOR = java.time.Duration.ofSeconds(5).toNanos();

    private static long walkPageVersion() {
        long newest = 0;
        for (Path root : List.of(Config.staticDir().resolve("js"))) {
            if (!Files.exists(root)) continue;
            try (var files = Files.walk(root)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) newest = Math.max(newest, Files.getLastModifiedTime(f).toMillis());
            } catch (IOException e) { /* a file being replaced: the next look sees it */ }
        }
        return newest;
    }

    /**
     * (review 2026-12-23) The parts of the answer that are worked out fresh every time, so they cannot be left out when
     * nothing in user-data/ has changed: a site's "how much of it is used" is counted per request, and the config block
     * carries how many changes are waiting, when it last saved and the page's version. Everything else below is read
     * from files, and a change to any of them moves StoreChanges.globalRev, which is what `full` is worked out from.
     */
    private static Map<String, Object> liveState() {
        Map<String, Object> st = new LinkedHashMap<>();
        // only the one field of a site that is counted per request, not the 85 KB of site definitions around it: the
        // page puts these onto the sites it already holds (core/addons.js)
        Map<String, Object> used = new LinkedHashMap<>();
        for (Map<String, Object> x : SiteData.allSites().values()) {
            String sid = Util.str(x, Keys.ID);
            Map<String, Object> l = Sites.limit(sid);
            used.put(sid, Sites.used(sid, Util.str(l, ConnectionKeys.PER).isEmpty() ? "day" : Util.str(l, ConnectionKeys.PER)));
        }
        st.put(Keys.SITE_USED, used);
        st.put(Keys.CONFIG, configOut(StoreLoader.loadSettings()));
        return st;
    }

    /** Sites, projects, accounts and settings: read from files, except the live parts above. */
    private static Map<String, Object> baseState() {
        Map<String, Object> s = StoreLoader.loadSettings();
        List<Object> sites = sitesOut();
        Map<String, Object> st = new LinkedHashMap<>();
        st.put(Keys.SITES, sites);
        return finishBase(st, s);
    }

    /** Each site as the page reads it, with its limit and how much of it is used (counted now). */
    private static List<Object> sitesOut() {
        List<Object> sites = new ArrayList<>();
        for (Map<String, Object> x : SiteData.allSites().values()) {
            Map<String, Object> o = new LinkedHashMap<>(x);
            o.put(Keys.MATCH_DOMAINS, Config.sortedDomains(x));
            if (Config.BY_MEDIA.contains(Config.siteKind(x))) o.put(Keys.MEDIA, Config.siteMedia(x));   // what a scorer or remover works on
            // where its watermark is: the owner's own areas, else the researched default (with a note on how sure it is)
            String sid = Util.str(x, Keys.ID);
            Map<String, Object> dflt = Util.map(SiteData.watermarkDefaults().get(sid));
            o.put(Keys.WATERMARKS, SiteData.siteAreas(sid));
            o.put(Keys.WATERMARKS_OWN, Store.SITE_MARKS.containsKey(sid));
            o.put(Keys.WATERMARKS_DEFAULT, Util.list(dflt.get(Keys.AREAS)));
            o.put(Keys.WATERMARKS_NOTE, Util.str(dflt, Keys.NOTE));
            o.put(Keys.WATERMARKS_BY_SHAPE, Store.SITE_SHAPE_MARKS.getOrDefault(sid, Map.of()));   // its own areas for one shape of video
            double[] tr = SiteData.siteTrim(sid);
            o.put(Keys.TRIM_START, tr[0]);
            o.put(Keys.TRIM_END, tr[1]);
            o.put(Keys.TIMES, SiteData.siteTimes(sid));   // the parts of its videos with a mark on the whole picture
            o.put(Keys.TIMES_NOTE, Util.str(dflt, Keys.TIMES_NOTE));
            o.put(Keys.TRIM_OWN, Store.SITE_TRIMS.containsKey(sid));
            Sites.addOut(sid, o);   // its limit, how much of it is used, its icon
            sites.add(o);
        }
        return sites;
    }

    /** The rest of the base: everything read from files. */
    private static Map<String, Object> finishBase(Map<String, Object> st, Map<String, Object> s) {
        List<Map<String, Object>> projects = new ArrayList<>(Store.PROJECTS.values());
        List<Object> order = Util.list(Store.LAYOUT.get(Keys.ORDER));   // the owner's order (drag and drop); new ones go last, oldest first
        projects.sort(Comparator.comparing((Map<String, Object> p) -> { int i = order.indexOf(Util.str(p, Keys.ID)); return i < 0 ? Integer.MAX_VALUE : i; })
                .thenComparing(p -> Util.str(p, Keys.CREATED)));
        List<Object> projOut = new ArrayList<>();
        for (Map<String, Object> p : projects) projOut.add(Cards.decorate(p));   // its cards say whether they need generating
        st.put(Keys.PROJECTS, projOut);
        st.put(Keys.FOLDERS, ProjectFolders.all());
        List<Object> marks = new ArrayList<>();
        for (Object w : Brand.all()) marks.add(Brand.out(Util.map(w)));
        st.put(Keys.WATERMARKS, marks);   // the saved ones; making and stamping them is the watermarks add-on's
        st.put(Keys.WATERMARK_FOLDERS, AddOns.watermarks() == null ? List.of() : AddOns.watermarks().folders());
        st.put(Keys.WATERMARK_FONTS, Fonts.out());   // templates' font settings too
        st.put(Keys.RENDER_OPTIONS, Scenes.options());
        st.put(Keys.ADDONS, AddOnData.out());   // (2026-12-03) the add-ons installed (user-additional-features/)
        st.put("addons_off_by_you", FeatureFlagRoutes.offByYou());
        st.put("tag_ids", pixelstudios.catalog.TagIds.all());   // (2026-12-21) tag words → id: addresses filter by tag ids   // (2026-12-21) left out by the person's own switch in Site Settings → Feature flags
        st.put(Keys.VOICE_EMOTIONS, Deliveries.byName());   // the dialogue deliveries, by name (Catalog → Audio → Dialogue delivery)
        st.put(Keys.VOICE_SAMPLES, VoiceSamples.list());   // (2026-12-31) Catalog → Audio → Voice samples
        st.put(Keys.TEMPLATES, Templates.out());
        st.put(Keys.LOCAL_MODELS, Models.list());   // none without the locally hosted models add-on
        st.put(Keys.INSTRUCTIONS, Instructions.list());   // Concepts → User's instructions
        st.put(Keys.INSTRUCTION_TOPICS, Instructions.topics());
        st.put(Keys.STYLES, Styles.list());   // User's instructions → Creation style
        st.put(Keys.GUIDES, Guides.list());   // User's instructions → Guides (2026-12-01)
        st.put(Keys.GUIDE_TOPICS, Guides.topics());
        st.put(Keys.STYLE_HEADERS, Styles.headers());   // blocks and templates (Resources → Templates)
        st.put(Keys.LIBRARY, Extras.library());
        List<Object> aud = new ArrayList<>(), imgs = new ArrayList<>();
        for (Object a : Library.list(Store.AUDIO)) aud.add(Library.audioOut(Util.map(a)));
        for (Object a : Library.list(Store.IMAGES)) imgs.add(Library.imageOut(Util.map(a)));
        st.put(Keys.AUDIO, aud);
        st.put(Keys.IMAGES, imgs);
        st.put(Keys.IMAGE_TABS, MediaDetails.mediaTabs("images"));   // Catalog → Images, Audios, Videos: the owner's tabs beside "All …"
        st.put(Keys.AUDIO_TABS, MediaDetails.mediaTabs("audio"));
        st.put(Keys.VIDEO_TABS, MediaDetails.mediaTabs("videos"));
        st.put(Keys.MOVEMENTS, Movements.list());   // Catalog → Templates → Movements
        st.put(Keys.POSES, Poses.list());   // Catalog → Templates → Poses (2026-12-09)
        st.put(Keys.ASPECTS, Aspects.list());   // Catalog → Templates → Movable aspects
        st.put(Keys.VIDEOS, Videos.all());   // Catalog → Videos
        st.put(Keys.GENERATORS, Generate.generators());   // what can get a scene's picture or video from a prompt (BG / Images → Generate)
        st.put(Keys.VIDEO_QUALITIES, Videos.QUALITIES);
        st.put(Keys.ACCOUNTS, Accounts.allOut());
        for (AddOns.Platform p : AddOns.platforms()) st.putAll(p.state());   // (YouTube: its Google app)
        st.put(Keys.CONFIG, configOut(s));
        return st;
    }

    /** The config block: settings, and the counts worked out now (waiting changes, when it saved, the page's version). */
    private static Map<String, Object> configOut(Map<String, Object> s) {
        Map<String, Object> c = Util.obj(Keys.WATCH_FOLDERS, s.get(Keys.WATCH_FOLDERS), Keys.FFMPEG_THREADS, s.get(Keys.FFMPEG_THREADS),
                Keys.ACCEPT_UNKNOWN_SOURCE, s.getOrDefault(Keys.ACCEPT_UNKNOWN_SOURCE, true), Keys.AUTOSAVE, s.get(Keys.AUTOSAVE),
                Keys.CUSTOM_SIZES, Util.list(s.get(Keys.CUSTOM_SIZES)), Keys.UNSAVED, (long) StoreChanges.unsaved(), Keys.SAVED_AT, StoreChanges.savedAt(),
                Keys.INBOX, VideoFiles.get().downloads(null).toString(), Keys.USER_DATA, Config.ud().toString(), Keys.APP_DIR, Config.app().toString(), Keys.PAGE_VERSION, pageVersion());
        c.putAll(AddOnData.config());   // what add-ons add (the script inbox's count)
        c.put(AlertLimits.KEY, Util.map(s.get(AlertLimits.KEY)));   // (2027-01-02) the owner's alert limits (Site Settings), over the alerts list's
        c.put("features", FeatureFlagRoutes.featuresNow());   // (2026-12-24) built-in features on in this run (Developer tools)
        return c;
    }

    /**
     * What the page polls: everything it needs for lists, without the heavy parts (clips in full, scripts, publish
     * details, idea notes), which it fetches per item. With since=<rev> it answers {same: true} when nothing changed,
     * and otherwise only the videos that changed (reel_ids lists them all, in order, so the page can drop deleted ones).
     */
    static Map<String, Object> outline(String sinceText) {
        long rev = StoreChanges.rev(), since;
        try { since = sinceText == null ? 0 : Long.parseLong(sinceText); } catch (NumberFormatException e) { since = 0; }
        if (since == rev) return Util.obj(Keys.SAME, true, Keys.REV, rev);
        boolean full = since < StoreChanges.START || since > rev || since < StoreChanges.globalRev();
        // (review 2026-12-23) full already means "something the base is made of has changed" (globalRev). When it hasn't,
        // only the live parts go out and the page keeps what it has: the base is about 390 KB on an empty install, and it
        // was sent again for every change to anything, a scene's name included.
        Map<String, Object> st = full ? baseState() : liveState();
        List<Object> ids = new ArrayList<>(), out = new ArrayList<>();
        for (Map<String, Object> r : reelsNewestFirst()) {
            ids.add(r.get(Keys.ID));
            if (full || StoreChanges.reelRev(r) > since) out.add(Model.reelLight(r));
        }
        st.put(Keys.REV, rev);
        st.put(Keys.FULL, full);
        st.put(Keys.REEL_IDS, ids);
        st.put(Keys.REELS, out);
        st.put(Keys.IDEAS, Ideas.light());
        return st;
    }

    /** A file saved from a search keeps the words searched (body.q) as an alias, so searching them again finds it. */
    public static Response withAlias(Response r, String key, Map<String, Map<String, Object>> all, Map<String, Object> body) {
        if (r == null || r.status() != 200 || Util.str(body, Keys.Q).isBlank()) return r;
        Map<String, Object> out = Util.map(Util.map(r.body()).get(key));
        synchronized (Store.LOCK) {
            Map<String, Object> e = all.get(Util.str(out, Keys.ID));
            if (e == null || !MediaDetails.addAlias(e, Util.str(body, Keys.Q))) return r;
            if (key.equals("image")) MediaStore.saveImageAndIndex(e); else if (key.equals("audio")) MediaStore.saveAudio(e); else Videos.save(e);
            out.put(Keys.ALIASES, e.get(Keys.ALIASES));
        }
        return r;
    }
}
