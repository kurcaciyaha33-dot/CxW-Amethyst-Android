package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceControlFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceExperimentalFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceJavaFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceMiscellaneousFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceRendererSettingsFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceVideoFragment;

import java.io.File;
import java.util.Arrays;

/**
 * General tab (desktop Settings > General equivalents for Android):
 * game folder, default RAM, automatic Java selection, runtimes, log —
 * plus rows into the engine preference sub-screens.
 */
public class CxwGeneralSettingsFragment extends Fragment {

    public CxwGeneralSettingsFragment() {
        super(R.layout.fragment_cxw_general);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LinearLayout rows = view.findViewById(R.id.cxw_general_rows);
        rows.removeAllViews();

        addRow(rows, getString(R.string.cxw_general_mcdir), Tools.DIR_GAME_NEW, v -> {
            try {
                Tools.openPath(requireContext(), new File(Tools.DIR_GAME_HOME), false);
            } catch (Exception ignored) {}
        });
        addRamRow(rows);
        addAutoJavaRow(rows);
        addRow(rows, getString(R.string.cxw_setup_title), getString(R.string.cxw_setup_intro), v ->
                Tools.swapFragment(requireActivity(), CxwJavaSetupFragment.class, CxwJavaSetupFragment.TAG, null));
        addRow(rows, getString(R.string.cxw_settings_log), getString(R.string.main_share_logs), v ->
                Tools.swapFragment(requireActivity(), CxwLogFragment.class, CxwLogFragment.TAG, null));

        addSection(rows, getString(R.string.cxw_general_advanced));
        addRow(rows, getString(R.string.preference_video_title), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceVideoFragment.class, "PREF_VIDEO", null));
        addRow(rows, getString(R.string.preference_control_title), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceControlFragment.class, "PREF_CONTROL", null));
        addRow(rows, getString(R.string.preference_java_title), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceJavaFragment.class, "PREF_JAVA", null));
        addRow(rows, getString(R.string.preference_misc_title), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceMiscellaneousFragment.class, "PREF_MISC", null));
        addRow(rows, getString(R.string.preference_experimental_title), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceExperimentalFragment.class, "PREF_EXPERIMENTAL", null));
        addRow(rows, getString(R.string.mcl_setting_title_renderer_settings), null, v ->
                Tools.swapFragment(requireActivity(), LauncherPreferenceRendererSettingsFragment.class, "PREF_RENDERER", null));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView makeText(String text, float sizeSp, int colorRes, boolean bold) {
        TextView view = new TextView(requireContext());
        view.setText(text);
        view.setTextSize(sizeSp);
        view.setTextColor(getResources().getColor(colorRes));
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private LinearLayout cardRow() {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.cxw_card);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        row.setLayoutParams(params);
        row.setMinimumHeight(dp(56));
        return row;
    }

    private void addRow(LinearLayout parent, String title, String summary, View.OnClickListener listener) {
        LinearLayout row = cardRow();
        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(makeText(title, 15, R.color.cxw_text, true));
        if (summary != null && !summary.isEmpty()) {
            TextView summaryView = makeText(summary, 14, R.color.cxw_subtle, false);
            summaryView.setMaxLines(2);
            summaryView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(summaryView);
        }
        row.addView(texts);
        row.setOnClickListener(listener);
        parent.addView(row);
    }

    private void addSection(LinearLayout parent, String title) {
        TextView label = makeText(title, 12, R.color.cxw_subtle, true);
        label.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        params.bottomMargin = dp(8);
        label.setLayoutParams(params);
        parent.addView(label);
    }

    private void addRamRow(LinearLayout parent) {
        LinearLayout row = cardRow();
        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(makeText(getString(R.string.cxw_general_ram), 15, R.color.cxw_text, true));
        row.addView(texts);

        Spinner spinner = new Spinner(requireContext(), null, R.style.Widget_CxW_Spinner);
        Integer[] valuesMb = {2048, 3072, 4096, 6144, 8192, 12288, 16384};
        String[] labels = new String[valuesMb.length];
        for (int i = 0; i < valuesMb.length; i++) {
            labels[i] = (valuesMb[i] / 1024) + " GB";
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, Arrays.asList(labels));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int current = LauncherPreferences.DEFAULT_PREF != null
                ? LauncherPreferences.DEFAULT_PREF.getInt("allocation", 4096) : 4096;
        int selected = 2;
        for (int i = 0; i < valuesMb.length; i++) {
            if (Math.abs(valuesMb[i] - current) < Math.abs(valuesMb[selected] - current)) selected = i;
        }
        spinner.setSelection(selected);
        spinner.setLayoutParams(new LinearLayout.LayoutParams(dp(140), dp(48)));
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parentView, View v, int position, long id) {
                if (LauncherPreferences.DEFAULT_PREF != null) {
                    LauncherPreferences.DEFAULT_PREF.edit()
                            .putInt("allocation", valuesMb[position]).apply();
                    LauncherPreferences.loadPreferences(requireContext());
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) {}
        });
        row.addView(spinner);
        parent.addView(row);
    }

    private void addAutoJavaRow(LinearLayout parent) {
        LinearLayout row = cardRow();
        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(makeText(getString(R.string.cxw_general_autojava), 15, R.color.cxw_text, true));
        row.addView(texts);

        CheckBox check = new CheckBox(requireContext(), null, R.style.Widget_CxW_CheckBox);
        boolean auto = LauncherPreferences.DEFAULT_PREF == null
                || !LauncherPreferences.DEFAULT_PREF.getBoolean("disable_autojre_select", false);
        check.setChecked(auto);
        check.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        check.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (LauncherPreferences.DEFAULT_PREF != null) {
                LauncherPreferences.DEFAULT_PREF.edit()
                        .putBoolean("disable_autojre_select", !isChecked).apply();
                LauncherPreferences.loadPreferences(requireContext());
            }
        });
        row.addView(check);
        parent.addView(row);
    }
}
