package pixelstudios.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which kind of computer the studio runs on (2026-12-24, owner: everything works on Windows too), and how to name it.
 * Everything that differs between a Mac and Windows asks here, {@link ProgramFinder}, {@link Desktop} or {@link PrivateFile}.
 * PIXEL_STUDIOS_COMPUTER (mac, windows, linux) says another kind: only for trying the words and commands out elsewhere.
 */
public final class Computer {
    private Computer() {}

    private static final String KIND = kind(System.getenv("PIXEL_STUDIOS_COMPUTER"), System.getProperty("os.name", ""));
    public static final boolean WINDOWS = KIND.equals("windows"), MAC = KIND.equals("mac");

    /** "this Mac", "this PC" or "this computer", for messages. */
    public static final String THIS = WINDOWS ? "this PC" : MAC ? "this Mac" : "this computer";

    static String kind(String said, String osName) {
        String s = said == null || said.isBlank() ? osName : said;
        s = s.strip().toLowerCase(Locale.ROOT);
        return s.startsWith("win") ? "windows" : s.startsWith("mac") ? "mac" : "linux";
    }

    /** How to install a program the studio needs, as a command to type. */
    public static String installFfmpeg() { return WINDOWS ? "winget install ffmpeg   (then open a new window and start the studio again)" : "brew install ffmpeg"; }

    /** How to get an ffmpeg with every part the studio uses. */
    public static String installFullFfmpeg() {
        return WINDOWS ? "winget install ffmpeg" : "brew tap homebrew-ffmpeg/ffmpeg && brew install homebrew-ffmpeg/ffmpeg/ffmpeg --with-librubberband --with-libwebp";
    }

    private static final Pattern KEYS = Pattern.compile("([\u2303\u2318\u21E7\u2325]+)(\\s?)");

    /**
     * The studio's own words (its pages and guides), said for Windows: "this Mac" is "this PC", Finder is File Explorer,
     * and \u21E7\u2318Z is Ctrl+Shift+Z. Only ever given the studio's own files, never anything the owner wrote.
     */
    static String forWindows(String text) {
        String t = text.replace("\u2303\u2318Space", "Win+.").replace("in a Finder window", "in a File Explorer window").replace("A Finder window", "A folder window")
                .replace("in Finder", "in File Explorer").replaceAll("\\b([Tt]his|[Yy]our|[Yy]our own|the same|another) Mac\\b", "$1 PC");
        Matcher m = KEYS.matcher(t);
        StringBuilder out = new StringBuilder(t.length() + 64);
        while (m.find()) {
            String k = m.group(1);
            String keys = (k.contains("\u2318") || k.contains("\u2303") ? "Ctrl+" : "") + (k.contains("\u2325") ? "Alt+" : "") + (k.contains("\u21E7") ? "Shift+" : "");
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(2).isEmpty() ? keys : keys.substring(0, keys.length() - 1) + m.group(2)));   // "⌘ is Ctrl": the key by its name
        }
        return m.appendTail(out).toString();
    }

    /** The studio's own text as this computer's owner should read it: unchanged except on Windows. */
    public static String words(String text) { return WINDOWS ? forWindows(text) : text; }
}
