package net.kdt.pojavlaunch.authenticator.elyby;

import static net.kdt.pojavlaunch.PojavApplication.sExecutorService;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.authenticator.listener.DoneListener;
import net.kdt.pojavlaunch.authenticator.listener.ErrorListener;
import net.kdt.pojavlaunch.authenticator.listener.ProgressListener;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Ely.by (Yggdrasil) authentication mirroring the desktop launcher_auth.py:
 * authenticate / validate / refresh against authserver.ely.by, plus
 * authlib-injector download for the -javaagent launch argument.
 */
public class ElybyBackgroundLogin {
    private static final String ELY_AUTH = "https://authserver.ely.by/auth";
    private static final String AUTHLIB_META = "https://authlib-injector.yushi.moe/artifact/latest.json";
    private static final String AUTHLIB_GITHUB = "https://api.github.com/repos/yushijinhun/authlib-injector/releases/latest";

    public static class ElybyAuthException extends Exception {
        public ElybyAuthException(String message) { super(message); }
    }

    /** Full Ely.by login. Callbacks are posted to the UI thread. */
    public static void login(String username, String password,
                             @Nullable ProgressListener progressListener,
                             @Nullable DoneListener doneListener,
                             @Nullable ErrorListener errorListener) {
        sExecutorService.execute(() -> {
            try {
                notifyProgress(progressListener, 1);
                String clientToken = UUID.randomUUID().toString().replace("-", "");
                JSONObject body = new JSONObject();
                body.put("username", username);
                body.put("password", password);
                body.put("clientToken", clientToken);
                body.put("requestUser", true);
                JSONObject data = postJson(ELY_AUTH + "/authenticate", body);
                notifyProgress(progressListener, 2);

                JSONObject profile = data.getJSONObject("selectedProfile");
                MinecraftAccount account = new MinecraftAccount();
                account.username = profile.getString("name");
                account.profileId = undashedToDashed(profile.getString("id"));
                account.accessToken = data.getString("accessToken");
                account.clientToken = data.optString("clientToken", clientToken);
                account.isMicrosoft = false;
                account.accountType = "elyby";
                account.expiresAt = 0;
                account.updateSkinFace();
                account.save();

                notifyProgress(progressListener, 3);
                // Best effort: the jar is also ensured on account selection/launch.
                try { ensureAuthlibInjector(); } catch (Exception e) {
                    Log.w("ElybyAuth", "authlib-injector download failed, will retry on launch: " + e);
                }

                if (doneListener != null) {
                    Tools.runOnUiThread(() -> doneListener.onLoginDone(account));
                }
            } catch (Exception e) {
                Log.e("ElybyAuth", "Ely.by authentication failed", e);
                if (errorListener != null) {
                    Tools.runOnUiThread(() -> errorListener.onLoginError(e));
                }
            }
            ProgressLayout.clearProgress(ProgressLayout.AUTHENTICATE_ELYBY);
        });
    }

    /** Validate the stored token, refreshing it when needed (same flow as desktop ensure_valid). */
    public static void ensureValid(MinecraftAccount account,
                                   @Nullable ProgressListener progressListener,
                                   @Nullable DoneListener doneListener,
                                   @Nullable ErrorListener errorListener) {
        sExecutorService.execute(() -> {
            try {
                notifyProgress(progressListener, 2);
                JSONObject body = new JSONObject();
                body.put("accessToken", account.accessToken);
                body.put("clientToken", account.clientToken);
                int validateCode = postJsonCode(ELY_AUTH + "/validate", body);
                if (validateCode != 204) {
                    body.put("requestUser", true);
                    JSONObject data = postJson(ELY_AUTH + "/refresh", body);
                    account.accessToken = data.getString("accessToken");
                    if (data.has("clientToken")) account.clientToken = data.getString("clientToken");
                    if (data.has("selectedProfile")) {
                        JSONObject profile = data.getJSONObject("selectedProfile");
                        account.username = profile.getString("name");
                        account.profileId = undashedToDashed(profile.getString("id"));
                    }
                    account.save();
                } else {
                    // Refresh the stored profile in case it was created before accountType existed.
                    account.accountType = "elyby";
                    account.isMicrosoft = false;
                    account.save();
                }
                try { ensureAuthlibInjector(); } catch (Exception e) {
                    Log.w("ElybyAuth", "authlib-injector download failed, will retry on launch: " + e);
                }
                notifyProgress(progressListener, 5);
                if (doneListener != null) {
                    Tools.runOnUiThread(() -> doneListener.onLoginDone(account));
                }
            } catch (Exception e) {
                Log.e("ElybyAuth", "Ely.by session validation failed", e);
                if (errorListener != null) {
                    Tools.runOnUiThread(() -> errorListener.onLoginError(
                            new ElybyAuthException("Ely.by: sesi kedaluwarsa atau gagal diperbarui. Silakan login Ely.by ulang.")));
                }
            }
            ProgressLayout.clearProgress(ProgressLayout.AUTHENTICATE_ELYBY);
        });
    }

