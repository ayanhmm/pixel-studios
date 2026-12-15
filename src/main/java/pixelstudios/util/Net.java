package pixelstudios.util;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

/** Talking to outside sites: one request at a time, no redirects followed, errors as PubError. */
public final class Net {
    private Net() {}

    /** A publishing problem with a message meant for the user. */
    public static final class PubError extends Exception {
        private static final long serialVersionUID = 1L;
        /** True when the sign-in itself is the problem (expired, revoked, password changed): the user must reconnect. */
        public final boolean auth;

        public PubError(String m) { this(m, false); }

        public PubError(String m, boolean auth) {
            super(redact(m));   // (2026-12-02 #31) a message never carries a token, whatever echoed it
            this.auth = auth;
        }
    }

    /** (code review 2026-12-02 #35) A download written to a file, stopped once it passes limit bytes (tooBig says why). */
    public static void copyCapped(java.io.InputStream in, java.nio.file.Path to, long limit, String tooBig) throws IOException {
        try (in; var out = java.nio.file.Files.newOutputStream(to)) {
            byte[] buf = new byte[65536];
            long n = 0;
            for (int k; (k = in.read(buf)) > 0; ) {
                n += k;
                if (n > limit) throw new IOException(tooBig);
                out.write(buf, 0, k);
            }
        }
    }

    /** (code review 2026-12-08 #47) A file from an open API: https only (plain http, this Mac and a private network only on
     *  the API's own server, api: a stand-in or a mirror set in a config file), redirects followed here (at most 5), each
     *  checked the same way. A refused address is an IllegalArgumentException whose message says why (answered as 400).
     *  timeout is how long each answer's headers may take. (review 2026-12-15) The body is stopped, with an
     *  HttpTimeoutException that says why, when no byte comes for STALL (or timeout, if shorter) or the whole download
     *  passes WHOLE, so a site that sends a byte now and then can't keep it running. */
    public static HttpResponse<java.io.InputStream> fetchFile(String url, String api, Map<String, String> headers, Duration timeout)
            throws IOException, InterruptedException {
        long until = System.nanoTime() + WHOLE.toNanos();
        long stall = Math.min(timeout.toNanos(), STALL.toNanos());
        for (int hop = 0; hop <= 5; hop++) {
            URI u = fileAddress(url, api);
            HttpRequest.Builder b = HttpRequest.newBuilder(u).timeout(timeout).GET();
            headers.forEach(b::header);
            HttpResponse<java.io.InputStream> r;
            try {
                r = CLIENT.send(b.build(), info -> HttpResponse.BodySubscribers.mapping(
                        HttpResponse.BodySubscribers.ofInputStream(), in -> new Deadline(in, until, stall)));
            } catch (java.net.http.HttpTimeoutException e) {
                throw new java.net.http.HttpTimeoutException("Its file's site didn't answer within " + Deadline.span(timeout.toNanos()) + ", so it wasn't downloaded.");
            }
            String to = r.headers().firstValue("location").orElse("");
            if (r.statusCode() / 100 != 3 || to.isEmpty()) {
                if (r.statusCode() / 100 != 2) r.body().close();   // (review 2026-12-15) an answer nobody reads lets its connection go
                return r;
            }
            r.body().close();
            url = u.resolve(to.strip()).toString();
        }
        throw new IllegalArgumentException("Its file is behind too many redirects.");
    }

    /** (review 2026-12-15) The longest a download's body may go with no byte, and the longest a whole download may take
     *  (600 MB, the biggest an open API takes, needs about 170 KB/s to fit in it). */
    static final Duration STALL = Duration.ofSeconds(60), WHOLE = Duration.ofHours(1);

