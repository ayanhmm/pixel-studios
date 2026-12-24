package testsupport.helpers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

/** Who may open a file: rw------- on a Mac and Linux, an access list naming one person on Windows. */
public final class FileModes {
    private FileModes() {}

    /** Whether only the owner may read and change this file. */
    public static boolean ownerOnly(Path f) {
        try {
            if (f.getFileSystem().supportedFileAttributeViews().contains("posix"))
                return PosixFilePermissions.toString(Files.getPosixFilePermissions(f)).equals("rw-------");
            List<AclEntry> list = Files.getFileAttributeView(f, AclFileAttributeView.class).getAcl();
            return list.size() == 1 && list.get(0).principal().getName().toLowerCase().endsWith(System.getProperty("user.name").toLowerCase());
        } catch (IOException e) {
            throw new AssertionError("can't read who may open " + f + ": " + e);
        }
    }
}
