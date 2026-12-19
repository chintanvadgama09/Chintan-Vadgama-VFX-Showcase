package cvapps.simplestickies;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The few Google Drive calls sync needs. Everything lives in the hidden app folder of the user's own Drive,
 * which is the only thing the app's permission lets it see.
 */
final class Drive {
    private static final String NAME = "notes.json";
    private final String token;

    Drive(String token) {
        this.token = token;
    }

    static final class HttpError extends IOException {
        final int code;

        HttpError(int code, String body) {
            super("HTTP " + code + ": " + body);
            this.code = code;
        }
    }

    static final class Remote {
        final String id, md5;

        Remote(JSONObject o) throws JSONException {
            id = o.getString("id");
            md5 = o.optString("md5Checksum", "");
        }
    }

    String email() throws IOException, JSONException {
        return new JSONObject(text(call("GET", "/drive/v3/about?fields=user(emailAddress)", null, null)))
                .getJSONObject("user").getString("emailAddress");
    }

    /** Oldest first. Normally one file; two only if two phones made the very first backup at the same moment. */
    List<Remote> list() throws IOException, JSONException {
        JSONArray a = new JSONObject(text(call("GET", "/drive/v3/files?spaces=appDataFolder&orderBy=createdTime"
                + "&pageSize=100&q=name%3D%27" + NAME + "%27&fields=files(id,md5Checksum)", null, null)))
                .getJSONArray("files");
        ArrayList<Remote> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(new Remote(a.getJSONObject(i)));
        return l;
    }

    String download(String id) throws IOException {
        return text(call("GET", "/drive/v3/files/" + id + "?alt=media", null, null));
    }

    Remote create(byte[] content) throws IOException, JSONException {
        String b = "simplestickies-boundary-7f3a91c2";
        ByteArrayOutputStream o = new ByteArrayOutputStream(content.length + 400);
        o.write(("--" + b + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                + "{\"name\":\"" + NAME + "\",\"parents\":[\"appDataFolder\"]}\r\n--" + b
                + "\r\nContent-Type: application/json\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        o.write(content);
        o.write(("\r\n--" + b + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return new Remote(new JSONObject(text(call("POST",
                "/upload/drive/v3/files?uploadType=multipart&fields=id,md5Checksum",
                "multipart/related; boundary=" + b, o.toByteArray()))));
    }

    Remote update(String id, byte[] content) throws IOException, JSONException {
        return new Remote(new JSONObject(text(call("PATCH",
                "/upload/drive/v3/files/" + id + "?uploadType=media&fields=id,md5Checksum",
                "application/json", content))));
    }

    void delete(String id) throws IOException {
        call("DELETE", "/drive/v3/files/" + id, null, null);
    }

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    private byte[] call(String method, String path, String type, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(Env.API + path).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setUseCaches(false);
            c.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                c.setFixedLengthStreamingMode(body.length);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(body);
                }
            }
            int code = c.getResponseCode();
            if (code / 100 != 2) throw new HttpError(code, text(read(c.getErrorStream())));
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        try (InputStream i = in) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }
}
