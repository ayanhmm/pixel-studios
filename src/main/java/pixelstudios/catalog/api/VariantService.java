package pixelstudios.catalog.api;

import pixelstudios.http.Resp;

/** A picture's variants: which there are, which is the default, deleting one. */
public interface VariantService {
    /** Why this picture can't have variants asked about (no such picture, or an animation), or null. */
    Resp pictureRefusal(String imageId);

    /** 404 when the picture has no variant of this id ("default" is the default one), else null. */
    Resp variantRefusal(String imageId, String variantId);

    /** Another variant becomes the default. */
    Resp makeDefault(String imageId, String variantId);

    /** Into Recently deleted, unless it's the default or something uses it. */
    Resp delete(String imageId, String variantId);
}
