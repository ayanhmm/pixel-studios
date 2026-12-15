package pixelstudios.util;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: which addresses a downloaded file may come from (Net.fileAddress). Only address numbers are used: nothing is looked up. */
public final class NetTest {
    private NetTest() {}

    public static void run() throws UnknownHostException {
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
    }
}
