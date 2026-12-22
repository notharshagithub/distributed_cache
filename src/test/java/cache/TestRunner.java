package cache;

/** Minimal dependency-free test runner: runs every suite and fails the build on any failure. */
public final class TestRunner {

    @FunctionalInterface
    public interface Body { void run() throws Exception; }

    private static int passed;
    private static int failed;

    public static void test(String name, Body body) {
        try {
            body.run();
            passed++;
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + name + ": " + t);
        }
    }

    public static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void equal(Object expected, Object actual) {
        check(java.util.Objects.equals(expected, actual), "expected " + expected + " but was " + actual);
    }

    public static void main(String[] args) {
        CacheTests.run();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
