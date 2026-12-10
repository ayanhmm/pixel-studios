package testsupport.helpers;

/** One test group. The groups share one studio and run in the order runner/Order.java lists them. */
@FunctionalInterface
public interface Group {
    void run(Ctx ctx) throws Exception;
}
