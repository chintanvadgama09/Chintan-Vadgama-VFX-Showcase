package cvapps.simplestickies;

/** Debug builds sync with tools/mock_drive.py on the development PC instead of real Google Drive. */
final class Env {
    static final String API = "http://10.0.2.2:8765";
    static final String TEST_TOKEN = "test-token";

    private Env() {
    }
}
