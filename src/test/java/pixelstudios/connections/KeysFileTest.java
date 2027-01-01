package pixelstudios.connections;

import pixelstudios.config.Config;
import testsupport.helpers.FileModes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests (2027-01-01): every connection's key in one owner-only file; several keys for one; older files moved in once,
 *  deleted only after every key was written; a file that can't be read is left alone. */
public final class KeysFileTest {
    private KeysFileTest() {}

    public static void run() throws Exception {
        Path file = KeysFile.file();
        check(file.startsWith(Config.ud()) && file.endsWith(Path.of("keys", "keys.json")), file);
        check(!KeysFile.has("test/none") && KeysFile.list("test/none").isEmpty() && KeysFile.first("test/none").isEmpty());

        KeysFile.put("test/one", " TEST-a ");
        eq(KeysFile.first("test/one"), "TEST-a");
        check(FileModes.ownerOnly(file), "only the owner may open the keys");
        KeysFile.set("test/many", List.of("TEST-1", "TEST-2", "TEST-1", " "));
        eq(KeysFile.list("test/many"), List.of("TEST-1", "TEST-2"), "several keys, in order, each once");
        eq(KeysFile.count("test/many"), 2);
        eq(KeysFile.named("test/"), List.of("test/one", "test/many"));
        KeysFile.remove("test/one");
        check(!KeysFile.has("test/one") && !Files.readString(file).contains("TEST-a"), "a removed key is off the disk");
        for (String bad : new String[] {"", " ", "x".repeat(201)}) {
            try { KeysFile.put(bad, "k"); check(false, "a connection named “" + bad + "”"); } catch (IllegalArgumentException expected) { /* refused */ }
        }

        // an older file: moved in, the old one deleted; one that is already here keeps its own keys
        Path old = Config.ud().resolve("old-addon/keys.json");
        Files.createDirectories(old.getParent());
        Files.writeString(old, "{\"p1\": \"TEST-old\", \"p2\": [\"TEST-x\", \"TEST-y\"], \"many\": \"TEST-not-this\"}");
        eq(KeysFile.moveIn(old, "test/"), 2);
        check(!Files.exists(old), "the old file is gone once its keys are written");
        eq(KeysFile.first("test/p1"), "TEST-old");
        eq(KeysFile.list("test/p2"), List.of("TEST-x", "TEST-y"));
        eq(KeysFile.list("test/many"), List.of("TEST-1", "TEST-2"), "a connection that has keys keeps them");
        eq(KeysFile.moveIn(old, "test/"), 0, "nothing to move the second time");

        // one that can't be read stays where it is, and nothing is lost
        Files.writeString(old, "{not json");
        eq(KeysFile.moveIn(old, "test/"), 0);
        check(Files.exists(old), "an unreadable old file is kept");
        Files.delete(old);

        for (String c : KeysFile.named("test/")) KeysFile.remove(c);
        check(KeysFile.named("test/").isEmpty());
    }
}
