package pixelstudios.ai.service;

import pixelstudios.util.Keys;
import pixelstudios.ai.Generate;
import pixelstudios.ai.GenerateRun;
import pixelstudios.ai.api.GenerateService;
import pixelstudios.catalog.Cards;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finding the card and what it asks for, then making its file ({@code ai.GenerateRun}). */
public final class GenerateServiceImpl implements GenerateService {
    @Override public Response generate(boolean isReel, String ownerId, boolean video, String cardId) {
        Map<String, Object> owner, card, spec;
        synchronized (Store.LOCK) {
            owner = isReel ? Store.REELS.get(ownerId) : Store.PROJECTS.get(ownerId);
            if (owner == null) return Response.err(404, isReel ? "Reel not found" : "No such project.");
            card = null;
            for (Map<String, Object> x : video ? Cards.videos(owner) : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(cardId)) card = x;
            if (card == null) return Response.err(404, "No such card.");
            spec = Util.map(card.get(Keys.GEN));
            if (spec.isEmpty()) return Response.err(400, "“" + Util.str(card, Keys.NAME) + "” has nothing to generate: give it a prompt first.");
            spec = new LinkedHashMap<>(spec);
        }
        List<Path> temps = new ArrayList<>();
        try {
            return GenerateRun.run(owner, isReel, card, video ? "bg_video" : Generate.keyOf("image", Util.str(card, Keys.KIND)), spec, temps);
        } catch (IOException | RuntimeException e) {
            return Response.err(502, "Generating “" + Util.str(card, Keys.NAME) + "” didn't work: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        } finally {
            for (Path t : temps) Util.deleteQuietly(t);
        }
    }
}
