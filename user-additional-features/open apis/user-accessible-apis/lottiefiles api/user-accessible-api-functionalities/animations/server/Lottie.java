package pixelstudios.addons.openapis.lottiefiles.animations;

import pixelstudios.addons.openapis.api.OpenApiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.http.Response;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * LottieFiles (free animations made by animators, no account or key): find animations and save one into your images
 * (Catalog → Images) as a picture (its still preview) plus its animation file, so scenes can play it as a thing.
 *
 * <p>Its address is {@code lottieApi} in addresses.json (LottieFiles' public GraphQL search). Searches and downloads are
 * made by the studio (never the page), outside the lock. Free animations there use the Lottie Simple License: free for
 * commercial use, credit not required (the studio keeps a credit line anyway), not to be resold as animations. Hidden
 * unless asked for: user-interface animations (loaders, buttons, ticks…), and anything that looks like a brand, logo or
 * famous character (a file is only as safe as its uploader). Animations that point at outside picture files, or are
 * bigger than {@link #MAX_BYTES}, aren't saved. Scenes play them with lottie-web's light build, which never runs code
 * from a file (no expressions).
 *
 * <p>GET /api/lottie/search?q=&amp;sort=best|downloads|likes&amp;ui=1&amp;brands=1&amp;after= and, worked out by the studio
 * from each result (LottieFiles' public search takes only words): maxkb= (largest file, in KB; 3 MB at most),
 * minfps= (smoothest: at least this many frames a second), creator= (only this animator's, by username, for one style);
 * POST /api/lottie/save {id, tags?, allow?: true}.
 */
final class Lottie {
    private Lottie() {}

    static final long MAX_BYTES = 3L * 1024 * 1024;
    static final String LICENCE = "Lottie Simple License";
    /** (code review 2026-12-08 #47) its licence page, from addresses.json (lottieLicence). */
    static String licenceUrl() { return LottieSettings.licenceUrl(); }
    private static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final String FIELDS = "id name url gifUrl jsonUrl imageUrl lottieFileSize frameRate downloads likesCount createdBy { username firstName lastName }";
    /** Words in a name that mean a user-interface animation, not a thing for a scene. */
    static final Pattern UI = Pattern.compile("\\b(load(ing|er)?|preloader|spinner|progress|button|toggle|switch|checkbox|check ?mark|success|error|fail(ed)?|404|notification|onboarding|login|sign ?up|log ?in|menu|hamburger|scroll|swipe|tap|click|search bar|ui|ux|app|website|web|dashboard|payment|otp|empty state|no data|confetti)\\b");
    /** Words in a name that mean a brand, logo or famous character. */
    static final Pattern BRAND = Pattern.compile("\\b(logo|logos|brand|instagram|facebook|youtube|whatsapp|twitter|tiktok|snapchat|telegram|linkedin|google|apple|android|microsoft|amazon|netflix|spotify|nike|adidas|coca ?cola|pepsi|mcdonald'?s?|disney|marvel|dc|pixar|pokemon|pikachu|mickey|minnie|spider ?man|batman|superman|iron ?man|hulk|avengers|mario|sonic|minions?|barbie|hello kitty|doraemon|shin ?chan|naruto|goku|bitcoin|ethereum|binance|paypal|visa|mastercard)\\b");

    static String api() { return LottieSettings.api(); }
    private static Map<String, Object> gql(String query, Map<String, Object> vars) throws Net.PubError {
        byte[] body = Json.write(Util.obj(Keys.QUERY, query, OpenApiKeys.VARIABLES, vars)).getBytes(StandardCharsets.UTF_8);
        Net.Res r = Net.request("POST", api(), Map.of("Content-Type", "application/json", "Accept", "application/json", "User-Agent", UA), Net.bytes(body), 30);
        if (r.status() == 429) throw new Net.PubError("LottieFiles says too many searches for now. Try again in a minute.");
        if (r.status() != 200) throw new Net.PubError("LottieFiles answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("LottieFiles sent something unexpected.");
        List<Map<String, Object>> errs = Util.maps(m.get(Keys.ERRORS));
        if (!(m.get(Keys.DATA) instanceof Map<?, ?>) || (!errs.isEmpty() && Util.map(m.get(Keys.DATA)).values().stream().allMatch(java.util.Objects::isNull)))
            throw new Net.PubError(errs.isEmpty() ? "LottieFiles sent something unexpected." : "LottieFiles said: " + Util.str(errs.get(0), Keys.MESSAGE));
        return Util.map(Util.map(m).get(Keys.DATA));
    }

    /** A file from LottieFiles as text, at most max bytes (tooBig: the IllegalArgumentException's message, answered as 400),
     *  or null when it couldn't be downloaded. */
    static String capped(String url, long max, String tooBig) throws IOException, InterruptedException {
        Path f = Files.createTempFile("pixel-lottie-", ".json");
        try {
            java.net.http.HttpResponse<java.io.InputStream> r = Net.fetchFile(url, api(), Map.of("User-Agent", UA), java.time.Duration.ofSeconds(60));
            if (r.statusCode() != 200) { r.body().close(); return null; }
            try { Net.copyCapped(r.body(), f, max, tooBig); } catch (IOException e) { if (tooBig.equals(e.getMessage())) throw new IllegalArgumentException(tooBig, e); throw e; }
            return Files.readString(f, StandardCharsets.UTF_8);
        } finally { Util.deleteQuietly(f); }
    }

    static boolean ui(String name) { return UI.matcher(name.toLowerCase(Locale.ROOT)).find(); }
    static boolean brand(String name) { return BRAND.matcher(name.toLowerCase(Locale.ROOT)).find(); }

    /** An address on LottieFiles' own file servers (addresses.json: lottieFileHosts, "*" standing for letters, digits and
     *  "-"), or on the server lottieApi points at (never anywhere else). */
    static boolean theirs(String url) {
        for (String h : LottieSettings.fileHosts().trim().split("\\s+"))
            if (!h.isEmpty() && url.matches("https://" + java.util.Arrays.stream(h.split("\\*", -1)).map(Pattern::quote).collect(java.util.stream.Collectors.joining("[0-9a-z-]*")) + "/.+")) return true;
        try {
            java.net.URI a = java.net.URI.create(api()), u = java.net.URI.create(url);
            return u.getScheme() != null && u.getScheme().equals(a.getScheme()) && u.getHost() != null && u.getHost().equals(a.getHost()) && u.getPort() == a.getPort();
        } catch (IllegalArgumentException e) { return false; }
    }

    /** One animation as the page sees it. */
    static Map<String, Object> out(Map<String, Object> n) {
        Map<String, Object> by = Util.map(n.get(OpenApiKeys.CREATED_BY));
        String name = Util.str(n, Keys.NAME).strip(), creator = (Util.str(by, OpenApiKeys.FIRST_NAME) + " " + Util.str(by, OpenApiKeys.LAST_NAME)).replace("null", "").strip();
        if (creator.isEmpty()) creator = Util.str(by, Keys.USERNAME).replaceFirst("^/", "");
        if (name.isEmpty()) name = "Animation " + Util.str(n, Keys.ID);
        boolean b = brand(name);
        return Util.obj(Keys.ID, n.get(Keys.ID), Keys.NAME, name.length() > 80 ? name.substring(0, 80) : name, OpenApiKeys.LANDING, Util.str(n, Keys.URL), OpenApiKeys.GIF, Util.str(n, OpenApiKeys.GIF_URL),
                Keys.THUMB, Util.str(n, OpenApiKeys.IMAGE_URL), Keys.SIZE, Util.number(n.get(OpenApiKeys.LOTTIE_FILE_SIZE)), Keys.FPS, Util.number(n.get(OpenApiKeys.FRAME_RATE)), OpenApiKeys.DOWNLOADS, Util.number(n.get(OpenApiKeys.DOWNLOADS)), Keys.LIKES, Util.number(n.get(OpenApiKeys.LIKES_COUNT)),
                OpenApiKeys.CREATOR, creator, OpenApiKeys.CREATOR_USERNAME, Util.str(by, Keys.USERNAME).replaceFirst("^/", ""), OpenApiKeys.LICENSE, "lottie", OpenApiKeys.LICENSE_NAME, LICENCE, OpenApiKeys.LICENSE_URL, licenceUrl(),
                Keys.CREDIT, "“" + name + "”" + (creator.isEmpty() ? "" : " by " + creator) + ", " + LICENCE + ", via LottieFiles" + (Util.str(n, Keys.URL).isEmpty() ? "" : " (" + Util.str(n, Keys.URL) + ")"),
                OpenApiKeys.UI, ui(name), OpenApiKeys.SAFE, !b,
                Keys.WARNING, b ? "Looks like a brand, logo or famous character: it may belong to someone else whatever licence it shows. Use it only if it's yours or allowed." : "");
    }

    static Response search(Map<String, String> q) {
        String words = q.getOrDefault(Keys.Q, "").strip();
        if (words.isEmpty() || words.length() > 200) return Response.err(400, "Type what to search for.");
        if (api().isEmpty()) return Response.err(400, "lottieApi isn't set in its add-on's addresses.json.");
        boolean showUi = "1".equals(q.get(OpenApiKeys.UI)), showBrands = "1".equals(q.get(OpenApiKeys.BRANDS));
        long maxBytes = MAX_BYTES;
        double minFps = 0;
        try {
            if (!q.getOrDefault(OpenApiKeys.MAXKB, "").isBlank()) maxBytes = Math.min(MAX_BYTES, Math.max(1, Long.parseLong(q.get(OpenApiKeys.MAXKB).strip())) * 1024);
            if (!q.getOrDefault(OpenApiKeys.MINFPS, "").isBlank()) minFps = Math.max(0, Math.min(120, Double.parseDouble(q.get(OpenApiKeys.MINFPS).strip())));
        } catch (NumberFormatException e) { return Response.err(400, "maxkb and minfps must be numbers"); }
        String creator = q.getOrDefault(OpenApiKeys.CREATOR, "").strip().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
        if (!creator.matches("[a-z0-9_.-]{0,60}")) return Response.err(400, "creator must be a LottieFiles username");
        String sort = List.of("downloads", "likes").contains(q.getOrDefault(OpenApiKeys.SORT, "")) ? q.get(OpenApiKeys.SORT) : "best";
        String after = q.getOrDefault(Keys.AFTER, "");
        if (!after.matches("[A-Za-z0-9+/=]{0,200}")) after = "";
        try {
            Map<String, Object> vars = Util.obj(Keys.Q, words, Keys.FIRST, 40L);
            if (!after.isEmpty()) vars.put(Keys.AFTER, after);
            Map<String, Object> d = gql("query($q: String!, $first: Int, $after: String) { searchPublicAnimations(query: $q, first: $first, after: $after) { pageInfo { hasNextPage endCursor } edges { node { " + FIELDS + " } } } }", vars);
            Map<String, Object> s = Util.map(d.get(OpenApiKeys.SEARCH_PUBLIC_ANIMATIONS)), page = Util.map(s.get(OpenApiKeys.PAGE_INFO));
            List<Map<String, Object>> res = new ArrayList<>();
            int hidden = 0;
            for (Map<String, Object> e : Util.maps(s.get(OpenApiKeys.EDGES))) {
                Map<String, Object> o = out(Util.map(e.get(OpenApiKeys.NODE)));
                if ((!showUi && Util.truthy(o, OpenApiKeys.UI)) || (!showBrands && !Util.truthy(o, OpenApiKeys.SAFE)) || Util.num(o, Keys.SIZE) > maxBytes
                        || (minFps > 0 && Util.num(o, Keys.FPS) < minFps) || (!creator.isEmpty() && !Util.str(o, OpenApiKeys.CREATOR_USERNAME).toLowerCase(Locale.ROOT).equals(creator))) { hidden++; continue; }
                res.add(o);
            }
            if (!sort.equals("best")) res.sort(Comparator.comparingDouble((Map<String, Object> o) -> -Util.num(o, sort)));
            return Response.ok(Util.obj(Keys.RESULTS, new ArrayList<Object>(res), Keys.HIDDEN, (long) hidden, OpenApiKeys.NEXT, Util.truthy(page, OpenApiKeys.HAS_NEXT_PAGE) ? Util.str(page, OpenApiKeys.END_CURSOR) : null));
        } catch (Net.PubError | RuntimeException e) {
            return Response.err(502, "Couldn't search LottieFiles: " + e.getMessage());
        }
    }

    /** Why an animation file can't be used, or null: it must be Lottie JSON with layers, and carry its pictures inside. */
    static String badFile(Object v) {
        if (!(v instanceof Map<?, ?> raw)) return "It isn't a Lottie animation.";
        Map<String, Object> m = Util.map(raw);
        if (!(m.get(Keys.LAYERS) instanceof List<?>) || Util.num(m, Keys.W) <= 0 || Util.num(m, Keys.H) <= 0 || Util.num(m, OpenApiKeys.FR) <= 0) return "It isn't a Lottie animation.";
        for (Map<String, Object> a : Util.maps(m.get(OpenApiKeys.ASSETS)))
            if (a.containsKey(OpenApiKeys.P) && !Util.str(a, OpenApiKeys.P).startsWith("data:")) return "It uses picture files kept outside the animation, so it can't be played here.";
        return null;
    }

    static Response save(Map<String, Object> body) {
        long id = (long) Util.num(body, Keys.ID);
        if (id <= 0) return Response.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        for (String t : List.of("animated")) if (!tags.contains(t)) {   // that it moves (where it came from is its source)
            if (tags.size() >= MediaDetails.MAX_TAGS) tags.remove(tags.size() - 1);
            tags.add(t);
        }
        synchronized (Store.LOCK) {   // saved before: the same animation
            for (Map<String, Object> x : Store.IMAGES.values())
                if ((long) Util.num(x, OpenApiKeys.LOTTIE_ID) == id && !Util.str(x, Keys.LOTTIE).isEmpty()) return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(x), OpenApiKeys.EXISTING, true));
        }
        Path poster = null;
        try {
            Map<String, Object> n = Util.map(gql("query($id: Int!) { publicAnimation(id: $id) { " + FIELDS + " } }", Util.obj(Keys.ID, id)).get(OpenApiKeys.PUBLIC_ANIMATION));   // its details from LottieFiles itself, not from the page
            if (n.isEmpty()) return Response.err(404, "LottieFiles has no such animation (any more).");
            Map<String, Object> o = out(n);
            if (!Util.truthy(o, OpenApiKeys.SAFE) && !Util.truthy(body, Keys.ALLOW)) return Response.err(400, Util.str(o, Keys.WARNING) + " Save it anyway only if that's fine for this use.");
            String json = Util.str(n, OpenApiKeys.JSON_URL), still = Util.str(n, OpenApiKeys.IMAGE_URL);
            if (!theirs(json)) return Response.err(400, "LottieFiles has no animation file for this one.");
            String text = capped(json, MAX_BYTES, "Its animation file is over " + MAX_BYTES / 1_000_000 + " MB.");   // (code review 2026-12-08 #47) stopped at the cap, not read whole first
            if (text == null) return Response.err(502, "Its animation file couldn't be downloaded.");
            Object anim;
            try { anim = Json.parse(text); } catch (RuntimeException e) { return Response.err(400, "It isn't a Lottie animation."); }
            String bad = badFile(anim);
            if (bad != null) return Response.err(400, bad);
            byte[] stillBytes = null;
            if (theirs(still)) {
                Path s = Files.createTempFile("pixel-lottie-still-", ".bin");
                try (var in = Net.fetchFile(still, api(), Map.of("User-Agent", UA), java.time.Duration.ofSeconds(60)).body()) {
                    Net.copyCapped(in, s, 15_000_000, "too big");
                    stillBytes = Files.readAllBytes(s);
                } catch (IOException | IllegalArgumentException e) { stillBytes = null; }
                finally { Util.deleteQuietly(s); }
            }
            if (stillBytes == null) return Response.err(502, "Its preview picture couldn't be downloaded.");
            poster = Files.createTempFile("pixel-lottie-", ".png");
            Files.write(poster, stillBytes);
            Map<String, Object> am = Util.map(anim);
            synchronized (Store.LOCK) {
                String name = Util.str(o, Keys.NAME);
                Path f = MediaStore.freeFile(SavedAnimations.dir(), name, ".json");
                Files.writeString(f, text);
                String saved = Images.save(poster, "x.png", "library", name, 1024);
                Map<String, Object> img = MediaStore.addImage(name, saved, "lottiefiles", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) img.put(k, o.get(k));
                img.put(Keys.LOTTIE, UserData.relative(f));
                img.put(OpenApiKeys.LOTTIE_ID, id);
                img.put(OpenApiKeys.LOTTIE_INFO, Util.obj(Keys.WIDTH, (long) Util.num(am, Keys.W), Keys.HEIGHT, (long) Util.num(am, Keys.H), Keys.FPS, Util.num(am, OpenApiKeys.FR),
                        OpenApiKeys.SECONDS, Math.round((Util.num(am, OpenApiKeys.OP) - Util.num(am, OpenApiKeys.IP)) / Util.num(am, OpenApiKeys.FR) * 10) / 10.0));
                if (!Util.truthy(o, OpenApiKeys.SAFE)) img.put(OpenApiKeys.LICENSE_WARNING, Util.str(o, Keys.WARNING));
                MediaStore.saveImageAndIndex(img);
                return Response.ok(Util.obj(Keys.IMAGE, Library.imageOut(img), OpenApiKeys.EXISTING, false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Response.saveFailed(e, "LottieFiles");
        } finally {
            Util.deleteQuietly(poster);
        }
    }
}