    /** Download authlib-injector.jar once (like desktop ensure_authlib_injector). Blocking; call off the UI thread. */
    public static File ensureAuthlibInjector() throws IOException {
        File jar = new File(Tools.DIR_DATA, "authlib-injector.jar");
        if (jar.exists() && jar.length() > 10_000) return jar;

        String lastError = "no download URL";
        java.util.List<String> urls = new java.util.ArrayList<>();
        try {
            JSONObject meta = getJson(AUTHLIB_META);
            urls.add(meta.getString("download_url"));
        } catch (Exception ignored) {}
        try {
            JSONObject release = getJson(AUTHLIB_GITHUB);
            JSONArray assets = release.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if (asset.getString("name").endsWith(".jar")) {
                        urls.add(asset.getString("browser_download_url"));
                    }
                }
            }
        } catch (Exception ignored) {}

        for (String url : urls) {
            try {
                downloadTo(url, jar);
                return jar;
            } catch (Exception e) {
                lastError = e.toString();
            }
        }
        throw new IOException("Failed to download authlib-injector: " + lastError);
    }

    public static File authlibInjectorJar() {
        return new File(Tools.DIR_DATA, "authlib-injector.jar");
    }

    private static void notifyProgress(@Nullable ProgressListener listener, int step) {
        if (listener != null) Tools.runOnUiThread(() -> listener.onLoginProgress(step));
        ProgressLayout.setProgress(ProgressLayout.AUTHENTICATE_ELYBY, step * 20);
    }

    private static String undashedToDashed(String uuid) {
        return uuid.replaceFirst(
                "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5");
    }

    private static JSONObject postJson(String url, JSONObject body) throws Exception {
        HttpURLConnection conn = openPost(url, body.toString());
        int code = conn.getResponseCode();
        String response = Tools.read(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
        conn.disconnect();
        if (code < 200 || code >= 300) throw elyError(code, response);
        return new JSONObject(response);
    }

    private static int postJsonCode(String url, JSONObject body) throws Exception {
        HttpURLConnection conn = openPost(url, body.toString());
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            String response = Tools.read(conn.getErrorStream());
            conn.disconnect();
            if (code == 403) return code; // invalid token -> caller refreshes
            throw elyError(code, response);
        }
        conn.disconnect();
        return code;
    }

    private static ElybyAuthException elyError(int code, String response) {
        String message = "HTTP " + code;
        try {
            JSONObject data = new JSONObject(response);
            if (data.has("errorMessage")) message = data.getString("errorMessage");
        } catch (Exception ignored) {}
        if (message.toLowerCase(java.util.Locale.US).contains("two factor")) {
            message += " Masukkan password dengan format password:token (token 2FA dari aplikasi autentikator).";
        }
        return new ElybyAuthException("Ely.by: " + message);
    }

    private static HttpURLConnection openPost(String url, String json) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
        conn.setDoOutput(true);
        conn.setUseCaches(false);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        conn.setRequestProperty("Content-Length", Integer.toString(bytes.length));
        conn.connect();
        try (OutputStream out = conn.getOutputStream()) { out.write(bytes); }
        return conn;
    }

    private static JSONObject getJson(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
        conn.connect();
        int code = conn.getResponseCode();
        String response = Tools.read(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
        conn.disconnect();
        if (code < 200 || code >= 300) throw new IOException("HTTP " + code + " for " + url);
        return new JSONObject(response);
    }

    private static void downloadTo(String url, File target) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
        conn.connect();
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            throw new IOException("HTTP " + code + " for " + url);
        }
        File part = new File(target.getAbsolutePath() + ".part");
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
        conn.disconnect();
        if (!part.renameTo(target)) {
            java.nio.file.Files.move(part.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
