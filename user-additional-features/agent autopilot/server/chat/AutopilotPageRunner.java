package pixelstudios.addons.autopilot.chat;

import pixelstudios.util.ProgramFinder;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotChoices;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-09, owner: "nothing should need a person to do anything other than chat with the model") Some of what Auto-pilot
 * asks for is done by a studio page, not the server: building a video (scenes are made by the page, as ▶ Make all does) and
 * saving a 3D character (its poster is drawn with WebGL). An open Auto-pilot tab takes such jobs. When a job has waited and
 * no tab has asked for jobs in the last 20 seconds, the studio opens Google Chrome itself, hidden (headless), on its own
 * Auto-pilot page, and closes it once nothing has waited for two minutes. Off with the setting hidden_page: false (the tests
 * turn it off). Without Chrome the job waits for a tab, as before; the chat says so.
 */
public final class AutopilotPageRunner {
    private AutopilotPageRunner() {}
    public static final Path CHROME = ProgramFinder.chrome();
    private static volatile long lastPoll, idleSince;
    private static Process chrome;
    private static Thread loop;
    private static boolean hooked;
    private static volatile String problem = "";

    /** A tab asked for jobs (GET autopilot/jobs?runner=1). */
    public static void polled() { lastPoll = System.currentTimeMillis(); }

    static boolean on() { return AutopilotChoices.load().hiddenPage(); }

    /** For state: is the hidden page open, and why not when it can't be. */
    public static synchronized Map<String, Object> status() { return Util.obj(Keys.ON, on(), Keys.OPEN, chrome != null && chrome.isAlive(), Keys.PROBLEM, problem, AutopilotKeys.CHROME, Files.isExecutable(CHROME)); }

    /** A job was added: make sure someone will look. */
    public static synchronized void wake() {
        if (loop != null && loop.isAlive()) return;
        loop = new Thread(AutopilotPageRunner::run, "autopilot-hidden-page");
        loop.setDaemon(true);
        loop.start();
    }

    private static boolean jobsWaiting() {
        for (Object o : AutopilotPageJobs.waitingJobs()) if (o != null) return true;
        return false;
    }

    private static void run() {
        long started = System.currentTimeMillis();
        while (true) {
            try { Thread.sleep(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); stop(); return; }
            long now = System.currentTimeMillis();
            boolean waiting = jobsWaiting(), open;
            synchronized (AutopilotPageRunner.class) { open = chrome != null && chrome.isAlive(); }
            if (waiting) idleSince = 0; else if (idleSince == 0) idleSince = now;
            if (waiting && !open && on() && now - lastPoll > 20_000 && now - started > 10_000) launch();
            if (!waiting && idleSince > 0 && now - idleSince > 120_000) {   // nothing for two minutes: close it, and this loop
                stop();
                synchronized (AutopilotPageRunner.class) { if (!jobsWaiting()) { loop = null; return; } }
            }
            if (open && !on()) stop();
        }
    }

    private static synchronized void launch() {
        if (!Files.isExecutable(CHROME)) { problem = "Google Chrome isn't installed, so a job waits for an open Auto-pilot tab."; return; }
        try {
            Path profile = AutopilotData.dir().resolve("hidden-page");
            Files.createDirectories(profile);
            List<String> cmd = new ArrayList<>(List.of(CHROME.toString(), "--headless=new", "--user-data-dir=" + profile,
                    "--no-first-run", "--no-default-browser-check", "--disable-extensions", "--disable-sync",
                    "--disable-background-networking", "--disable-component-update", "--use-mock-keychain", "--password-store=basic",
                    "--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--autoplay-policy=no-user-gesture-required",
                    "--window-size=1280,900", Config.siteUrl() + "autopilot"));
            chrome = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            problem = "";
            if (!hooked) { hooked = true; Runtime.getRuntime().addShutdownHook(new Thread(AutopilotPageRunner::stop)); }   // never left running after the studio stops
            lastPoll = System.currentTimeMillis();   // give it time to load before thinking no one looks
        } catch (java.io.IOException e) { problem = "The hidden page couldn't open: " + e.getMessage(); }
    }

    static synchronized void stop() {
        if (chrome != null) { chrome.descendants().forEach(ProcessHandle::destroy); chrome.destroy(); chrome = null; }
    }
}
