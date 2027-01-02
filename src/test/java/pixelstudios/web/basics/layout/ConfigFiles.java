package pixelstudios.web.basics.layout;

import testsupport.helpers.TestEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** (2027-01-02) The layout rule "config files are read through the config source": outside the package config, no code
 *  opens a file under a configs/ folder itself (the studio's src/main/resources/configs/, an add-on's resources/configs/, or
 *  the owner's copies in user-data/configs/). It asks Config.source() or Config.map(...) instead. A path is a piece of text
 *  with no spaces in it, so a message that names the folder is fine. */
public final class ConfigFiles {
    private ConfigFiles() {}

    /** A comment, or a piece of text kept as it is. */
    private static final Pattern COMMENT_OR_TEXT = Pattern.compile("(\"(?:\\\\.|[^\"\\\\\\n])*\")|//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern OPENS = Pattern.compile("resolve\\(\\s*\"configs\"\\s*\\)|\"[^\"\\s]*\\bconfigs/[^\"\\s]*\\.json\"|\"[^\"\\s]*resources/configs[^\"\\s]*\"|Config\\.options\\(\\)\\s*\\.\\s*resolve");

    /** What is wrong with one file. {@code pkg} is its package, without "pixelstudios.". */
    public static List<String> of(String path, String pkg, String javaText) {
        List<String> out = new ArrayList<>();
        if (pkg.equals("config")) return out;
        Matcher c = COMMENT_OR_TEXT.matcher(javaText);
        StringBuilder code = new StringBuilder();
        while (c.find()) c.appendReplacement(code, Matcher.quoteReplacement(c.group(1) != null ? c.group(1) : " "));
        c.appendTail(code);
        Matcher m = OPENS.matcher(code);
        if (m.find()) out.add(path + " opens a config file itself (" + m.group() + "); read it through Config.source() or Config.map(...)");
        return out;
    }

    public static List<String> problems() throws IOException {
        List<String> out = new ArrayList<>();
        List<Sources.Source> all = new ArrayList<>(Sources.core());
        all.addAll(Sources.addOns());
        for (Sources.Source s : all) out.addAll(of(s.path(), s.declared(), Files.readString(TestEnvironment.ROOT.resolve(s.path()))));
        return out;
    }
}
