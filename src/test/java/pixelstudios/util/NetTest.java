package pixelstudios.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: which addresses a downloaded file may come from (Net.fileAddress), the checked addresses pinned for the
 *  download's own lookup, and the time limit on a download's body. Only address numbers and made-up .invalid names are used:
 *  nothing is looked up on the internet. */
public final class NetTest {
    private NetTest() {}

    public static void run() throws IOException, InterruptedException {
        for (String ip : new String[] {"127.0.0.1", "0.0.0.0", "0.1.2.3", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.1", "169.254.169.254", "100.64.0.1", "100.127.255.255",
                "198.18.0.1", "198.19.255.255", "224.0.0.1", "240.0.0.1", "255.255.255.255", "::1", "::", "fd00::1", "fc00::1", "fe80::1", "ff02::1", "::ffff:127.0.0.1",
                "64:ff9b::7f00:1", "64:ff9b::a00:1", "2002:7f00:1::1", "2002:c0a8:101::1", "::7f00:1"})
            check(Net.notPublic(InetAddress.getByName(ip)), ip + " should be refused");
        for (String ip : new String[] {"8.8.8.8", "104.20.23.154", "100.63.255.255", "100.128.0.1", "198.17.0.1", "198.20.0.1", "172.32.0.1", "223.255.255.255", "2606:4700::1",
                "64:ff9b::808:808", "2002:808:808::1"})
            check(!Net.notPublic(InetAddress.getByName(ip)), ip + " should be allowed");

        String api = "http://127.0.0.1:9999/w/api.php";
        eq(Net.fileAddress("http://127.0.0.1:9999/files/a.png", api), URI.create("http://127.0.0.1:9999/files/a.png"));   // the API's own server, as it is set
        eq(Net.fileAddress("https://8.8.8.8/a.png", api), URI.create("https://8.8.8.8/a.png"));
        for (String bad : new String[] {"http://127.0.0.1:9998/a.png", "http://localhost:9999/a.png", "https://127.0.0.1:9999/a.png", "http://example.com/a.png", "file:///etc/hosts", "ftp://8.8.8.8/a",
                "//8.8.8.8/a.png", "https:///a.png", "https://169.254.169.254/latest", "https://[::1]/a.png", "https://100.64.0.1/a.png", "https://[64:ff9b::7f00:1]/a.png", "https://user@127.0.0.1/a.png"}) {
            try {
                Net.fileAddress(bad, api);
                check(false, bad + " should be refused");
            } catch (IllegalArgumentException refused) {
                check(!refused.getMessage().isEmpty(), bad);
            }
        }
        // no outside server named: nothing but https from a public address
        try {
            Net.fileAddress("http://127.0.0.1:9999/a.png", null);
            check(false, "no API server named");
        } catch (IllegalArgumentException refused) {
            check(refused.getMessage().contains("https"), refused.getMessage());
        }

        pinned();
        slowBody();
    }

    /** (review 2026-12-15, DNS rebinding) A checked name keeps its checked addresses for the download's own lookup. */
    private static void pinned() throws UnknownHostException {
        InetAddress pub = InetAddress.getByName("93.184.215.14"), local = InetAddress.getByName("127.0.0.1");
        PinnedResolverProvider.pin("Pinned-Check.invalid", new InetAddress[] {pub}, Duration.ofMinutes(1));
        eq(InetAddress.getByName("pinned-check.invalid"), pub);   // a .invalid name never resolves on its own
        // Java picks its resolver at the first lookup of a name (the one above, if none came before)
        check(PinnedResolverProvider.active(), "Java's lookups go through PinnedResolverProvider (META-INF/services written by the build)");
        // fileAddress pins what it checked, for about PIN
        eq(Net.fileAddress("https://8.8.8.8/a.png", null), URI.create("https://8.8.8.8/a.png"));
        eq(PinnedResolverProvider.pinned("8.8.8.8"), java.util.List.of(InetAddress.getByName("8.8.8.8")));
        PinnedResolverProvider.pin("8.8.4.4", new InetAddress[] {pub}, Duration.ofNanos(1));
        eq(Net.fileAddress("https://8.8.4.4/a.png", null), URI.create("https://8.8.4.4/a.png"));
        eq(PinnedResolverProvider.pinned("8.8.4.4"), java.util.List.of(InetAddress.getByName("8.8.4.4")));   // the checked address, not an old pin
        // a pin runs out
        PinnedResolverProvider.pin("gone-check.invalid", new InetAddress[] {pub}, Duration.ofNanos(1));
        try {
            InetAddress.getByName("gone-check.invalid");
            check(false, "an expired pin should not answer");
        } catch (UnknownHostException expected) {
            check(true, "");
        }
    }

    /** (review 2026-12-15) A body that stops coming is stopped (the waiting read ended), and one that trickles in a byte now and
     *  then is stopped at the whole download's limit; a quick one is read whole. The limits are made short here. */
    private static void slowBody() throws IOException, InterruptedException {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/trickle", ex -> {
            ex.sendResponseHeaders(200, 0);
            try (OutputStream out = ex.getResponseBody()) {
                for (int i = 0; i < 60; i++) { out.write(new byte[16]); out.flush(); Thread.sleep(250); }
            } catch (InterruptedException | IOException stopped) { /* the client went away */ }
        });
        server.createContext("/stall", ex -> {
            ex.sendResponseHeaders(200, 0);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(new byte[100]);
                out.flush();
                Thread.sleep(15_000);
            } catch (InterruptedException | IOException stopped) { /* the client went away */ }
        });
        server.createContext("/quick", ex -> {
            byte[] b = new byte[1000];
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream out = ex.getResponseBody()) { out.write(b); }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort(), api = base + "/w/api.php";
            try (InputStream in = Net.fetchFile(base + "/quick", api, Map.of(), Duration.ofSeconds(5)).body()) {
                eq((long) in.readAllBytes().length, 1000L);
            }
            // no byte for 2 s (the timeout given, shorter than STALL): the read that waits is ended
            long start = System.nanoTime();
            try (InputStream in = Net.fetchFile(base + "/stall", api, Map.of(), Duration.ofSeconds(2)).body()) {
                in.readAllBytes();
                check(false, "a body that stops coming should be stopped");
            } catch (HttpTimeoutException stopped) {
                check(stopped.getMessage().contains("stopped coming for 2 seconds"), stopped.getMessage());
            }
            long took = (System.nanoTime() - start) / 1_000_000;
            check(took >= 1500 && took < 6000, "stalled body stopped after " + took + " ms");
            // a byte every 250 ms never stalls, so the whole download's limit stops it
            start = System.nanoTime();
            try (InputStream in = new Net.Deadline(Net.fetchFile(base + "/trickle", api, Map.of(), Duration.ofSeconds(5)).body(), System.nanoTime() + 2_000_000_000L, 5_000_000_000L)) {
                in.readAllBytes();
                check(false, "a 15 s trickle should be stopped at the whole limit");
            } catch (HttpTimeoutException stopped) {
                check(stopped.getMessage().contains("took longer than"), stopped.getMessage());
            }
            took = (System.nanoTime() - start) / 1_000_000;
            check(took >= 1500 && took < 6000, "trickle stopped after " + took + " ms");
        } finally {
            server.stop(0);
        }
    }
}
