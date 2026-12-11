package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.NewJREUtil;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * First-run Java setup (desktop JavaSetupDialog equivalent): shows which
 * runtimes are installed and downloads missing ones via the existing
 * MultiRT external-runtime mechanism (progress is shown by ProgressLayout).
 */
public class CxwJavaSetupFragment extends Fragment {
    public static final String TAG = "CXW_JAVA_SETUP";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int[] MAJORS = {8, 17, 21, 25};

    private LinearLayout rowsLayout;
    private TextView statusView;

    public CxwJavaSetupFragment() {
        super(R.layout.fragment_cxw_setup);
    }

    public static boolean needsSetup() {
        try {
            if (LauncherPreferences.DEFAULT_PREF != null
                    && LauncherPreferences.DEFAULT_PREF.getBoolean("cxw_java_setup_done", false)) {
                return false;
            }
            Set<Integer> installed = installedMajors();
            return !installed.contains(8) && !installed.contains(17) && !installed.contains(21);
        } catch (Exception e) {
            return false;
        }
    }

    private static Set<Integer> installedMajors() {
        Set<Integer> majors = new HashSet<>();
        List<Runtime> runtimes = MultiRTUtils.getInstalledRuntimes();
        if (runtimes != null) {
            for (Runtime runtime : runtimes) majors.add(runtime.javaVersion);
        }
        return majors;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        rowsLayout = view.findViewById(R.id.cxw_setup_rows);
        statusView = view.findViewById(R.id.cxw_setup_status);
        Button skip = view.findViewById(R.id.cxw_setup_skip);
        skip.setOnClickListener(v -> finish());
        rebuildRows();
    }

    private void finish() {
        if (LauncherPreferences.DEFAULT_PREF != null) {
            LauncherPreferences.DEFAULT_PREF.edit().putBoolean("cxw_java_setup_done", true).apply();
        }
        Tools.backToMainMenu(requireActivity());
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void rebuildRows() {
        Set<Integer> installed = installedMajors();
        rowsLayout.removeAllViews();
        for (int major : MAJORS) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));

            TextView label = new TextView(requireContext());
            label.setText("Java " + major);
            label.setTextColor(getResources().getColor(R.color.cxw_text));
            label.setTextSize(15);
            label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);

            TextView status = new TextView(requireContext());
            boolean isInstalled = installed.contains(major);
            status.setText(isInstalled ? R.string.cxw_setup_installed : R.string.cxw_setup_missing);
            status.setTextColor(getResources().getColor(R.color.cxw_subtle));
            status.setTextSize(14);
            row.addView(status);

            if (!isInstalled) {
                Button download = new Button(requireContext(), null, R.style.Widget_CxW_Button_Primary);
                download.setText(R.string.cxw_setup_download);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(48));
                params.leftMargin = dp(12);
                download.setLayoutParams(params);
                download.setOnClickListener(v -> downloadMajor(major, download));
                row.addView(download);
            }
            rowsLayout.addView(row);
        }
    }

    private void downloadMajor(int major, Button button) {
        button.setEnabled(false);
        statusView.setText(getString(R.string.cxw_setup_downloading, major));
        PojavApplication.sExecutorService.execute(() -> {
            try {
                NewJREUtil.ExternalRuntime target = null;
                for (NewJREUtil.ExternalRuntime runtime : NewJREUtil.ExternalRuntime.values()) {
                    if (runtime.majorVersion == major) target = runtime;
                }
                if (target == null) throw new RuntimeException("Java " + major + " tidak tersedia");
                target.downloadRuntime(requireContext());
                MAIN.post(() -> {
                    statusView.setText(getString(R.string.cxw_setup_done, major));
                    rebuildRows();
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    statusView.setText(getString(R.string.cxw_setup_failed, String.valueOf(e.getMessage())));
                    button.setEnabled(true);
                });
            }
        });
    }
}
