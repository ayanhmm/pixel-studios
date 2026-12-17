package pixelstudios.addons.publishing.youtube.service;

import pixelstudios.addons.publishing.api.PublishingKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Net;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.Store;
import pixelstudios.store.Accounts;
import pixelstudios.config.Config;
import pixelstudios.addons.publishing.channel.PlatformAnswers;
import pixelstudios.addons.publishing.channel.PublishingHost;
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
    public static Map<String, Object> client() { return Util.clean(StoreFiles.readJson(Accounts.clientPath(), Map.of())); }
    static void saveClient(Map<String, Object> c) { StoreFiles.writeJson(Accounts.clientPath(), c, true); }
    /** Where Google sends the browser back after YouTube sign-in (a "Desktop app" loopback address). */
    public static String redirectUri() { return "http://127.0.0.1:" + Config.port(); }   // Google sign-in comes back to the loopback address
    static String authUrl(String accountId, String name) throws Net.PubError {
        Map<String, Object> client = client();
        if (!Util.truthy(client, Keys.CLIENT_ID)) throw new Net.PubError("Add your Google Cloud app's client ID and secret first (Dashboards → YouTube).");
        byte[] rnd = new byte[64];
        Util.RANDOM.nextBytes(rnd);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd).substring(0, 86);   // PKCE: 43-128 chars
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(verifier));
        byte[] st = new byte[18];
        Util.RANDOM.nextBytes(st);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(st);
        synchronized (PENDING) {
            PENDING.entrySet().removeIf(e -> Util.now() - e.getValue().at() > 900);   // forget old, unfinished sign-ins
            PENDING.put(state, new Pending(verifier, Util.now(), accountId, name == null ? "" : name));
        }
        Map<String, String> q = new LinkedHashMap<>();
        q.put(Keys.CLIENT_ID, Util.str(client, Keys.CLIENT_ID));
        q.put(PublishingKeys.REDIRECT_URI, redirectUri());
        q.put(PublishingKeys.RESPONSE_TYPE, "code");
        q.put(Keys.SCOPE, YouTubeSettings.scopes());
        q.put(PublishingKeys.CODE_CHALLENGE, challenge);
        q.put(PublishingKeys.CODE_CHALLENGE_METHOD, "S256");
        q.put(Keys.STATE, state);
        q.put(PublishingKeys.ACCESS_TYPE, "offline");
        q.put(Keys.PROMPT, "consent select_account");   // pick the channel each time
        return YouTubeSettings.authUrl() + "?" + Net.form(q);
    }
    /** Google's invalid_grant means the sign-in is the problem. */
    static Map<String, Object> answer(Net.Res r, String who) throws Net.PubError {
        return PlatformAnswers.jsonOrError(r, who, err -> "invalid_grant".equals(String.valueOf(err)));
    }
    private static byte[] sha256(String s) {
        try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.US_ASCII)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static Net.Res googleToken(Map<String, String> form) throws Net.PubError {
        return Net.request("POST", YouTubeSettings.tokenUrl(), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                Net.bytes(Net.form(form).getBytes(StandardCharsets.UTF_8)), 60);
    }
    /** Google sent the browser back with ?state=…&code=…: swap the code for a lasting sign-in. Returns the channel's account.
     *  Signing in to a channel that's already here updates that account instead of adding a copy. */
    /**
     * Back from Google. Nothing is saved until Google has given a lasting sign-in AND said which channel it is:
     * a new channel is added only then; a channel already here is updated instead of added twice; and signing a
     * channel's card in again with a different channel is refused (that would quietly swap one channel for another).
     */
    public static Map<String, Object> finishSignIn(String state, String code) throws Net.PubError {
        Pending p;
        synchronized (PENDING) { p = PENDING.remove(state); }
        if (p == null || Util.now() - p.at() > 900) throw new Net.PubError("This sign-in link is old or wasn't started here. Press Sign in again.");
        Map<String, Object> client = client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put(Keys.CLIENT_ID, Util.str(client, Keys.CLIENT_ID));
        f.put(Keys.CLIENT_SECRET, Util.str(client, Keys.CLIENT_SECRET));
        f.put(PublishingKeys.CODE, code);
        f.put(PublishingKeys.CODE_VERIFIER, p.verifier());
        f.put(PublishingKeys.GRANT_TYPE, "authorization_code");
        f.put(PublishingKeys.REDIRECT_URI, redirectUri());
        Map<String, Object> tok = answer(googleToken(f), "Google sign-in");
        if (!Util.truthy(tok, Keys.REFRESH_TOKEN)) throw new Net.PubError("Google didn't return a lasting sign-in (no refresh token). Press Sign in again.");
        // which channel is this? (asked with the new token before anything is saved)
        Map<String, String> q = new LinkedHashMap<>();
        q.put(Keys.PART, "snippet");
        q.put(PublishingKeys.MINE, "true");
        String url = YouTubeSettings.api() + "/channels?" + Net.form(q);
        List<Map<String, Object>> items = Util.maps(answer(Net.request("GET", url,
                Map.of("Authorization", "Bearer " + Util.str(tok, PublishingKeys.ACCESS_TOKEN)), null, 60), "YouTube API").get(Keys.ITEMS));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String channelId = Util.str(items.get(0), Keys.ID), title = Util.str(Util.map(items.get(0).get(PublishingKeys.SNIPPET)), Keys.TITLE);
        synchronized (Store.LOCK) {
            Map<String, Object> acc = p.accountId() == null ? null : Accounts.get(Keys.YOUTUBE, p.accountId());
            if (acc != null && Util.truthy(acc, Keys.CHANNEL_ID) && !Util.str(acc, Keys.CHANNEL_ID).equals(channelId))
                throw new Net.PubError("You signed in to “" + title + "”, but this card is for “" + Util.str(acc, Keys.CHANNEL_TITLE)
                        + "”. Nothing was changed. Sign in again and pick “" + Util.str(acc, Keys.CHANNEL_TITLE) + "”, or use ＋ Add channel for “" + title + "”.");
            if (acc == null) for (Map<String, Object> a : Accounts.list("youtube")) if (Util.str(a, Keys.CHANNEL_ID).equals(channelId)) acc = a;
            boolean isNew = acc == null;
            if (isNew) acc = Util.obj(Keys.ID, Accounts.newId("youtube"), Keys.NAME, p.name(), Keys.CREATED, Util.stamp());
            acc.put(Keys.REFRESH_TOKEN, tok.get(Keys.REFRESH_TOKEN));
            acc.put(PublishingKeys.ACCESS_TOKEN, Util.str(tok, PublishingKeys.ACCESS_TOKEN));
            acc.put(PublishingKeys.ACCESS_EXPIRES, Util.now() + Util.num(tok, PublishingKeys.EXPIRES_IN) - 60);
            acc.put(Keys.CHANNEL_ID, channelId);
            acc.put(Keys.CHANNEL_TITLE, title);
            acc.put(PublishingKeys.CONNECTED, Util.stamp());
            acc.put(PublishingKeys.CHECKED, Util.stamp());
            acc.remove(Keys.PROBLEM);
            Accounts.save("youtube", acc);
            if (isNew) PublishingHost.accounts().linkToUnlinkedProjects("youtube", Util.str(acc, Keys.ID));
            return acc;
        }
    }
    static String accessToken(String accountId) throws Net.PubError {
        Map<String, Object> yt = Accounts.get(Keys.YOUTUBE, accountId);
        if (yt == null) throw new Net.PubError("That YouTube channel isn't in the studio any more.");
        if (!Util.truthy(yt, Keys.REFRESH_TOKEN)) throw new Net.PubError("This YouTube channel isn't signed in. Open Dashboards → YouTube and sign in.");
        if (Util.truthy(yt, PublishingKeys.ACCESS_TOKEN) && Util.num(yt, PublishingKeys.ACCESS_EXPIRES) > Util.now()) return Util.str(yt, PublishingKeys.ACCESS_TOKEN);
        Map<String, Object> client = client();
        Map<String, String> f = new LinkedHashMap<>();
        f.put(Keys.CLIENT_ID, Util.str(client, Keys.CLIENT_ID));
        f.put(Keys.CLIENT_SECRET, Util.str(client, Keys.CLIENT_SECRET));
        f.put(Keys.REFRESH_TOKEN, Util.str(yt, Keys.REFRESH_TOKEN));
        f.put(PublishingKeys.GRANT_TYPE, "refresh_token");
        Net.Res r = googleToken(f);
        if (r.status() == 400 && new String(r.body(), StandardCharsets.UTF_8).contains("invalid_grant"))
            throw new Net.PubError("The YouTube sign-in for “" + Util.str(yt, Keys.CHANNEL_TITLE) + "” has expired or was removed. Sign in again. "
                    + "If this happens every 7 days, your Google Cloud app is still in Testing: publish it (How to use → Connect YouTube).", true);
        Map<String, Object> tok = answer(r, "Google sign-in");
        synchronized (Store.LOCK) {
            yt = Accounts.get(Keys.YOUTUBE, accountId);
            if (yt != null) {
                yt.put(PublishingKeys.ACCESS_TOKEN, Util.str(tok, PublishingKeys.ACCESS_TOKEN));
                yt.put(PublishingKeys.ACCESS_EXPIRES, Util.now() + (tok.containsKey(PublishingKeys.EXPIRES_IN) ? Util.num(tok, PublishingKeys.EXPIRES_IN) : 3600) - 60);
                Accounts.save("youtube", yt);
            }
        }
        return Util.str(tok, PublishingKeys.ACCESS_TOKEN);
    }
    static Map<String, Object> api(String accountId, String path, Map<String, String> params) throws Net.PubError {
        String url = YouTubeSettings.api() + "/" + path + (params == null ? "" : "?" + Net.form(params));
        return answer(Net.request("GET", url, Map.of("Authorization", "Bearer " + accessToken(accountId)), null, 60), "YouTube API");
    }
    public static Map<String, Object> channel(String accountId) throws Net.PubError {
        Map<String, String> q = new LinkedHashMap<>();
        q.put(Keys.PART, "snippet");
        q.put(PublishingKeys.MINE, "true");
        List<Map<String, Object>> items = Util.maps(api(accountId, "channels", q).get(Keys.ITEMS));
        if (items.isEmpty()) throw new Net.PubError("This Google account has no YouTube channel yet. Create one on YouTube, then sign in again.");
        String id = Util.str(items.get(0), Keys.ID), title = Util.str(Util.map(items.get(0).get(PublishingKeys.SNIPPET)), Keys.TITLE);
        synchronized (Store.LOCK) {
            Map<String, Object> yt = Accounts.get(Keys.YOUTUBE, accountId);
            if (yt != null) {
                yt.put(Keys.CHANNEL_ID, id);
                yt.put(Keys.CHANNEL_TITLE, title);
                yt.put(PublishingKeys.CHECKED, Util.stamp());
                Accounts.save("youtube", yt);
            }
        }
        PublishingHost.signIns().ok("youtube", accountId);
        return Util.obj(Keys.CHANNEL_ID, id, Keys.CHANNEL_TITLE, title);
    }
    /** Revoke the channel's sign-in at Google (best effort). The caller removes the account. */
    public static void revoke(String accountId) {
        Map<String, Object> yt = Accounts.get(Keys.YOUTUBE, accountId);
        if (yt == null || !Util.truthy(yt, Keys.REFRESH_TOKEN) || YouTubeSettings.revokeUrl().isEmpty()) return;
        try {
            Net.request("POST", YouTubeSettings.revokeUrl(), Map.of("Content-Type", "application/x-www-form-urlencoded"),
                    Net.bytes(Net.form(Map.of("token", Util.str(yt, Keys.REFRESH_TOKEN))).getBytes(StandardCharsets.UTF_8)), 30);
        } catch (Net.PubError ignored) { /* still forget it here */ }
    }
}
