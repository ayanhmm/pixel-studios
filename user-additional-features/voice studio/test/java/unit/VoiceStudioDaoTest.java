package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.dao.VoicePresetDao;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.fail;

/** Unit tests: the voice studio's working files and the voices it keeps, on an empty data folder. */
public final class VoiceStudioDaoTest {
    private VoiceStudioDaoTest() {}

    public static void run() {
        try {
            Path render = StudioFiles.writeRender(new byte[] {1, 2, 3});
            check(render.getParent().equals(StudioFiles.dir()) && render.getFileName().toString().matches("render-[0-9a-f]+\\.wav"), render);
            check(StudioFiles.url(render).startsWith("user-data/") && StudioFiles.url(render).endsWith(render.getFileName().toString()), StudioFiles.url(render));
            Path piece = StudioFiles.newPiece();
            Files.write(piece, new byte[] {1});
            String id = piece.getFileName().toString().replace(".wav", "");
            eq(StudioFiles.pieceFile(Util.obj("piece", id)).toString(), piece.toString());
            refused("../etc", "No such piece: ../etc");
            refused("piece-000000000000", "A take is gone (the studio keeps them a day): record it again.");
            StudioFiles.clearOld();
            check(Files.exists(piece) && Files.exists(render), "new files stay");
            Files.delete(piece);
            Files.delete(render);

            eq((long) VoicePresetDao.list().size(), 0L);
            VoicePresetDao.write(List.of(Util.obj("id", "vv-unit", "name", "Unit")));
            eq(VoicePresetDao.list().get(0).get("name"), "Unit");
            VoicePresetDao.write(List.of());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void refused(String id, String why) {
        try { StudioFiles.pieceFile(Util.obj("piece", id)); } catch (IllegalArgumentException e) { eq(e.getMessage(), why); return; }
        throw fail("accepted", id);
    }
}
