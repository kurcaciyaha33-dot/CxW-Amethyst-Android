package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** GitHub-release updater for ABI-specific Android APKs. */
public class CxwUpdateFragment extends Fragment {
    private static final String RELEASES = "https://api.github.com/repos/kurcaciyaha33-dot/CxW-Launcher/releases";
    private static final String UA = "CxWLauncher/" + BuildConfig.VERSION_NAME + " (https://github.com/kurcaciyaha33-dot/CxW-Launcher)";
    private static final Pattern VERSION = Pattern.compile("^[vV]?(\\d+(?:\\.\\d+){1,3})$");
    private static final Pattern TAG = Pattern.compile("(?i)#\\s*va-update\\s*\\(([^)]*)\\)");
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TextView status;
    private TextView current;
    private ProgressBar progress;
    private Button checkButton;
    private Button installButton;
    private ReleaseAsset update;
    private File pendingApk;

    public CxwUpdateFragment() { super(R.layout.fragment_cxw_update); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        status = view.findViewById(R.id.cxw_update_status);
        current = view.findViewById(R.id.cxw_update_current);
        progress = view.findViewById(R.id.cxw_update_progress);
        checkButton = view.findViewById(R.id.cxw_update_check);
        installButton = view.findViewById(R.id.cxw_update_install);
        String abi = deviceAbi();
        current.setText("Versi " + BuildConfig.VERSION_NAME + "  ·  Android " + (abi.isEmpty() ? "Universal" : abi));
        checkButton.setOnClickListener(v -> checkForUpdates());
        installButton.setOnClickListener(v -> downloadUpdate());
        checkForUpdates();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (pendingApk != null && canInstallPackages()) {
            File ready = pendingApk;
            pendingApk = null;
            openInstaller(ready);
        }
    }

