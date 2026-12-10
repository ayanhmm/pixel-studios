package pixelstudios.addons.openapis.lottiefiles.animations;

import pixelstudios.store.dao.UserData;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.SavedAnimations;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Net;
import pixelstudios.util.U;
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
 * <p>Its address is {@code lottieApi} in settings.txt (LottieFiles' public GraphQL search). Searches and downloads are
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
    /** (code review 2026-12-08 #47) its licence page, from settings.txt (lottieLicence). */
    static String licenceUrl() { return Config.get("lottieLicence"); }
    private static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final String FIELDS = "id name url gifUrl jsonUrl imageUrl lottieFileSize frameRate downloads likesCount createdBy { username firstName lastName }";
    /** Words in a name that mean a user-interface animation, not a thing for a scene. */
    static final Pattern UI = Pattern.compile("\\b(load(ing|er)?|preloader|spinner|progress|button|toggle|switch|checkbox|check ?mark|success|error|fail(ed)?|404|notification|onboarding|login|sign ?up|log ?in|menu|hamburger|scroll|swipe|tap|click|search bar|ui|ux|app|website|web|dashboard|payment|otp|empty state|no data|confetti)\\b");
    /** Words in a name that mean a brand, logo or famous character. */
    static final Pattern BRAND = Pattern.compile("\\b(logo|logos|brand|instagram|facebook|youtube|whatsapp|twitter|tiktok|snapchat|telegram|linkedin|google|apple|android|microsoft|amazon|netflix|spotify|nike|adidas|coca ?cola|pepsi|mcdonald'?s?|disney|marvel|dc|pixar|pokemon|pikachu|mickey|minnie|spider ?man|batman|superman|iron ?man|hulk|avengers|mario|sonic|minions?|barbie|hello kitty|doraemon|shin ?chan|naruto|goku|bitcoin|ethereum|binance|paypal|visa|mastercard)\\b");

    static String api() { return Config.get("lottieApi").replaceAll("/+$", ""); }
    private static Map<String, Object> gql(String query, Map<String, Object> vars) throws Net.PubError {
        byte[] body = Json.write(U.obj("query", query, "variables", vars)).getBytes(StandardCharsets.UTF_8);
        Net.Res r = Net.request("POST", api(), Map.of("Content-Type", "application/json", "Accept", "application/json", "User-Agent", UA), Net.bytes(body), 30);
        if (r.status() == 429) throw new Net.PubError("LottieFiles says too many searches for now. Try again in a minute.");
        if (r.status() != 200) throw new Net.PubError("LottieFiles answered " + r.status() + ".");
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        if (!(v instanceof Map<?, ?> m)) throw new Net.PubError("LottieFiles sent something unexpected.");
        List<Map<String, Object>> errs = U.maps(m.get("errors"));
        if (!(m.get("data") instanceof Map<?, ?>) || (!errs.isEmpty() && U.map(m.get("data")).values().stream().allMatch(java.util.Objects::isNull)))
            throw new Net.PubError(errs.isEmpty() ? "LottieFiles sent something unexpected." : "LottieFiles said: " + U.str(errs.get(0), "message"));
        return U.map(U.map(m).get("data"));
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
        } finally { U.deleteQuietly(f); }
    }

    static boolean ui(String name) { return UI.matcher(name.toLowerCase(Locale.ROOT)).find(); }
    static boolean brand(String name) { return BRAND.matcher(name.toLowerCase(Locale.ROOT)).find(); }

    /** An address on LottieFiles' own file servers (settings.txt: lottieFileHosts, "*" standing for letters, digits and
     *  "-"), or on the server lottieApi points at (never anywhere else). */
    static boolean theirs(String url) {
        for (String h : Config.get("lottieFileHosts").trim().split("\\s+"))
            if (!h.isEmpty() && url.matches("https://" + java.util.Arrays.stream(h.split("\\*", -1)).map(Pattern::quote).collect(java.util.stream.Collectors.joining("[0-9a-z-]*")) + "/.+")) return true;
        try {
            java.net.URI a = java.net.URI.create(api()), u = java.net.URI.create(url);
            return u.getScheme() != null && u.getScheme().equals(a.getScheme()) && u.getHost() != null && u.getHost().equals(a.getHost()) && u.getPort() == a.getPort();
        } catch (IllegalArgumentException e) { return false; }
    }

    /** One animation as the page sees it. */
    static Map<String, Object> out(Map<String, Object> n) {
        Map<String, Object> by = U.map(n.get("createdBy"));
        String name = U.str(n, "name").strip(), creator = (U.str(by, "firstName") + " " + U.str(by, "lastName")).replace("null", "").strip();
        if (creator.isEmpty()) creator = U.str(by, "username").replaceFirst("^/", "");
        if (name.isEmpty()) name = "Animation " + U.str(n, "id");
        boolean b = brand(name);
        return U.obj("id", n.get("id"), "name", name.length() > 80 ? name.substring(0, 80) : name, "landing", U.str(n, "url"), "gif", U.str(n, "gifUrl"),
                "thumb", U.str(n, "imageUrl"), "size", U.number(n.get("lottieFileSize")), "fps", U.number(n.get("frameRate")), "downloads", U.number(n.get("downloads")), "likes", U.number(n.get("likesCount")),
                "creator", creator, "creator_username", U.str(by, "username").replaceFirst("^/", ""), "license", "lottie", "license_name", LICENCE, "license_url", licenceUrl(),
                "credit", "“" + name + "”" + (creator.isEmpty() ? "" : " by " + creator) + ", " + LICENCE + ", via LottieFiles" + (U.str(n, "url").isEmpty() ? "" : " (" + U.str(n, "url") + ")"),
                "ui", ui(name), "safe", !b,
                "warning", b ? "Looks like a brand, logo or famous character: it may belong to someone else whatever licence it shows. Use it only if it's yours or allowed." : "");
    }

    static Resp search(Map<String, String> q) {
        String words = q.getOrDefault("q", "").strip();
        if (words.isEmpty() || words.length() > 200) return Resp.err(400, "Type what to search for.");
        if (api().isEmpty()) return Resp.err(400, "lottieApi isn't set in settings.txt.");
        boolean showUi = "1".equals(q.get("ui")), showBrands = "1".equals(q.get("brands"));
        long maxBytes = MAX_BYTES;
        double minFps = 0;
        try {
            if (!q.getOrDefault("maxkb", "").isBlank()) maxBytes = Math.min(MAX_BYTES, Math.max(1, Long.parseLong(q.get("maxkb").strip())) * 1024);
            if (!q.getOrDefault("minfps", "").isBlank()) minFps = Math.max(0, Math.min(120, Double.parseDouble(q.get("minfps").strip())));
        } catch (NumberFormatException e) { return Resp.err(400, "maxkb and minfps must be numbers"); }
        String creator = q.getOrDefault("creator", "").strip().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
        if (!creator.matches("[a-z0-9_.-]{0,60}")) return Resp.err(400, "creator must be a LottieFiles username");
        String sort = List.of("downloads", "likes").contains(q.getOrDefault("sort", "")) ? q.get("sort") : "best";
        String after = q.getOrDefault("after", "");
        if (!after.matches("[A-Za-z0-9+/=]{0,200}")) after = "";
        try {
            Map<String, Object> vars = U.obj("q", words, "first", 40L);
            if (!after.isEmpty()) vars.put("after", after);
            Map<String, Object> d = gql("query($q: String!, $first: Int, $after: String) { searchPublicAnimations(query: $q, first: $first, after: $after) { pageInfo { hasNextPage endCursor } edges { node { " + FIELDS + " } } } }", vars);
            Map<String, Object> s = U.map(d.get("searchPublicAnimations")), page = U.map(s.get("pageInfo"));
            List<Map<String, Object>> res = new ArrayList<>();
            int hidden = 0;
            for (Map<String, Object> e : U.maps(s.get("edges"))) {
                Map<String, Object> o = out(U.map(e.get("node")));
                if ((!showUi && U.truthy(o, "ui")) || (!showBrands && !U.truthy(o, "safe")) || U.num(o, "size") > maxBytes
                        || (minFps > 0 && U.num(o, "fps") < minFps) || (!creator.isEmpty() && !U.str(o, "creator_username").toLowerCase(Locale.ROOT).equals(creator))) { hidden++; continue; }
                res.add(o);
            }
            if (!sort.equals("best")) res.sort(Comparator.comparingDouble((Map<String, Object> o) -> -U.num(o, sort)));
            return Resp.ok(U.obj("results", new ArrayList<Object>(res), "hidden", (long) hidden, "next", U.truthy(page, "hasNextPage") ? U.str(page, "endCursor") : null));
        } catch (Net.PubError | RuntimeException e) {
            return Resp.err(502, "Couldn't search LottieFiles: " + e.getMessage());
        }
    }

    /** Why an animation file can't be used, or null: it must be Lottie JSON with layers, and carry its pictures inside. */
    static String badFile(Object v) {
        if (!(v instanceof Map<?, ?> raw)) return "It isn't a Lottie animation.";
        Map<String, Object> m = U.map(raw);
        if (!(m.get("layers") instanceof List<?>) || U.num(m, "w") <= 0 || U.num(m, "h") <= 0 || U.num(m, "fr") <= 0) return "It isn't a Lottie animation.";
        for (Map<String, Object> a : U.maps(m.get("assets")))
            if (a.containsKey("p") && !U.str(a, "p").startsWith("data:")) return "It uses picture files kept outside the animation, so it can't be played here.";
        return null;
    }

    static Resp save(Map<String, Object> body) {
        long id = (long) U.num(body, "id");
        if (id <= 0) return Resp.err(400, "Pick a result to save.");
        List<Object> tags = MediaDetails.tags(body.get("tags"));
        if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
        for (String t : List.of("animated")) if (!tags.contains(t)) {   // that it moves (where it came from is its source)
            if (tags.size() >= MediaDetails.MAX_TAGS) tags.remove(tags.size() - 1);
            tags.add(t);
        }
        synchronized (Store.LOCK) {   // saved before: the same animation
            for (Map<String, Object> x : Store.IMAGES.values())
                if ((long) U.num(x, "lottie_id") == id && !U.str(x, "lottie").isEmpty()) return Resp.ok(U.obj("image", Library.imageOut(x), "existing", true));
        }
        Path poster = null;
        try {
            Map<String, Object> n = U.map(gql("query($id: Int!) { publicAnimation(id: $id) { " + FIELDS + " } }", U.obj("id", id)).get("publicAnimation"));   // its details from LottieFiles itself, not from the page
            if (n.isEmpty()) return Resp.err(404, "LottieFiles has no such animation (any more).");
            Map<String, Object> o = out(n);
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow")) return Resp.err(400, U.str(o, "warning") + " Save it anyway only if that's fine for this use.");
            String json = U.str(n, "jsonUrl"), still = U.str(n, "imageUrl");
            if (!theirs(json)) return Resp.err(400, "LottieFiles has no animation file for this one.");
            String text = capped(json, MAX_BYTES, "Its animation file is over " + MAX_BYTES / 1_000_000 + " MB.");   // (code review 2026-12-08 #47) stopped at the cap, not read whole first
            if (text == null) return Resp.err(502, "Its animation file couldn't be downloaded.");
            Object anim;
            try { anim = Json.parse(text); } catch (RuntimeException e) { return Resp.err(400, "It isn't a Lottie animation."); }
            String bad = badFile(anim);
            if (bad != null) return Resp.err(400, bad);
            byte[] stillBytes = null;
            if (theirs(still)) {
                Path s = Files.createTempFile("pixel-lottie-still-", ".bin");
                try (var in = Net.fetchFile(still, api(), Map.of("User-Agent", UA), java.time.Duration.ofSeconds(60)).body()) {
                    Net.copyCapped(in, s, 15_000_000, "too big");
                    stillBytes = Files.readAllBytes(s);
                } catch (IOException | IllegalArgumentException e) { stillBytes = null; }
                finally { U.deleteQuietly(s); }
            }
            if (stillBytes == null) return Resp.err(502, "Its preview picture couldn't be downloaded.");
            poster = Files.createTempFile("pixel-lottie-", ".png");
            Files.write(poster, stillBytes);
            Map<String, Object> am = U.map(anim);
            synchronized (Store.LOCK) {
                String name = U.str(o, "name");
                Path f = MediaStore.freeFile(SavedAnimations.dir(), name, ".json");
                Files.writeString(f, text);
                String saved = Images.save(poster, "x.png", "library", name, 1024);
                Map<String, Object> img = MediaStore.addImage(name, saved, "lottiefiles", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) img.put(k, o.get(k));
                img.put("lottie", UserData.relative(f));
                img.put("lottie_id", id);
                img.put("lottie_info", U.obj("width", (long) U.num(am, "w"), "height", (long) U.num(am, "h"), "fps", U.num(am, "fr"),
                        "seconds", Math.round((U.num(am, "op") - U.num(am, "ip")) / U.num(am, "fr") * 10) / 10.0));
                if (!U.truthy(o, "safe")) img.put("license_warning", U.str(o, "warning"));
                MediaStore.saveImageAndIndex(img);
                return Resp.ok(U.obj("image", Library.imageOut(img), "existing", false));
            }
        } catch (Net.PubError | IOException | InterruptedException | RuntimeException e) {
            return Resp.saveFailed(e, "LottieFiles");
        } finally {
            U.deleteQuietly(poster);
        }
    }
}
