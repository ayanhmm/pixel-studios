package pixelstudios.util;

/**
 * (2027-01-02, the storage layer) Who is asking: it goes from a route to its service and on to the store. It is always
 * {@link #OWNER} for now, and nothing is refused because of it; once there is a sign-in, each person gets their own.
 */
public record Who(String id) {
    /** The person who owns this studio. */
    public static final Who OWNER = new Who("owner");
}
