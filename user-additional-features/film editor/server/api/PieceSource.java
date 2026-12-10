package pixelstudios.addons.filmeditor.api;

import java.nio.file.Path;

/** A piece's source, worked out: its file, and what it is. */
public record PieceSource(Path file, boolean picture, boolean sound) {}
