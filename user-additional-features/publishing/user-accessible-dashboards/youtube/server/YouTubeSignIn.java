package pixelstudios.addons.publishing.youtube;

import pixelstudios.util.U;
import pixelstudios.util.Net;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.Store;
import pixelstudios.store.Accounts;
import pixelstudios.config.Config;
import pixelstudios.addons.publishing.Publish;
import pixelstudios.addons.publishing.Connections;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Base64;
import java.security.NoSuchAlgorithmException;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Signing in to YouTube with Google, and calling it as the signed-in account. */
public final class YouTubeSignIn {
    private YouTubeSignIn() {}

    /** A sign-in started here: its PKCE verifier, and the channel it re-signs (null = add a new channel). */
    private record Pending(String verifier, double at, String accountId, String name) {}
    private static final Map<String, Pending> PENDING = new HashMap<>();
    static Map<String, Object> client() { return U.clean(StoreFiles.readJson(Accounts.clientPath(), Map.of())); }
    static void saveClient(Map<String, Object> c) { StoreFiles.writeJson(Accounts.clientPath(), c, true); }
    /** Where Google sends the browser back after YouTube sign-in (a "Desktop app" loopback address). */
    static String redirectUri() { return "http://127.0.0.1:" + Config.PORT; }   // Google sign-in comes back to the loopback address
    static String authUrl(String accountId, String name) throws Net.PubError {
        Map<String, Object> client = client();
        if (!U.truthy(client, "client_id")) throw new Net.PubError("Add your Google Cloud app's client ID and secret first (Dashboards → YouTube).");
        byte[] rnd = new byte[64];
        U.RANDOM.nextBytes(rnd);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd).substring(0, 86);   // PKCE: 43-128 chars
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
        byte[] st = new byte[18];
        U.RANDOM.nextBytes(st);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(st);
        synchronized (PENDING) {
            PENDING.entrySet().removeIf(e -> U.now() - e.getValue().at() > 900);   // forget old, unfinished sign-ins
            PENDING.put(state, new Pending(verifier, U.now(), accountId, name == null ? "" : name));
        }
        Map<String, String> q = new LinkedHashMap<>();
        q.put("client_id", U.str(client, "client_id"));
        q.put("redirect_uri", redirectUri());
        q.put("response_type", "code");
        q.put("scope", Config.get("youtubeScopes"));
        q.put("code_challenge", challenge);
        q.put("code_challenge_method", "S256");
        q.put("state", state);
        q.put("access_type", "offline");
        q.put("prompt", "consent select_account");   // pick the channel each time
        return Config.get("googleAuth") + "?" + Net.form(q);
    }
    /** Google's invalid_grant means the sign-in is the problem. */
    static Map<String, Object> answer(Net.Res r, String who) throws Net.PubError {
        return Publish.jsonOrError(r, who, err -> "invalid_grant".equals(String.valueOf(err)));
    }
    private static byte[] sha256(String s) {
        try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.US_ASCII)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static Net.Res googleToken(Map<String, String> form) throws Net.PubError {
        return Net.request("POST", Config.get("googleToken"), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                Net.bytes(Net.form(form).getBytes(StandardCharsets.UTF_8)), 60);
    }
    /** Google sent the browser back with ?state=…&code=…: swap the code for a lasting sign-in. Returns the channel's account.
     *  Signing in to a channel that's already here updates that account instead of adding a copy. */
    /**
     * Back from Google. Nothing is saved until Google has given a lasting sign-in AND said which channel it is:
     * a new channel is added only then; a channel already here is updated instead of added twice; and signing a
     * channel's card in again with a different channel is refused (that would quietly swap one channel for another).
     */
    static Map<String, Object> finishSignIn(String state, String code) throws Net.PubError {
        Pending p;
        synchronized (PENDING) { p = PENDING.remove(state); }
        if (p == null || U.now() - p.at() > 900) throw new Net.PubError("This sign-in link is old or wasn't started here. Press Sign in again.");
        Map<String, Object> client = client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(client, "client_id"));
        f.put("client_secret", U.str(client, "client_secret"));
        f.put("code", code);
        f.put("code_verifier", p.verifier());
        f.put("grant_type", "authorization_code");
        f.put("redirect_uri", redirectUri());
        Map<String, Object> tok = answer(googleToken(f), "Google sign-in");
        if (!U.truthy(tok, "refresh_token")) throw new Net.PubError("Google didn't return a lasting sign-in (no refresh token). Press Sign in again.");
        // which channel is this? (asked with the new token before anything is saved)
        Map<String, String> q = new LinkedHashMap<>();
        q.put("part", "snippet");
        q.put("mine", "true");
        String url = Config.get("youtubeApi").replaceAll("/+$", "") + "/channels?" + Net.form(q);
        List<Map<String, Object>> items = U.maps(answer(Net.request("GET", url,
                Map.of("Authorization", "Bearer " + U.str(tok, "access_token")), null, 60), "YouTube API").get("items"));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String channelId = U.str(items.get(0), "id"), title = U.str(U.map(items.get(0).get("snippet")), "title");
        synchronized (Store.LOCK) {
            Map<String, Object> acc = p.accountId() == null ? null : Accounts.get("youtube", p.accountId());
            if (acc != null && U.truthy(acc, "channel_id") && !U.str(acc, "channel_id").equals(channelId))
                throw new Net.PubError("You signed in to “" + title + "”, but this card is for “" + U.str(acc, "channel_title")
                        + "”. Nothing was changed. Sign in again and pick “" + U.str(acc, "channel_title") + "”, or use ＋ Add channel for “" + title + "”.");
            if (acc == null) for (Map<String, Object> a : Accounts.list("youtube")) if (U.str(a, "channel_id").equals(channelId)) acc = a;
            boolean isNew = acc == null;
            if (isNew) acc = U.obj("id", Accounts.newId("youtube"), "name", p.name(), "created", U.stamp());
            acc.put("refresh_token", tok.get("refresh_token"));
            acc.put("access_token", U.str(tok, "access_token"));
            acc.put("access_expires", U.now() + U.num(tok, "expires_in") - 60);
            acc.put("channel_id", channelId);
            acc.put("channel_title", title);
            acc.put("connected", U.stamp());
            acc.put("checked", U.stamp());
            acc.remove("problem");
            Accounts.save("youtube", acc);
            if (isNew) Publish.linkToUnlinkedProjects("youtube", U.str(acc, "id"));
            return acc;
        }
    }
    static String accessToken(String accountId) throws Net.PubError {
        Map<String, Object> yt = Accounts.get("youtube", accountId);
        if (yt == null) throw new Net.PubError("That YouTube channel isn't in the studio any more.");
        if (!U.truthy(yt, "refresh_token")) throw new Net.PubError("This YouTube channel isn't signed in. Open Dashboards → YouTube and sign in.");
        if (U.truthy(yt, "access_token") && U.num(yt, "access_expires") > U.now()) return U.str(yt, "access_token");
        Map<String, Object> client = client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_id", U.str(client, "client_id"));
        f.put("client_secret", U.str(client, "client_secret"));
        f.put("refresh_token", U.str(yt, "refresh_token"));
        f.put("grant_type", "refresh_token");
        Net.Res r = googleToken(f);
        if (r.status() == 400 && new String(r.body(), StandardCharsets.UTF_8).contains("invalid_grant"))
            throw new Net.PubError("The YouTube sign-in for “" + U.str(yt, "channel_title") + "” has expired or was removed. Sign in again. "
                    + "If this happens every 7 days, your Google Cloud app is still in Testing: publish it (README → Connect YouTube).", true);
        Map<String, Object> tok = answer(r, "Google sign-in");
        synchronized (Store.LOCK) {
            yt = Accounts.get("youtube", accountId);
            if (yt != null) {
                yt.put("access_token", U.str(tok, "access_token"));
                yt.put("access_expires", U.now() + (tok.containsKey("expires_in") ? U.num(tok, "expires_in") : 3600) - 60);
                Accounts.save("youtube", yt);
            }
        }
        return U.str(tok, "access_token");
    }
    static Map<String, Object> api(String accountId, String path, Map<String, String> params) throws Net.PubError {
        String url = Config.get("youtubeApi").replaceAll("/+$", "") + "/" + path + (params == null ? "" : "?" + Net.form(params));
        return answer(Net.request("GET", url, Map.of("Authorization", "Bearer " + accessToken(accountId)), null, 60), "YouTube API");
    }
    static Map<String, Object> channel(String accountId) throws Net.PubError {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("part", "snippet");
        q.put("mine", "true");
        List<Map<String, Object>> items = U.maps(api(accountId, "channels", q).get("items"));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String id = U.str(items.get(0), "id"), title = U.str(U.map(items.get(0).get("snippet")), "title");
        synchronized (Store.LOCK) {
            Map<String, Object> yt = Accounts.get("youtube", accountId);
            if (yt != null) {
                yt.put("channel_id", id);
                yt.put("channel_title", title);
                yt.put("checked", U.stamp());
                Accounts.save("youtube", yt);
            }
        }
        Connections.ok("youtube", accountId);
        return U.obj("channel_id", id, "channel_title", title);
    }
    /** Revoke the channel's sign-in at Google (best effort). The caller removes the account. */
    static void revoke(String accountId) {
        Map<String, Object> yt = Accounts.get("youtube", accountId);
        if (yt == null || !U.truthy(yt, "refresh_token") || Config.get("googleRevoke").isEmpty()) return;
        try {
            Net.request("POST", Config.get("googleRevoke"), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                    Net.bytes(Net.form(Map.of("token", U.str(yt, "refresh_token"))).getBytes(StandardCharsets.UTF_8)), 30);
        } catch (Net.PubError ignored) { /* still forget it here */ }
    }
}
