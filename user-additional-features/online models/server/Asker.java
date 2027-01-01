package pixelstudios.addons.onlinemodels;

/** How one company's API is asked (2027-01-01), named by "asks" in its online-model.json; {@link Askers} keeps them. */
interface Asker {
    /** The studio's request for a role, asked of the company; its answer in the shape a model on this Mac gives, or why not. */
    Answer ask(Asked q) throws InterruptedException;
}
