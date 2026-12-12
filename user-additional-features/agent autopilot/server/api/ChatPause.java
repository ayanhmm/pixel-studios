package pixelstudios.addons.autopilot.api;

/**
 * Thrown inside a chat's turn when it has to stop and wait for the owner: a paid model needs their yes, or a token or
 * money cap was reached. (Review 2026-12-11 #2) It is public so a tool runner that catches failures lets it through: a
 * tool that fails on it would leave the chat going on with the question unanswered.
 */
public class ChatPause extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public ChatPause(String message) { super(message); }
}
