package net.kdt.pojavlaunch.fragments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** News / patch-notes cards from Mojang's launchercontent files (same source as desktop). */
public class CxwNewsFragment extends Fragment {
    public static final String TAG = "CXW_NEWS";
    private static final String ARG_FEED = "feed";
    private static final String ARG_TITLE = "title_res";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String CONTENT_BASE = "https://launchercontent.mojang.com/v2/";

    private LinearLayout rowsLayout;
    private TextView statusView;
    private Button retryButton;
    private String feed = "news.json";

    public CxwNewsFragment() {
        super(R.layout.fragment_cxw_news);
    }

    public static CxwNewsFragment newInstance(String feed) {
        CxwNewsFragment fragment = new CxwNewsFragment();
        Bundle args = new Bundle();
        args.putString(ARG_FEED, feed);
        fragment.setArguments(args);
        return fragment;
    }

    public static CxwNewsFragment newInstance(String feed, int titleRes) {
        CxwNewsFragment fragment = newInstance(feed);
        fragment.getArguments().putInt(ARG_TITLE, titleRes);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        rowsLayout = view.findViewById(R.id.cxw_news_rows);
        statusView = view.findViewById(R.id.cxw_news_status);
        retryButton = view.findViewById(R.id.cxw_news_retry);
        TextView title = view.findViewById(R.id.cxw_news_title);
        if (getArguments() != null) {
            String argFeed = getArguments().getString(ARG_FEED);
            if (argFeed != null && !argFeed.isEmpty()) feed = argFeed;
            int titleRes = getArguments().getInt(ARG_TITLE);
            if (titleRes != 0) title.setText(titleRes);
        }
        retryButton.setOnClickListener(v -> load());
        load();
    }

    private void load() {
        statusView.setText(R.string.cxw_news_loading);
        retryButton.setVisibility(View.GONE);
        rowsLayout.removeAllViews();
        String url = CONTENT_BASE + feed;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                JSONArray entries = fetchEntries(url);
                MAIN.post(() -> showEntries(entries));
            } catch (Exception e) {
                MAIN.post(() -> {
                    statusView.setText(R.string.cxw_news_error);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private JSONArray fetchEntries(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestProperty("User-Agent", "CxWLauncher/Android");
        conn.connect();
        if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
            conn.disconnect();
            throw new java.io.IOException("HTTP " + conn.getResponseCode());
        }
        String body = new String(readAll(conn.getInputStream()), StandardCharsets.UTF_8);
        conn.disconnect();
        body = body.trim();
        if (body.startsWith("{")) {
            JSONArray entries = new JSONObject(body).optJSONArray("entries");
            return entries != null ? entries : new JSONArray();
        }
        return new JSONArray(body);
    }

    private byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[65536];
        int read;
        while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
        return buffer.toByteArray();
    }

    private void showEntries(JSONArray entries) {
        List<JSONObject> items = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry != null) items.add(entry);
        }
        statusView.setText(items.isEmpty() ? getString(R.string.cxw_news_empty) : "");
        for (JSONObject entry : items) {
            rowsLayout.addView(buildCard(entry));
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private View buildCard(JSONObject entry) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.cxw_card);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        card.setLayoutParams(params);

        String imageUrl = entryImage(entry);
        if (imageUrl != null) {
            ImageView image = new ImageView(requireContext());
            image.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(160)));
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image);
            loadImage(imageUrl, image);
        }

        String category = entry.optString("category");
        if (!category.isEmpty()) {
            TextView categoryView = new TextView(requireContext());
            categoryView.setText(category);
            categoryView.setTextColor(getResources().getColor(R.color.cxw_green_light));
            categoryView.setTextSize(12);
            categoryView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            categoryView.setPadding(0, dp(10), 0, 0);
            card.addView(categoryView);
        }

        TextView title = new TextView(requireContext());
        title.setText(entry.optString("title"));
        title.setTextColor(getResources().getColor(R.color.cxw_text));
        title.setTextSize(16);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(4), 0, 0);
        card.addView(title);

        String date = entry.optString("date");
        if (date.length() > 10) date = date.substring(0, 10);
        if (!date.isEmpty()) {
            TextView meta = new TextView(requireContext());
            meta.setText(date);
            meta.setTextColor(getResources().getColor(R.color.cxw_subtle));
            meta.setTextSize(14);
            card.addView(meta);
        }

        String text = entry.optString("text").replaceAll("<[^>]+>", "").trim();
        if (!text.isEmpty()) {
            TextView body = new TextView(requireContext());
            body.setText(text);
            body.setTextColor(getResources().getColor(R.color.cxw_subtle));
            body.setTextSize(14);
            body.setMaxLines(3);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            body.setPadding(0, dp(6), 0, 0);
            card.addView(body);
        }

        String link = entry.optString("readMoreLink");
        if (!link.isEmpty()) {
            TextView more = new TextView(requireContext());
            more.setText("Read more  →");
            more.setTextColor(getResources().getColor(R.color.cxw_green_light));
            more.setTextSize(14);
            more.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            more.setPadding(0, dp(10), 0, 0);
            more.setOnClickListener(v -> Tools.openURL(requireActivity(), link));
            card.addView(more);
        }
        return card;
    }

    private String entryImage(JSONObject entry) {
        for (String key : new String[]{"playPageImage", "newsPageImage", "image"}) {
            JSONObject image = entry.optJSONObject(key);
            if (image != null && image.has("url")) {
                String url = image.optString("url");
                if (url.startsWith("/")) return "https://www.minecraft.net" + url;
                return url;
            }
        }
        return null;
    }

    private void loadImage(String url, ImageView target) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestProperty("User-Agent", "CxWLauncher/Android");
                conn.connect();
                if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                    Bitmap bitmap = BitmapFactory.decodeStream(conn.getInputStream());
                    if (bitmap != null) {
                        MAIN.post(() -> {
                            if (target != null) target.setImageBitmap(bitmap);
                        });
                    }
                }
                conn.disconnect();
            } catch (Exception ignored) {}
        });
    }
}
