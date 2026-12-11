package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Shared Mojang news fetching + card building (desktop NewsFeed equivalent). */
public class CxwNewsCards {
    public static final String CONTENT_BASE = "https://launchercontent.mojang.com/v2/";

    private CxwNewsCards() {}

    public static JSONArray fetchEntries(String feed) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(CONTENT_BASE + feed).openConnection();
        conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
        conn.connect();
        if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
            conn.disconnect();
            throw new java.io.IOException("HTTP " + conn.getResponseCode());
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = conn.getInputStream()) {
            byte[] chunk = new byte[65536];
            int read;
            while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
        }
        conn.disconnect();
        String body = new String(buffer.toByteArray(), StandardCharsets.UTF_8).trim();
        if (body.startsWith("{")) {
            JSONArray entries = new JSONObject(body).optJSONArray("entries");
            return entries != null ? entries : new JSONArray();
        }
        return new JSONArray(body);
    }

    /** Desktop filter_news simplified: other=dungeons/legends/education, java, bedrock, general. */
    public static String editionOf(JSONObject entry) {
        StringBuilder text = new StringBuilder();
        text.append(entry.optString("category")).append(' ');
        Object newsType = entry.opt("newsType");
        if (newsType instanceof JSONArray) {
            JSONArray arr = (JSONArray) newsType;
            for (int i = 0; i < arr.length(); i++) text.append(arr.optString(i)).append(' ');
        } else if (newsType != null) {
            text.append(newsType.toString()).append(' ');
        }
        text.append(entry.optString("title"));
        String t = text.toString().toLowerCase(Locale.US);
        if (t.contains("dungeons") || t.contains("legends") || t.contains("education")) return "other";
        if (t.contains("java")) return "java";
        if (t.contains("bedrock") || t.contains("windows")) return "bedrock";
        return "general";
    }

    public static boolean matchesEdition(JSONObject entry, String edition) {
        String ed = editionOf(entry);
        if ("other".equals(ed)) return false;
        if ("home".equals(edition)) return true;
        return edition.equals(ed) || "general".equals(ed);
    }

    private static int dp(Context ctx, int value) {
        return (int) (value * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static String entryImage(JSONObject entry) {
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

    public static View buildCard(Context ctx, JSONObject entry, Handler main) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.cxw_card);
        card.setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(ctx, 10);
        card.setLayoutParams(params);

        String imageUrl = entryImage(entry);
        if (imageUrl != null) {
            ImageView image = new ImageView(ctx);
            image.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 150)));
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image);
            loadImage(imageUrl, image, main);
        }

        String category = entry.optString("category");
        if (!category.isEmpty()) {
            TextView categoryView = new TextView(ctx);
            categoryView.setText(category);
            categoryView.setTextColor(ctx.getResources().getColor(R.color.cxw_green_light));
            categoryView.setTextSize(12);
            categoryView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            categoryView.setPadding(0, dp(ctx, 8), 0, 0);
            card.addView(categoryView);
        }

        TextView title = new TextView(ctx);
        title.setText(entry.optString("title"));
        title.setTextColor(ctx.getResources().getColor(R.color.cxw_text));
        title.setTextSize(15);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(ctx, 4), 0, 0);
        card.addView(title);

        String date = entry.optString("date");
        if (date.length() > 10) date = date.substring(0, 10);
        if (!date.isEmpty()) {
            TextView meta = new TextView(ctx);
            meta.setText(date);
            meta.setTextColor(ctx.getResources().getColor(R.color.cxw_subtle));
            meta.setTextSize(14);
            card.addView(meta);
        }

        String text = entry.optString("text").replaceAll("<[^>]+>", "").trim();
        if (!text.isEmpty()) {
            TextView body = new TextView(ctx);
            body.setText(text);
            body.setTextColor(ctx.getResources().getColor(R.color.cxw_subtle));
            body.setTextSize(14);
            body.setMaxLines(3);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setPadding(0, dp(ctx, 6), 0, 0);
            card.addView(body);
        }

        String link = entry.optString("readMoreLink");
        if (!link.isEmpty()) {
            TextView more = new TextView(ctx);
            more.setText("Read more  →");
            more.setTextColor(ctx.getResources().getColor(R.color.cxw_green_light));
            more.setTextSize(14);
            more.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            more.setPadding(0, dp(ctx, 10), 0, 0);
            more.setOnClickListener(v -> Tools.openURL((android.app.Activity) ctx, link));
            card.addView(more);
        }
        return card;
    }

    private static void loadImage(String url, ImageView target, Handler main) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
                conn.connect();
                if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                    Bitmap bitmap = BitmapFactory.decodeStream(conn.getInputStream());
                    if (bitmap != null && main != null) {
                        main.post(() -> target.setImageBitmap(bitmap));
                    }
                }
                conn.disconnect();
            } catch (Exception ignored) {}
        });
    }
}
