package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.CxwNewsCards;
import net.kdt.pojavlaunch.utils.CxwPlayBar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Desktop Home page: hero carousel (caption card + arrows + thumbnail rail),
 * play bar, then news previews.
 */
public class CxwHomePlayFragment extends Fragment {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int[][] SLIDES = {
            {R.string.cxw_nav_java, R.string.cxw_home_promo_body, R.drawable.cxw_slide_java},
            {R.string.cxw_nav_rust, R.string.cxw_page_rust_body, R.drawable.cxw_slide_rust},
            {R.string.cxw_nav_bedrock, R.string.cxw_bedrock_body, R.drawable.cxw_slide_bedrock},
            {R.string.cxw_nav_dungeons2, R.string.cxw_page_dungeons2_body, R.drawable.cxw_slide_dungeons2},
            {R.string.cxw_nav_dungeons, R.string.cxw_page_dungeons_body, R.drawable.cxw_slide_dungeons},
            {R.string.cxw_nav_legends, R.string.cxw_page_legends_body, R.drawable.cxw_slide_legends},
    };

    private ImageView slideImage;
    private TextView captionTitle;
    private TextView captionDesc;
    private final List<ImageButton> thumbs = new ArrayList<>();
    private mcVersionSpinner versionSpinner;
    private int slideIndex;

    public CxwHomePlayFragment() {
        super(R.layout.fragment_cxw_home_play);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        slideImage = view.findViewById(R.id.cxw_home_slide);
        captionTitle = view.findViewById(R.id.cxw_home_caption_title);
        captionDesc = view.findViewById(R.id.cxw_home_caption_desc);
        versionSpinner = view.findViewById(R.id.mc_version_spinner);

        LinearLayout thumbRail = view.findViewById(R.id.cxw_home_thumbs);
        for (int i = 0; i < SLIDES.length; i++) {
            final int index = i;
            ImageButton thumb = new ImageButton(requireContext());
            thumb.setImageResource(SLIDES[i][2]);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackgroundResource(R.drawable.cxw_thumb);
            thumb.setPadding(dp(2), dp(2), dp(2), dp(2));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(76), dp(46));
            params.bottomMargin = dp(8);
            thumb.setLayoutParams(params);
            thumb.setContentDescription(getString(SLIDES[i][0]));
            thumb.setOnClickListener(v -> showSlide(index));
            thumbRail.addView(thumb);
            thumbs.add(thumb);
        }
        view.findViewById(R.id.cxw_home_prev).setOnClickListener(
                v -> showSlide(slideIndex - 1));
        view.findViewById(R.id.cxw_home_next).setOnClickListener(
                v -> showSlide(slideIndex + 1));
        showSlide(0);

        CxwPlayBar.bind(this, view);
        loadNewsPreview(view.findViewById(R.id.cxw_home_news_rows), "home");
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showSlide(int index) {
        slideIndex = ((index % SLIDES.length) + SLIDES.length) % SLIDES.length;
        slideImage.setImageResource(SLIDES[slideIndex][2]);
        captionTitle.setText(SLIDES[slideIndex][0]);
        captionDesc.setText(SLIDES[slideIndex][1]);
        slideImage.setContentDescription(getString(SLIDES[slideIndex][0]));
        for (int i = 0; i < thumbs.size(); i++) {
            thumbs.get(i).setSelected(i == slideIndex);
        }
    }

    private void loadNewsPreview(LinearLayout rows, String edition) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                JSONArray entries = CxwNewsCards.fetchEntries("news.json");
                List<JSONObject> picked = new ArrayList<>();
                for (int i = 0; i < entries.length() && picked.size() < 4; i++) {
                    JSONObject entry = entries.optJSONObject(i);
                    if (entry != null && CxwNewsCards.matchesEdition(entry, edition)) picked.add(entry);
                }
                MAIN.post(() -> {
                    if (rows == null || getContext() == null) return;
                    for (JSONObject entry : picked) {
                        rows.addView(CxwNewsCards.buildCard(requireContext(), entry, MAIN));
                    }
                });
            } catch (Exception ignored) {
                // News preview is decorative on Home; failures stay silent.
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (versionSpinner != null) versionSpinner.reloadProfiles();
        if (getView() != null) CxwPlayBar.refreshPlayBar(getView());
    }
}
