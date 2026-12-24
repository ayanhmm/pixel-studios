package pixelstudios.util;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;

/**
 * Files only the owner may read (sign-ins, keys), and putting a finished file in another's place (2026-12-24). A Mac and
 * Linux have file modes (rw-------); Windows has access lists, so there the list names the owner alone.
 */
public final class PrivateFile {
    private PrivateFile() {}

    /** Makes an empty file only the owner can open, from the moment it exists: before anything is written into it. */
    public static void create(Path p) throws IOException {
        if (posix(p)) { Files.createFile(p, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))); ownerOnly(p); return; }
        Files.createFile(p);
        ownerOnly(p);
    }

    /** Only the owner may read or change this file. */
    public static void ownerOnly(Path p) throws IOException {
        if (posix(p)) { Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------")); return; }
        AclFileAttributeView list = Files.getFileAttributeView(p, AclFileAttributeView.class);
        if (list == null) return;   // a disk without access lists (a USB stick)
        list.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(owner(p, list)).setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
    }

    /** The signed-in person; the file's owner when Windows doesn't know them by that name (a work account). */
    private static UserPrincipal owner(Path p, AclFileAttributeView list) throws IOException {
        try { return p.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(System.getProperty("user.name")); }
        catch (IOException unknown) { return list.getOwner(); }
    }

    private static boolean posix(Path p) { return p.getFileSystem().supportedFileAttributeViews().contains("posix"); }

    /**
     * Puts a finished file in to's place, in one step where the disk can. Windows refuses while something else (a virus
     * scanner, a search indexer) has the old file open for a moment, so there it is tried again for up to a second.
     */
    public static void replace(Path finished, Path to) throws IOException {
        for (int tries = 1; ; tries++) {
            try {
                Files.move(finished, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(finished, to, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (FileSystemException e) {
                if (!Computer.WINDOWS || tries >= 20 || !(e instanceof AccessDeniedException || Files.exists(finished))) throw e;
                Util.sleep(0.05);
            }
        }
    }
}
