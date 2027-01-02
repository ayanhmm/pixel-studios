package pixelstudios.catalog;

import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Unit tests (2027-01-02, the owner: "the card folders become one shared list"): configs/lists/card-folders.json is whole, each
 * library the page and the server know has its folders there, each picture is one of the line icons, "Other" (where the code
 * moves cards out of a removed folder) is a built-in folder where the code uses it, and the server reads the same names.
 */
public final class CardFoldersTest {
    private CardFoldersTest() {}

    public static void run() {
        Path root = TestEnvironment.ROOT;
        @SuppressWarnings("unchecked")
        Map<String, Object> list = (Map<String, Object>) Json.parse(Text.read(root.resolve("src/main/resources/configs/lists/card-folders.json")));
        Set<String> icons = new LinkedHashSet<>();
        Matcher m = Pattern.compile("(?m)^  ([a-zA-Z0-9_]+|\"[a-z0-9-]+\"): `").matcher(Text.read(root.resolve("static/js/ui/line-icons.js")));
        while (m.find()) icons.add(m.group(1).replace("\"", ""));
        check(icons.size() > 20, "the line icons weren't read", icons.size());
        String page = Text.read(root.resolve("static/js/instructions/card-library.js"));
        for (String lib : CardFolders.LIBRARIES) {
            List<Map<String, Object>> fs = Util.maps(list.get(lib));
            check(!fs.isEmpty(), "card-folders.json has no folders for " + lib);
            check(page.contains("cardFolders(\"" + lib + "\")"), "the page doesn't read the folders of " + lib);
            Set<String> names = new LinkedHashSet<>();
            for (Map<String, Object> f : fs) {
                String n = Util.str(f, Keys.NAME), at = "card-folders.json " + lib + ": \"" + n + "\" ";
                check(!n.isBlank() && n.strip().equals(n) && n.length() <= 40, at + "needs a name of 1 to 40 characters");
                check(names.add(n), at + "is there twice");
                check(f.containsKey("picture") == f.containsKey("colour"), at + "needs both a picture and a colour, or neither");
                if (f.containsKey("picture")) {
                    check(icons.contains(Util.str(f, "picture")), at + "has the picture \"" + Util.str(f, "picture") + "\", which isn't a line icon (ui/line-icons.js)");
                    check(Util.str(f, "colour").matches("#[0-9a-f]{6}"), at + "has a colour that isn't #rrggbb");
                }
            }
            eq(CardFolders.names(lib), List.copyOf(names), "the server reads the folders of " + lib + " as written");
        }
        for (String lib : List.of("instructions", "guides")) check(CardFolders.names(lib).contains("Other"), lib + ": the code moves cards to \"Other\", so it is a built-in folder");
        eq(Instructions.LIB.builtin(), CardFolders.names("instructions"), "Global Instructions' built-in topics");
        eq(Guides.LIB.builtin(), CardFolders.names("guides"), "Guides' built-in topics");
        eq(Styles.LIB.builtin(), CardFolders.names("styles"), "Creation style's built-in headers");
        check(CardFolders.names("nope").isEmpty(), "a library the list hasn't got has no built-in folders");
    }
}