    /** The address of a file to download, or why it's refused (fetchFile). */
    static URI fileAddress(String url, String api) throws java.net.UnknownHostException {
        URI u;
        try { u = URI.create(url); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("Its file's address isn't a web address.", e); }
        if (sameServer(u, api)) return u;
        if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null || u.getHost().isEmpty())
            throw new IllegalArgumentException("Its file isn't on a secure (https) address, so it isn't downloaded.");
        // (review 2026-12-15, DNS rebinding) a fresh answer is checked, and the download's own lookup of the name then
        // gets these checked addresses, not a second answer the name server gives (PinnedResolverProvider)
        java.net.InetAddress[] all = PinnedResolverProvider.fresh(u.getHost());
        for (java.net.InetAddress a : all)
            if (notPublic(a)) throw new IllegalArgumentException("Its file points at this Mac or a private network, so it isn't downloaded.");
        PinnedResolverProvider.pin(u.getHost(), all, PIN);
        return u;
    }

    /** How long a checked name keeps its addresses: the request follows the check at once, this only has to outlast it. */
    static final Duration PIN = Duration.ofMinutes(2);

    /** (review 2026-12-15) A download's body with its two limits (fetchFile): a read after either has passed, or one still
     *  waiting when it passes (the stream is closed then, which ends the wait), fails with an HttpTimeoutException. */
    static final class Deadline extends java.io.FilterInputStream {
        private static final java.util.concurrent.ScheduledThreadPoolExecutor TIMER = new java.util.concurrent.ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "download-deadline");
            t.setDaemon(true);
            return t;
        });
        static { TIMER.setRemoveOnCancelPolicy(true); }   // a finished download isn't held until its time would have run out

        private final long until, stall;
        private volatile long last = System.nanoTime();
        private volatile String why;
        private final java.util.concurrent.ScheduledFuture<?> watch;

        Deadline(java.io.InputStream in, long until, long stall) {
            super(in);
            this.until = until;
            this.stall = stall;
            long every = Math.max(50_000_000L, Math.min(stall / 4, 1_000_000_000L));
            this.watch = TIMER.scheduleWithFixedDelay(() -> {
                if (late() == null) return;
                why = late();
                try { in.close(); } catch (IOException ignored) { /* already closed */ }
                throw new java.util.concurrent.CancellationException();   // ends this watch
            }, every, every, java.util.concurrent.TimeUnit.NANOSECONDS);
        }

        /** Why it's stopped now, or null. */
        private String late() {
            long now = System.nanoTime();
            if (now - until > 0) return "Its file took longer than " + span(WHOLE.toNanos()) + " to download, so it was stopped.";
            if (now - last > stall) return "Its file stopped coming for " + span(stall) + ", so the download was stopped.";
            return null;
        }

        static String span(long nanos) {
            long s = nanos / 1_000_000_000L;
            return s >= 7200 ? s / 3600 + " hours" : s >= 3600 ? "an hour" : s >= 120 ? s / 60 + " minutes" : s + " seconds";
        }

        private void check() throws IOException {
            if (why == null) why = late();
            if (why != null) throw new java.net.http.HttpTimeoutException(why);
        }

        private int got(int n) throws IOException {
            if (n > 0) last = System.nanoTime();
            if (why != null) check();   // the stream was closed by the watch: its end isn't the file's end
            return n;
        }

        @Override public int read() throws IOException {
            check();
            try { int b = super.read(); return got(b < 0 ? -1 : 1) < 0 ? -1 : b; }
            catch (IOException e) { check(); throw e; }
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            check();
            try { return got(super.read(b, off, len)); }
            catch (IOException e) { check(); throw e; }
        }

        @Override public void close() throws IOException {
            watch.cancel(false);
            super.close();
        }
    }

    /** (review 2026-12-15) Whether an address is this Mac or a network of its own: loopback, "this host", multicast, private
     *  (10/8, 172.16/12, 192.168/16, fc00::/7), link-local (169.254/16, fe80::/10), the shared range carrier-grade NAT and
     *  Tailscale use (100.64/10), benchmarking (198.18/15), reserved (240/4), and an IPv6 address that only wraps an IPv4 one
     *  (::a.b.c.d, NAT64 64:ff9b::/96, 6to4 2002::/16), judged as the IPv4 address inside it. */
    static boolean notPublic(java.net.InetAddress a) {
        byte[] ip = a.getAddress();
        if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isMulticastAddress()) return true;
        if (ip.length == 4) {
            int b0 = ip[0] & 0xff, b1 = ip[1] & 0xff;
            return b0 == 0 || (b0 == 100 && (b1 & 0xc0) == 64) || (b0 == 198 && (b1 & 0xfe) == 18) || b0 >= 240;
        }
        if ((ip[0] & 0xfe) == 0xfc) return true;
        int inside = -1;   // where an IPv4 address sits inside this IPv6 one
        boolean zeros = true;
        for (int i = 0; i < 12; i++) if (ip[i] != 0) zeros = false;
        if (zeros) inside = 12;
        else if ((ip[0] & 0xff) == 0 && (ip[1] & 0xff) == 0x64 && (ip[2] & 0xff) == 0xff && (ip[3] & 0xff) == 0x9b) { inside = 12; for (int i = 4; i < 12; i++) if (ip[i] != 0) inside = -1; }
        else if ((ip[0] & 0xff) == 0x20 && (ip[1] & 0xff) == 0x02) inside = 2;
        if (inside < 0) return false;
        try { return notPublic(java.net.InetAddress.getByAddress(java.util.Arrays.copyOfRange(ip, inside, inside + 4))); }
        catch (java.net.UnknownHostException e) { return true; }
    }

    /** The same scheme, host and port as the API's own address. */
    static boolean sameServer(URI u, String api) {
        try {
            URI a = URI.create(api == null ? "" : api);
            return u.getScheme() != null && u.getScheme().equalsIgnoreCase(a.getScheme()) && u.getHost() != null && u.getHost().equalsIgnoreCase(a.getHost()) && u.getPort() == a.getPort();
        } catch (IllegalArgumentException e) { return false; }
    }


    /** A message with every token, secret and code cut out (an address or an answer that echoes one). */
    public static String redact(String m) {
        if (m == null) return null;
        return m.replaceAll("(?i)((?:access_token|refresh_token|client_secret|id_token|code|token)=)[^&\\s\"']+", "$1…")
                .replaceAll("(?i)(Bearer|OAuth)\\s+[A-Za-z0-9._~+/=-]{8,}", "$1 …");
    }

    public record Res(int status, Map<String, String> headers, byte[] body) {
        public String header(String name) { return headers.getOrDefault(name.toLowerCase(java.util.Locale.ROOT), ""); }
    }

    public static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)   // YouTube answers 308 while an upload is unfinished
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public static Res request(String method, String url, Map<String, String> headers, HttpRequest.BodyPublisher body, int timeoutSeconds)
            throws PubError {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeoutSeconds))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : body);
            if (headers != null) headers.forEach(b::header);
            HttpResponse<byte[]> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            Map<String, String> h = new LinkedHashMap<>();
            r.headers().map().forEach((k, v) -> { if (!v.isEmpty()) h.put(k.toLowerCase(java.util.Locale.ROOT), v.get(0)); });
            return new Res(r.statusCode(), h, r.body());
        } catch (IOException | IllegalArgumentException e) {
            throw new PubError("Network error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PubError("Interrupted");
        }
    }

    public static HttpRequest.BodyPublisher bytes(byte[] b) { return HttpRequest.BodyPublishers.ofByteArray(b); }

    public static String form(Map<String, String> params) {
        StringJoiner j = new StringJoiner("&");
        params.forEach((k, v) -> j.add(enc(k) + "=" + enc(v)));
        return j.toString();
    }

    public static String enc(String s) { return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8); }
}