    private void checkForUpdates() {
        checkButton.setEnabled(false);
        installButton.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        status.setText("Memeriksa release GitHub untuk ABI perangkat...");
        WORKER.execute(() -> {
            try {
                ReleaseAsset found = findUpdate(BuildConfig.VERSION_NAME, deviceAbi());
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    checkButton.setEnabled(true);
                    progress.setVisibility(View.GONE);
                    update = found;
                    if (found == null) {
                        status.setText("Versi ini sudah terbaru untuk Android " + (deviceAbi().isEmpty() ? "Universal" : deviceAbi()) + ".");
                    } else {
                        status.setText("CxW Launcher " + found.version + " tersedia · " + found.name);
                        installButton.setText("Download update");
                        installButton.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    checkButton.setEnabled(true);
                    progress.setVisibility(View.GONE);
                    status.setText("Pemeriksaan gagal: " + e.getMessage());
                });
            }
        });
    }

    private ReleaseAsset findUpdate(String currentVersion, String abi) throws Exception {
        JSONArray releases = new JSONArray();
        for (int page = 1; ; page++) {
            JSONArray batch = requestArray(RELEASES + "?per_page=100&page=" + page);
            for (int i = 0; i < batch.length(); i++) releases.put(batch.get(i));
            if (batch.length() < 100) break;
        }
        List<ReleaseAsset> candidates = new ArrayList<>();
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft") || release.optBoolean("prerelease")) continue;
            String version = release.optString("tag_name", "").replaceFirst("^[vV]", "");
            if (!isVersion(version) || compareVersions(version, currentVersion) <= 0) continue;
            if (!isAndroidTagged(release.optString("body", ""), abi)) continue;
            ReleaseAsset asset = findAsset(release.optJSONArray("assets"), version, abi);
            if (asset != null) candidates.add(asset);
        }
        if (candidates.isEmpty()) return null;
        Collections.sort(candidates, (left, right) -> compareVersions(right.version, left.version));
        return candidates.get(0);
    }

    private static boolean isAndroidTagged(String body, String abi) {
        Matcher matcher = TAG.matcher(body == null ? "" : body);
        while (matcher.find()) {
            String[] values = matcher.group(1).toLowerCase(Locale.ROOT).split("[,;|\\s]+");
            if (values.length == 0 || !"android".equals(values[0])) continue;
            if (values.length == 1) return true;
            boolean hasAbi = false;
            for (int i = 1; i < values.length; i++) {
                String value = values[i].trim();
                if (value.isEmpty() || "all".equals(value) || "any".equals(value) || "universal".equals(value) || "*".equals(value)) return true;
                if ("arm64-v8a".equals(value) || "armeabi-v7a".equals(value) || "x86_64".equals(value) || "x86".equals(value)) {
                    hasAbi = true;
                    if (abi != null && abi.equalsIgnoreCase(value)) return true;
                }
            }
            if (!hasAbi) return true;
        }
        return false;
    }

    private static ReleaseAsset findAsset(JSONArray assets, String version, String abi) {
        if (assets == null) return null;
        // Canonical release APKs are unversioned (CxWLauncher-{abi}.apk);
        // also accept versioned and debug-suffixed names from manual uploads.
        String v = version == null ? "" : version.toLowerCase(Locale.ROOT);
        boolean hasAbi = abi != null && !abi.isEmpty();
        String abiLower = hasAbi ? abi.toLowerCase(Locale.ROOT) : "";
        ReleaseAsset best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject item = assets.optJSONObject(i);
            if (item == null) continue;
            String lower = item.optString("name", "").toLowerCase(Locale.ROOT);
            int score = -1;
            if (hasAbi && (lower.equals("cxwlauncher-" + abiLower + ".apk")
                    || (!v.isEmpty() && lower.equals("cxwlauncher-" + abiLower + "-" + v + ".apk")))) {
                score = 0;
            } else if (lower.equals("cxwlauncher-universal.apk")
                    || (!v.isEmpty() && lower.equals("cxwlauncher-universal-" + v + ".apk"))) {
                score = 1;
            } else if (hasAbi && !v.isEmpty() && lower.equals("cxwlauncher-" + abiLower + "-" + v + "-debug.apk")) {
                score = 2;
            } else if (!v.isEmpty() && lower.equals("cxwlauncher-universal-" + v + "-debug.apk")) {
                score = 3;
            }
            if (score >= 0 && score < bestScore) {
                bestScore = score;
                best = fromAsset(item, version);
                if (score == 0) break;
            }
        }
        return best;
    }

    private void downloadUpdate() {
        if (update == null) return;
        final android.content.Context appContext = requireContext().getApplicationContext();
        checkButton.setEnabled(false);
        installButton.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(update.size <= 0);
        if (update.size > 0) {
            progress.setMax((int) Math.min(update.size, Integer.MAX_VALUE));
            progress.setProgress(0);
        }
        status.setText("Mengunduh " + update.name + "...");
        ReleaseAsset selected = update;
        WORKER.execute(() -> {
            File file = null;
            try {
                File dir = new File(appContext.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Folder update tidak dapat dibuat.");
                file = new File(dir, selected.name);
                download(selected, file, (downloaded, total) -> MAIN.post(() -> {
                    if (!isAdded()) return;
                    if (total > 0) {
                        progress.setIndeterminate(false);
                        progress.setMax((int) Math.min(total, Integer.MAX_VALUE));
                        progress.setProgress((int) Math.min(downloaded, Integer.MAX_VALUE));
                        status.setText("Mengunduh " + selected.name + " · " + (downloaded * 100 / total) + "%");
                    }
                }));
                File ready = file;
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    checkButton.setEnabled(true);
                    installButton.setEnabled(true);
                    status.setText("Unduhan selesai: " + ready.getName() + (selected.verified ? " · SHA-256 cocok" : ""));
                    installOrRequestPermission(ready);
                });
            } catch (Exception e) {
                if (file != null) file.delete();
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    checkButton.setEnabled(true);
                    installButton.setEnabled(true);
                    status.setText("Unduhan gagal: " + e.getMessage());
                });
            }
        });
    }

    private void installOrRequestPermission(File apk) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canInstallPackages()) {
            pendingApk = apk;
            status.setText("Izinkan pemasangan dari CxW Launcher pada halaman Android yang terbuka, lalu kembali ke sini.");
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + requireContext().getPackageName()));
            startActivity(settings);
            return;
        }
        openInstaller(apk);
    }

    private boolean canInstallPackages() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || requireContext().getPackageManager().canRequestPackageInstalls();
    }

    private void openInstaller(File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(requireContext(), requireContext().getPackageName() + ".cxwupdates", apk);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
            status.setText("Android Installer dibuka untuk CxW Launcher " + (update == null ? "" : update.version));
        } catch (Exception e) {
            status.setText("Tidak dapat membuka Android Installer: " + e.getMessage());
        }
    }

    private static boolean isVersion(String value) { return VERSION.matcher(value).matches(); }

    private static int compareVersions(String left, String right) {
        String[] a = left.replaceFirst("^[vV]", "").split("\\.");
        String[] b = right.replaceFirst("^[vV]", "").split("\\.");
        int size = Math.max(a.length, b.length);
        for (int i = 0; i < size; i++) {
            long av = i < a.length ? parsePart(a[i]) : 0;
            long bv = i < b.length ? parsePart(b[i]) : 0;
            if (av != bv) return av < bv ? -1 : 1;
        }
        return 0;
    }

    private static long parsePart(String value) {
        try { return Long.parseLong(value); } catch (NumberFormatException e) { return 0; }
    }

    private static String deviceAbi() {
        if (Build.SUPPORTED_ABIS == null) return "";
        for (String abi : Build.SUPPORTED_ABIS) {
            if ("arm64-v8a".equals(abi) || "armeabi-v7a".equals(abi) || "x86_64".equals(abi) || "x86".equals(abi)) return abi;
        }
        return "";
    }

    private static ReleaseAsset fromAsset(JSONObject item, String version) {
        ReleaseAsset result = new ReleaseAsset();
        result.name = item.optString("name");
        result.url = item.optString("browser_download_url");
        result.digest = item.optString("digest", "");
        result.size = item.optLong("size", 0);
        result.version = version;
        return result.url.isEmpty() ? null : result;
    }

    private static void download(ReleaseAsset asset, File destination, DownloadProgress listener) throws Exception {
        HttpURLConnection connection = open(asset.url);
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        long total = asset.size > 0 ? asset.size : connection.getContentLength();
        long downloaded = 0;
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[256 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
                sha256.update(buffer, 0, count);
                downloaded += count;
                if (listener != null) listener.onProgress(downloaded, total);
            }
        } catch (Exception e) {
            destination.delete();
            throw e;
        } finally {
            connection.disconnect();
        }
        if (asset.digest != null && asset.digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
            String expected = asset.digest.substring(asset.digest.indexOf(':') + 1).trim();
            if (!toHex(sha256.digest()).equalsIgnoreCase(expected)) {
                destination.delete();
                throw new IllegalStateException("SHA-256 tidak cocok dengan checksum GitHub.");
            }
            asset.verified = true;
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("User-Agent", UA);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) {
            connection.disconnect();
            throw new IllegalStateException("GitHub HTTP " + code);
        }
        return connection;
    }

    private static JSONArray requestArray(String url) throws Exception {
        HttpURLConnection connection = open(url);
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return new JSONArray(new String(output.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    private static class ReleaseAsset {
        String name;
        String url;
        String digest;
        String version;
        long size;
        boolean verified;
    }

    private interface DownloadProgress {
        void onProgress(long downloaded, long total);
    }
}
