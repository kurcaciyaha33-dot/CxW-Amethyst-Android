package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;

import java.util.ArrayList;
import java.util.List;

/** Settings shell mirroring desktop SettingsPage tabs: General · Updates · Accounts · About. */
public class CxwSettingsFragment extends Fragment {
    public static final String TAG = "CXW_SETTINGS";

    private interface Factory {
        Fragment create();
    }

    private static class Tab {
        final String key;
        final int titleRes;
        final Factory factory;

        Tab(String key, int titleRes, Factory factory) {
            this.key = key;
            this.titleRes = titleRes;
            this.factory = factory;
        }
    }

    private final List<Button> tabButtons = new ArrayList<>();
    private int selectedIndex = -1;

    public CxwSettingsFragment() {
        super(R.layout.fragment_cxw_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LinearLayout tabsLayout = view.findViewById(R.id.cxw_settings_tabs);
        List<Tab> tabs = new ArrayList<>();
        tabs.add(new Tab("general", R.string.cxw_settings_general, CxwGeneralSettingsFragment::new));
        tabs.add(new Tab("updates", R.string.cxw_settings_updates, CxwUpdateFragment::new));
        tabs.add(new Tab("accounts", R.string.cxw_settings_accounts, CxwAccountsFragment::new));
        tabs.add(new Tab("about", R.string.app_name, CxwAboutFragment::new));

        tabButtons.clear();
        tabsLayout.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int index = i;
            Button tab = new Button(requireContext(), null, R.style.CxwEditionTab);
            tab.setText(tabs.get(i).titleRes);
            tab.setOnClickListener(v -> selectTab(tabs, index));
            tabsLayout.addView(tab);
            tabButtons.add(tab);
        }
        selectTab(tabs, 0);
    }

    private void selectTab(List<Tab> tabs, int index) {
        selectedIndex = index;
        for (int i = 0; i < tabButtons.size(); i++) {
            Button button = tabButtons.get(i);
            boolean selected = i == index;
            button.setSelected(selected);
            button.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            button.setTextColor(getResources().getColor(selected ? R.color.cxw_text : R.color.cxw_subtle));
        }
        Tab tab = tabs.get(index);
        getChildFragmentManager().beginTransaction()
                .replace(R.id.cxw_settings_content, tab.factory.create(), tab.key)
                .commit();
    }
}
