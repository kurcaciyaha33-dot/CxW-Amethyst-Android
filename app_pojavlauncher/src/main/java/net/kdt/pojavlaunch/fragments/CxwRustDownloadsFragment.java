package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minecraft: Rust Edition page on Android. The top section offers the native
 * Android build (Starling APKs per ABI, fetched live from its latest release);
 * the bottom section offers the desktop builds (Windows/Linux/macOS) for the
 * user's PC. Both are pure download links to the official GitHub releases.
 */
public class CxwRustDownloadsFragment extends Fragment {
    public static final String TAG = "CXW_RUST_DOWNLOADS";
    private static final String STARLING_RELEASES_API =
            "https://api.github.com/repos/starling-client/starling/releases/latest";
    private static final String DESKTOP_RELEASES_API =
            "https://api.github.com/repos/kkerneldev/Elyhorizon/releases/latest";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Map<String, String> STARLING_ABI_LABELS = new LinkedHashMap<>();
    static {
        STARLING_ABI_LABELS.put("arm64-v8a", "Android · ARM64 (arm64-v8a)");
        STARLING_ABI_LABELS.put("armeabi-v7a", "Android · ARM32 (armeabi-v7a)");
        STARLING_ABI_LABELS.put("x86_64", "Android · x86_64");
        STARLING_ABI_LABELS.put("x86", "Android · x86");
    }

    private static final Map<String, String> PLATFORM_LABELS = new LinkedHashMap<>();
    static {
        PLATFORM_LABELS.put("-windows-x64.zip", "Windows x64");
        PLATFORM_LABELS.put("-linux-x86_64.tar.gz", "Linux x86_64");
        PLATFORM_LABELS.put("-macos-arm64.zip", "macOS (Apple Silicon)");
        PLATFORM_LABELS.put("-macos-x64.zip", "macOS (Intel)");
    }

    private LinearLayout starlingButtonsLayout;
    private TextView starlingStatusView;
    private LinearLayout desktopButtonsLayout;
    private TextView desktopStatusView;
    private Button retryButton;

    public CxwRustDownloadsFragment() {
        super(R.layout.fragment_cxw_rust);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        starlingButtonsLayout = view.findViewById(R.id.cxw_rust_buttons);
        starlingStatusView = view.findViewById(R.id.cxw_rust_status);
        desktopButtonsLayout = view.findViewById(R.id.cxw_rust_desktop_buttons);
        desktopStatusView = view.findViewById(R.id.cxw_rust_desktop_status);
        retryButton = view.findViewById(R.id.cxw_rust_retry);
        retryButton.setOnClickListener(v -> load());
        load();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void load() {
        starlingStatusView.setText(R.string.cxw_rust_loading);
        desktopStatusView.setText(R.string.cxw_rust_loading);
        retryButton.setVisibility(View.GONE);
        starlingButtonsLayout.removeAllViews();
        desktopButtonsLayout.removeAllViews();
        PojavApplication.sExecutorService.execute(() -> {
            loadStarling();
            loadDesktop();
        });
    }

    private void loadStarling() {
        try {
            JSONObject release = fetchLatestRelease(STARLING_RELEASES_API);
            JSONArray assets = release.optJSONArray("assets");
            List<String[]> rows = new ArrayList<>();
            if (assets != null) {
                String deviceAbi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
                List<String> abiOrder = new ArrayList<>();
                if (STARLING_ABI_LABELS.containsKey(deviceAbi)) abiOrder.add(deviceAbi);
                for (String abi : STARLING_ABI_LABELS.keySet()) {
                    if (!abiOrder.contains(abi)) abiOrder.add(abi);
                }
                for (String abi : abiOrder) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String name = asset.optString("name");
                        if (name.endsWith("-" + abi + ".apk")) {
                            rows.add(new String[]{STARLING_ABI_LABELS.get(abi),
                                    asset.optString("browser_download_url")});
                        }
                    }
                }
            }
            String tag = release.optString("tag_name", "");
            MAIN.post(() -> showRows(starlingButtonsLayout, starlingStatusView, rows, tag));
        } catch (Exception e) {
            MAIN.post(() -> showError(starlingStatusView));
        }
    }

    private void loadDesktop() {
        try {
            JSONObject release = fetchLatestRelease(DESKTOP_RELEASES_API);
            JSONArray assets = release.optJSONArray("assets");
            List<String[]> rows = new ArrayList<>();
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    String name = asset.optString("name");
                    for (Map.Entry<String, String> platform : PLATFORM_LABELS.entrySet()) {
                        if (name.endsWith(platform.getKey()) && !name.contains("setup")) {
                            rows.add(new String[]{platform.getValue(), asset.optString("browser_download_url")});
                        }
                    }
                }
            }
            String tag = release.optString("tag_name", "");
            MAIN.post(() -> showRows(desktopButtonsLayout, desktopStatusView, rows, tag));
        } catch (Exception e) {
            MAIN.post(() -> showError(desktopStatusView));
        }
    }

    private void showError(TextView statusView) {
        statusView.setText(R.string.cxw_rust_error);
        retryButton.setVisibility(View.VISIBLE);
    }

    private void showRows(LinearLayout layout, TextView statusView, List<String[]> rows, String tag) {
        if (rows.isEmpty()) {
            showError(statusView);
            return;
        }
        statusView.setText(tag.isEmpty() ? "" : tag);
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            Button button = new Button(requireContext(), null,
                    i == 0 ? R.style.Widget_CxW_Button_Primary : R.style.Widget_CxW_Button_Ghost);
            button.setText(row[0]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) params.topMargin = dp(10);
            button.setLayoutParams(params);
            button.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(row[1]));
                startActivity(intent);
            });
            layout.addView(button);
        }
    }

    private JSONObject fetchLatestRelease(String apiUrl) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
        conn.setRequestProperty("User-Agent", "CxWLauncher/Android");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.connect();
        if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
            int code = conn.getResponseCode();
            conn.disconnect();
            throw new java.io.IOException("HTTP " + code);
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = conn.getInputStream()) {
            byte[] chunk = new byte[65536];
            int read;
            while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
        }
        conn.disconnect();
        return new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
    }
}
