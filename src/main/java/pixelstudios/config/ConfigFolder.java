package pixelstudios.config;

import pixelstudios.util.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** One configs folder as it applies: the shipped one, with the override folders over it. A file at the same relative
 *  path in a later folder wins, whole; a file only an override has counts too. */
final class ConfigFolder {
    private final List<Path> layers;   // the shipped folder first, the strongest override last

    ConfigFolder(List<Path> layers) { this.layers = layers; }

    /** The file that applies at this relative path, or null. */
    Path file(String relative) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            Path f = layers.get(i).resolve(relative);
            if (Files.isRegularFile(f)) return f;
        }
        return null;
    }

    /** The .json files under this sub-folder, at any depth: relative path → the file that applies, in path order. */
    Map<String, Path> files(String sub) {
        Map<String, Path> out = new TreeMap<>();
        for (Path layer : layers) {
            Path dir = layer.resolve(sub);
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> all = Files.walk(dir)) {
                all.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().endsWith(".json") && !f.getFileName().toString().startsWith("."))
                        .forEach(f -> out.put(layer.relativize(f).toString().replace('\\', '/'), f));
            } catch (IOException e) {
                throw new ConfigException("Can't read the folder " + name(dir) + ": " + e.getMessage());
            }
        }
        return out;
    }

    /** The file's JSON (an object or a list). */
    static Object read(Path file) {
        try {
            return Json.parse(Files.readString(file));
        } catch (IOException e) {
            throw new ConfigException("Can't read " + name(file) + ": " + e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new ConfigException(name(file) + " isn't valid JSON: " + e.getMessage());
        }
    }

    /** A file as messages name it: from the app folder when it's inside it. */
    static String name(Path file) {
        Path f = file.toAbsolutePath().normalize();
        return Config.app() != null && f.startsWith(Config.app()) ? Config.app().relativize(f).toString().replace('\\', '/') : f.toString();
    }
}
