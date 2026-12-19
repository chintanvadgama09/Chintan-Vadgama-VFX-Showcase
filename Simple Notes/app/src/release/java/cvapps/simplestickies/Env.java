package cvapps.simplestickies;

/** Where sync talks to. The debug build has its own version of this file. */
final class Env {
    static final String API = "https://www.googleapis.com";
    /** Only used by the debug build, to test without a Google account. */
    static final String TEST_TOKEN = null;

    private Env() {
    }
}
