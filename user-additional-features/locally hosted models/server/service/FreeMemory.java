package pixelstudios.addons.localmodels.service;

import pixelstudios.util.Computer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** (2026-12-30) How much memory is free for a model now, counted as the voice hosts count it before they load one. */
final class FreeMemory {
    private FreeMemory() {}

    /** In GB, or 0 when it can't be read. Asks a small program: never under the store's lock. */
    static double gb() {
        try {
            if (Computer.MAC) return ofVmStat(vmStat());
            Path linux = Path.of("/proc/meminfo");
            if (Files.isRegularFile(linux)) {
                Matcher m = Pattern.compile("MemAvailable:\\s+(\\d+)").matcher(Files.readString(linux));
                return m.find() ? Long.parseLong(m.group(1)) / 1e6 : 0;
            }
            return java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean b ? b.getFreeMemorySize() / 1e9 : 0;
        } catch (IOException | RuntimeException e) { return 0; }
    }

    private static String vmStat() throws IOException {
        Process p = new ProcessBuilder("vm_stat").redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try { if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroy(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return out;
    }

    /** Free, inactive and speculative pages: what macOS can hand over without closing anything. */
    static double ofVmStat(String text) {
        Matcher size = Pattern.compile("page size of (\\d+)").matcher(text);
        if (!size.find()) return 0;
        long pages = 0;
        Matcher m = Pattern.compile("Pages (?:free|inactive|speculative):\\s+(\\d+)").matcher(text);
        while (m.find()) pages += Long.parseLong(m.group(1));
        return pages * Double.parseDouble(size.group(1)) / 1e9;
    }
}
