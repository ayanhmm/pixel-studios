package pixelstudios.config;

/** (2027-01-01) One config entry as a {@link ConfigSource} gives it. name: its place under the owner's configs, without
 *  ".json" ("options/render-options", "sites/video/runway"). value: its JSON (an object or a list). from: how an error
 *  names it, such as the file's path. */
public record ConfigEntry(String name, Object value, String from) {
    /** The last part of the name ("runway" for "sites/video/runway"). */
    public String id() { int i = name.lastIndexOf('/'); return i < 0 ? name : name.substring(i + 1); }
}
