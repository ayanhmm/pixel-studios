package pixelstudios.app;

import java.util.List;

import static testsupport.helpers.Check.eq;

/** Unit tests: where a download came from, as Windows notes it beside the file (Zone.Identifier). */
public final class DownloadAddressTest {
    private DownloadAddressTest() {}

    public static void run() {
        eq(Watcher.zoneAddresses("[ZoneTransfer]\r\nZoneId=3\r\nReferrerUrl=https://site.example/page\r\nHostUrl=https://cdn.example/v.mp4?x=1\r\n"),
                List.of("https://cdn.example/v.mp4?x=1", "https://site.example/page"));
        eq(Watcher.zoneAddresses("[ZoneTransfer]\r\nZoneId=3\r\nHostUrl=about:internet\r\n"), List.of());
        eq(Watcher.zoneAddresses(""), List.of());
    }
}
