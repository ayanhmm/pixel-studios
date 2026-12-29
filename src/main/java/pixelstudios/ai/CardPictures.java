package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.catalog.Cards;
import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueKeys;
import pixelstudios.queues.api.QueueService;
import pixelstudios.queues.api.QueueWork;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Card pictures got from a line (2026-12-29, owner: "a queue per connection"): a video's or project's picture card
 * waits in the line of the connection its settings name, is painted (a model on this Mac) or searched for (an online
 * library) like Generate does, and what was got waits beside the card for an OK ({@code gen.pending}): "Use it" puts it
 * on the card, "Paint again" (or "Search again") drops it and puts the card back in line. Nothing is written for a card
 * deleted meanwhile, or whose settings changed. Compile's own getting of missing pictures ({@code /generate}) is
 * unchanged: it puts the picture on the card straight away.
 */
public final class CardPictures implements QueueWork {
    public static final String KIND = "card-picture";

    @Override public String kind() { return KIND; }

    /** The job's id: one per card, so a card waits once at most. */
    static String jobId(boolean isReel, String owner, String card) { return "pic-" + (isReel ? "r-" : "p-") + owner + "-" + card; }

    /** The card in its video or project, under the lock: [owner, card], or null when either is gone. */
    static Object[] find(boolean isReel, String ownerId, String cardId) {
        Map<String, Object> owner = isReel ? Store.REELS.get(ownerId) : Store.PROJECTS.get(ownerId);
        if (owner == null) return null;
        for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(cardId)) return new Object[]{owner, x};
        return null;
    }

    /** Puts one picture card in its connection's line (under nothing: it takes the lock for a moment). */
    public static Response queue(QueueService lines, boolean isReel, String ownerId, String cardId) {
        Map<String, Object> job;
        String name;
        synchronized (Store.LOCK) {
            Object[] f = find(isReel, ownerId, cardId);
            if (f == null) return Response.err(404, "No such card.");
            Map<String, Object> owner = Util.map(f[0]), card = Util.map(f[1]), spec = Util.map(card.get(Keys.GEN));
            if (spec.isEmpty()) return Response.err(400, "“" + Util.str(card, Keys.NAME) + "” has nothing to get: give it a prompt first.");
            Map<String, Object> gen = Generate.generator(Util.str(spec, Keys.VIA));
            if (gen == null) return Response.err(400, "What was picked to get it isn't in Connections any more.");
            boolean online = Util.str(gen, Keys.KIND).equals("search");
            name = Util.str(gen, Keys.NAME);
            String project = isReel ? Util.str(owner, Keys.PROJECT) : ownerId;
            job = Util.obj(QueueKeys.ID, jobId(isReel, ownerId, cardId), QueueKeys.QUEUE, Util.str(spec, Keys.VIA), QueueKeys.KIND, KIND,
                    QueueKeys.WHERE, online ? QueueKeys.ONLINE : QueueKeys.MAC, QueueKeys.NAME, Util.str(card, Keys.NAME),
                    QueueKeys.TITLE, Util.str(owner, isReel ? Keys.TITLE : Keys.NAME), QueueKeys.LINK, "/" + project + (isReel ? "/" + ownerId : ""),
                    Keys.OWNER, isReel ? "reel" : "project", AiKeys.OF, ownerId, Keys.CARD, cardId);
        }
        return lines.add(job, name);
    }

    /** "Get missing pictures" on a video's page: its picture cards that are due (its own, and its project's its scenes name). */
    public static Response queueMissing(QueueService lines, String reelId) {
        List<Object> due;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(reelId);
            if (reel == null) return Response.err(404, "Reel not found");
            due = new ArrayList<>();
            for (Object o : Generate.dueFor(reel)) { Map<String, Object> d = Util.map(o); if (Util.str(d, AiKeys.LIST).equals("images") && Util.map(Util.map(cardOf(reel, d)).get(Keys.GEN)).get(AiKeys.PENDING) == null) due.add(d); }
        }
        List<Object> added = new ArrayList<>(), refused = new ArrayList<>();
        for (Object o : due) {
            Map<String, Object> d = Util.map(o);
            boolean own = Util.str(d, Keys.OWNER).equals("reel");
            String owner;
            synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(reelId); owner = reel == null ? "" : own ? reelId : Util.str(reel, Keys.PROJECT); }
            Response r = queue(lines, own, owner, Util.str(d, Keys.ID));
            (r.status() == 200 ? added : refused).add(Util.obj(Keys.ID, Util.str(d, Keys.ID), Keys.NAME, Util.str(d, Keys.NAME), Keys.ERROR, r.status() == 200 ? null : Util.map(r.body()).get(Keys.ERROR)));
        }
        return Response.ok(Util.obj("queued", added, "refused", refused));
    }

    private static Object cardOf(Map<String, Object> reel, Map<String, Object> d) {
        Map<String, Object> owner = Util.str(d, Keys.OWNER).equals("reel") ? reel : pixelstudios.store.Records.project(reel);
        for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(Util.str(d, Keys.ID))) return x;
        return Map.of();
    }

    @Override public Outcome run(Map<String, Object> job, BooleanSupplier skipped) throws InterruptedException {
        boolean isReel = Util.str(job, Keys.OWNER).equals("reel");
        String ownerId = Util.str(job, AiKeys.OF), cardId = Util.str(job, Keys.CARD);
        Map<String, Object> card, spec;
        synchronized (Store.LOCK) {
            Object[] f = find(isReel, ownerId, cardId);
            if (f == null) return Outcome.dropped("its card was deleted");
            card = Util.map(f[1]);
            spec = new LinkedHashMap<>(Util.map(card.get(Keys.GEN)));
            if (spec.isEmpty()) return Outcome.dropped("its card has nothing to get");
            card = new LinkedHashMap<>(card);
        }
        List<Path> temps = new ArrayList<>();
        try {
            Object got = GenerateRun.produce(card, Generate.keyOf("image", Util.str(card, Keys.KIND)), spec, temps);
            if (got instanceof Response r) return Outcome.failed(String.valueOf(Util.map(r.body()).get(Keys.ERROR)));
            GenerateRun.Made made = (GenerateRun.Made) got;
            synchronized (Store.LOCK) {
                Object[] f = find(isReel, ownerId, cardId);
                if (f == null) return Outcome.dropped("its card was deleted while it was got (what was found is kept in the Catalog)");
                if (skipped.getAsBoolean()) return Outcome.dropped("skipped");
                Map<String, Object> owner = Util.map(f[0]), now = Util.map(f[1]), s = Util.map(now.get(Keys.GEN));
                if (s.isEmpty() || !Generate.sig(s).equals(made.sig())) return Outcome.dropped("its settings changed while it was got");
                Map<String, Object> k = made.kept();
                s.put(AiKeys.PENDING, Util.obj(Keys.ID, Util.str(k, Keys.ID), Keys.NAME, Util.str(k, Keys.NAME), Keys.FILE, Util.str(k, Keys.FILE),
                        Keys.VARIANT, Util.truthy(k, Keys.VARIANT) ? Util.str(k, Keys.VARIANT) : null, Keys.SIG, made.sig(), Keys.AT, Util.stamp(),
                        AiKeys.PASSED, made.passed(), AiKeys.ATTEMPTS, made.attempts()));
                Cards.save(owner, isReel);
                if (isReel) StoreChanges.touchReel(owner);
            }
            return Outcome.done();
        } catch (IOException | RuntimeException e) {
            return Outcome.failed(e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            for (Path t : temps) Util.deleteQuietly(t);
        }
    }

    /** "Use it": the picture waiting beside the card goes on it, as Generate would have put it. */
    public static Response use(boolean isReel, String ownerId, String cardId) {
        Map<String, Object> owner, card, p;
        synchronized (Store.LOCK) {
            Object[] f = find(isReel, ownerId, cardId);
            if (f == null) return Response.err(404, "No such card.");
            owner = Util.map(f[0]); card = Util.map(f[1]);
            Map<String, Object> s = Util.map(card.get(Keys.GEN));
            p = Util.map(s.get(AiKeys.PENDING));
            if (p.isEmpty()) return Response.err(409, "No picture is waiting for an OK on “" + Util.str(card, Keys.NAME) + "”.");
            if (!Util.str(p, Keys.SIG).equals(Generate.sig(s))) return Response.err(409, "Its settings changed after this picture was made: get it again.");
            if (!Store.IMAGES.containsKey(Util.str(p, Keys.ID)) || !Files.isRegularFile(pixelstudios.config.Config.ud().resolve(Util.str(p, Keys.FILE))))
                return Response.err(410, "The picture made for it is gone from the Catalog: get it again.");
        }
        Map<String, Object> kept = Util.obj(Keys.ID, Util.str(p, Keys.ID), Keys.NAME, Util.str(p, Keys.NAME), Keys.FILE, Util.str(p, Keys.FILE), Keys.VARIANT, p.get(Keys.VARIANT));
        try {
            return GenerateRun.apply(owner, isReel, card, "image", new GenerateRun.Made(kept, Util.truthy(p, AiKeys.PASSED), Util.list(p.get(AiKeys.ATTEMPTS)), Util.str(p, Keys.SIG)));
        } catch (IOException e) {
            return Response.err(500, "Couldn't put the picture on the card: " + e.getMessage());
        }
    }

    /** "Paint again" / "Search again": the waiting picture is let go (it stays in the Catalog) and the card goes back in line. */
    public static Response again(QueueService lines, boolean isReel, String ownerId, String cardId) {
        synchronized (Store.LOCK) {
            Object[] f = find(isReel, ownerId, cardId);
            if (f == null) return Response.err(404, "No such card.");
            if (Util.map(Util.map(f[1]).get(Keys.GEN)).remove(AiKeys.PENDING) != null) { Cards.save(Util.map(f[0]), isReel); if (isReel) StoreChanges.touchReel(Util.map(f[0])); }
        }
        return queue(lines, isReel, ownerId, cardId);
    }
}
