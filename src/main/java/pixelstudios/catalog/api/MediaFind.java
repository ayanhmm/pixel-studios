package pixelstudios.catalog.api;

import java.util.List;

/**
 * (2026-12-28) One paged search of the pictures or the sounds, checked (catalog.validation.MediaFindValidator).
 *
 * @param list   images or audio
 * @param words  what was typed, read as the page reads a search ({@link pixelstudios.util.WordSearch}); blank: everything
 * @param tags   every one of these of the item's own tags (lower case)
 * @param kind   music, voice or effect (audio); for images picture, svg or lottie, or (2026-12-29) a shelf of the Library:
 *               3d (a 3D model), surface (a material to put on 3D things), scene3d, flat (a picture that is none of them);
 *               several with commas: any of them; blank: any
 * @param ids    only these ids (null: any)
 * @param sort   blank (as the lists are kept: newest first), name, newest, oldest; for sounds also short and long
 * @param first  a tag whose items come first (a picker's "Tagged thing"), the rest after them
 * @param hidden whether hidden items are kept too
 * @param page   which page, from 1
 * @param per    how many on a page
 * @param idsOnly each item as its id only
 */
public record MediaFind(String list, String words, List<String> tags, String kind, List<String> ids, String sort, String first,
                        boolean hidden, int page, int per, boolean idsOnly) {
    /** A page's size when none is asked for, and the most it can be (each item whole; ids only). */
    public static final int PER = 40, MOST = 100, MOST_IDS = 2000;
    /** The most ids one search may name. */
    public static final int MOST_ONLY = 5000;
}
