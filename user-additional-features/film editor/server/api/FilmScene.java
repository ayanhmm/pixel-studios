package pixelstudios.addons.filmeditor.api;

import java.nio.file.Path;

/** One scene's piece, as Compile would put it in: its file (made now if needed), its length, its name. */
public record FilmScene(String cid, String name, Path file, double len, boolean sound) {}
