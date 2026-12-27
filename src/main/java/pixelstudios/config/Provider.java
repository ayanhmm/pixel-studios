package pixelstudios.config;

/** An AI provider offered by an add-on's providers.json; {@code keysAt} is where to get a key ("" = nowhere),
 *  {@code usageNotes} what it is good for ("" = nothing said). */
public record Provider(String name, String style, String url, String plan, String keysAt, String usageNotes) {}
