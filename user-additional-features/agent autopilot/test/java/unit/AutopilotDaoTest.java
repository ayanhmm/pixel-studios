package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.dao.ChatDao;
import pixelstudios.addons.autopilot.dao.ScriptInboxDao;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: Auto-pilot's files. */
final class AutopilotDaoTest {
    private AutopilotDaoTest() {}

    static void run() throws IOException {
        chats();
        scripts();
    }

    private static void chats() throws IOException {
        eq(ChatDao.file("ch-unit01"), AutopilotData.dir().resolve("chats").resolve("ch-unit01.json"));
        ChatDao.write("ch-unit01", Util.obj("id", "ch-unit01", "title", "One"));
        eq(ChatDao.read("ch-unit01.json").get("title"), "One");
        check(ChatDao.fileNames().contains("ch-unit01.json"), "a saved chat is listed", ChatDao.fileNames());
        ChatDao.moveToDeleted("ch-unit01");
        check(!ChatDao.fileNames().contains("ch-unit01.json"), "a deleted chat isn't listed", ChatDao.fileNames());
        check(Files.isRegularFile(AutopilotData.dir().resolve("chats/deleted/ch-unit01.json")), "a deleted chat is kept");
        eq(ChatDao.read("ch-unit01.json").isEmpty(), true);
    }

    private static void scripts() throws IOException {
        Path dir = ScriptInboxDao.dir();
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("unit-a.json"), "{\"title\": \"A\"}");
        check(ScriptInboxDao.file("unit-a.json") != null, "a waiting script is found");
        eq(ScriptInboxDao.file("../unit-a.json"), null);
        eq(ScriptInboxDao.file("unit-missing.json"), null);
        check(ScriptInboxDao.files().contains(dir.resolve("unit-a.json")), "a waiting script is listed");
        ScriptInboxDao.moveTo(ScriptInboxDao.file("unit-a.json"), "done", Util.obj("video", "r-1"));
        eq(ScriptInboxDao.file("unit-a.json"), null);
        check(Files.readString(dir.resolve("done/unit-a.json")).contains("r-1"), "a script made into a video says which");
    }
}
