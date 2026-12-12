package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.net.Uri;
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
 * CxW Rust System page on Android. The Rust system itself is a native
 * desktop program (embedded in CxW Launcher on desktop and available
 * standalone from its own repository); this page fetches its official
 * desktop builds (Windows/Linux/macOS) live from the CxW-Rust-System
 * GitHub releases so they can be downloaded to a PC/Mac. On Android,
 * Java Edition is played through CxW Launcher instead.
 */
public class CxwRustDownloadsFragment extends Fragment {
    public static final String TAG = "CXW_RUST_DOWNLOADS";
    private static final String SYSTEM_RELEASES_API =
            "https://api.github.com/repos/kurcaciyaha33-dot/CxW-Rust-System/releases/latest";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Map<String, String> PLATFORM_LABELS = new LinkedHashMap<>();
    static {
        PLATFORM_LABELS.put("-windows-x64.zip", "Windows x64");
        PLATFORM_LABELS.put("-windows-arm64.zip", "Windows ARM64");
        PLATFORM_LABELS.put("-linux-x86_64.zip", "Linux x86_64");
        PLATFORM_LABELS.put("-linux-arm64.zip", "Linux ARM64");
        PLATFORM_LABELS.put("-macos-x86_64.zip", "macOS (Intel)");
        PLATFORM_LABELS.put("-macos-arm64.zip", "macOS (Apple Silicon)");
    }

    private LinearLayout buttonsLayout;
    private TextView statusView;
    private Button retryButton;

    public CxwRustDownloadsFragment() {
        super(R.layout.fragment_cxw_rust);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        buttonsLayout = view.findViewById(R.id.cxw_rust_buttons);
        statusView = view.findViewById(R.id.cxw_rust_status);
        retryButton = view.findViewById(R.id.cxw_rust_retry);
        retryButton.setOnClickListener(v -> load());
        load();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void load() {
        statusView.setText(R.string.cxw_rust_loading);
        retryButton.setVisibility(View.GONE);
        buttonsLayout.removeAllViews();
        PojavApplication.sExecutorService.execute(() -> {
            try {
                JSONObject release = fetchLatestRelease(SYSTEM_RELEASES_API);
                JSONArray assets = release.optJSONArray("assets");
                List<String[]> rows = new ArrayList<>();
                if (assets != null) {
                    for (Map.Entry<String, String> platform : PLATFORM_LABELS.entrySet()) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset == null) continue;
                            String name = asset.optString("name");
                            if (name.endsWith(platform.getKey())) {
                                rows.add(new String[]{platform.getValue(),
                                        asset.optString("browser_download_url")});
                                break;
                            }
                        }
                    }
                }
                String tag = release.optString("tag_name", "");
                MAIN.post(() -> showRows(rows, tag));
            } catch (Exception e) {
                MAIN.post(this::showError);
            }
        });
    }

    private void showError() {
        statusView.setText(R.string.cxw_rust_error);
        retryButton.setVisibility(View.VISIBLE);
    }

    private void showRows(List<String[]> rows, String tag) {
        if (rows.isEmpty()) {
            showError();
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
            buttonsLayout.addView(button);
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
