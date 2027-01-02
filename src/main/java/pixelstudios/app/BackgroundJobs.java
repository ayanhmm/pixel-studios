package pixelstudios.app;

import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.SoundCues;
import pixelstudios.catalog.Transparency;
import pixelstudios.config.Config;
import pixelstudios.connections.Posts;
import pixelstudios.connections.Sites;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.queues.QueueServiceImpl;
import pixelstudios.ai.CardPictures;
import pixelstudios.voices.VoiceJobs;
import pixelstudios.voices.VoicePieces;
import pixelstudios.util.Log;
import pixelstudios.videos.Builder;

/**
 * The libraries loaded and the clocks and queues started once the data is in (2026-12-17, out of {@code Main}, same
 * order). One tool on its own (its start.sh) loads only what it uses and writes nothing at start.
 */
final class BackgroundJobs {
    private BackgroundJobs() {}

    static void start() {
        if (Config.tool()) { toolOnly(); return; }
        synchronized (Store.LOCK) { Accounts.linkMigrated(); }
        Posts.markInterrupted();
        Sites.startClock();
        synchronized (Store.LOCK) { MediaStore.writeIndex(); }   // user-data/media/image-index.json, up to date from the start
        synchronized (Store.LOCK) { Instructions.load(); Styles.load(); Guides.load(); Movements.load(); Aspects.load(); Poses.load(); Deliveries.load(); SoundCues.load(); VoiceSamples.load(); }   // and user-data/work/user-instructions.md, up to date
        synchronized (Store.LOCK) { Movements.splitTypes(); }   // (once, 2026-12-03) 2D and 3D movements part ways
        Posts.startClock();   // scheduled posts: sent by the publishing add-on, or marked failed without it
        Watcher.start();
        Builder.start();   // the build queue: a build stopped by the last quit goes first in line again
        QueueServiceImpl.register(new CardPictures());   // (2026-12-29) the waiting lines of work: card pictures
        VoiceJobs voices = new VoiceJobs(new QueueServiceImpl());   // (2027-01-01) and scene voices (Make all voices)
        QueueServiceImpl.register(voices);
        pixelstudios.videos.Builds.voicesWaiting(voices::waitingFor);   // a video whose voices still wait is built after them
        pixelstudios.voices.VoiceJobs.onChange(pixelstudios.videos.Builds::positions);
        synchronized (Store.LOCK) { VoicePieces.sweep(); }   // kept lines of scenes that are gone
        QueueServiceImpl.start();   // a job stopped by the last quit goes first in its line again
        Transparency.start();   // saved pictures not yet looked at: with or without a background (once)
    }

    /** (2026-12-03) One tool on its own: what it uses, nothing written at start. */
    private static void toolOnly() {
        synchronized (Store.LOCK) { Movements.load(); Aspects.load(); Poses.load(); Deliveries.load(); SoundCues.load(); VoiceSamples.load(); }
        if (Config.toolName().equals("drawing-desk")) Transparency.start();
        Log.info("Only " + Config.toolName() + " (its own user-data/ keeps only what it uses)");
    }
}
