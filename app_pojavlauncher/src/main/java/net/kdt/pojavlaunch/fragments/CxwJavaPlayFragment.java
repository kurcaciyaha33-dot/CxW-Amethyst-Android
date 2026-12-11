package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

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
 * Desktop Java Play tab: hero with promo card (first run only), play bar,
 * platform info strip, and Java news previews.
 */
public class CxwJavaPlayFragment extends Fragment {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private mcVersionSpinner versionSpinner;
    private View promoCard;

    public CxwJavaPlayFragment() {
        super(R.layout.fragment_cxw_java_play);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        versionSpinner = view.findViewById(R.id.mc_version_spinner);
        promoCard = view.findViewById(R.id.cxw_promo_card);
        Button promoNew = view.findViewById(R.id.cxw_promo_new);
        if (promoNew != null) {
            promoNew.setOnClickListener(v -> CxwPlayBar.openInstallations(this));
        }
        CxwPlayBar.bind(this, view);
        loadNewsPreview(view.findViewById(R.id.cxw_java_news_rows));
        refreshPromo();
    }

    private void refreshPromo() {
        if (promoCard != null) {
            promoCard.setVisibility(CxwPlayBar.hasRealProfiles() ? View.GONE : View.VISIBLE);
        }
    }

    private void loadNewsPreview(LinearLayout rows) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                JSONArray entries = CxwNewsCards.fetchEntries("news.json");
                List<JSONObject> picked = new ArrayList<>();
                for (int i = 0; i < entries.length() && picked.size() < 4; i++) {
                    JSONObject entry = entries.optJSONObject(i);
                    if (entry != null && CxwNewsCards.matchesEdition(entry, "java")) picked.add(entry);
                }
                MAIN.post(() -> {
                    if (rows == null || getContext() == null) return;
                    for (JSONObject entry : picked) {
                        rows.addView(CxwNewsCards.buildCard(requireContext(), entry, MAIN));
                    }
                });
            } catch (Exception ignored) {
                // News preview is decorative; failures stay silent.
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (versionSpinner != null) versionSpinner.reloadProfiles();
        if (getView() != null) CxwPlayBar.refreshPlayBar(getView());
        refreshPromo();
    }
}
