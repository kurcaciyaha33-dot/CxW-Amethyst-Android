package net.kdt.pojavlaunch.profiles;

import static net.kdt.pojavlaunch.extra.ExtraCore.getValue;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ExpandableListView;

import androidx.appcompat.app.AlertDialog;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

public class VersionSelectorDialog {

    public static void open(Context context, boolean hideCustomVersions, VersionSelectorListener listener) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        View dialogView = LayoutInflater.from(context)
                .inflate(R.layout.dialog_expendable_list_view, null);
        ExpandableListView expandableListView = dialogView.findViewById(R.id.expendable_list_view);
        JMinecraftVersionList jMinecraftVersionList = (JMinecraftVersionList) getValue(ExtraConstants.RELEASE_TABLE);
        JMinecraftVersionList.Version[] versionArray;
        if (jMinecraftVersionList == null || jMinecraftVersionList.versions == null) versionArray = new JMinecraftVersionList.Version[0];
        else versionArray = jMinecraftVersionList.versions;

        SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
        boolean showSnapshots = prefs != null && prefs.getBoolean("cxw_show_snapshot_versions", false);
        boolean showBeta = prefs != null && prefs.getBoolean("cxw_show_beta_versions", false);
        boolean showAlpha = prefs != null && prefs.getBoolean("cxw_show_alpha_versions", false);

        VersionListAdapter adapter = new VersionListAdapter(
                versionArray, hideCustomVersions, context, showSnapshots, showBeta, showAlpha);
        expandableListView.setAdapter(adapter);
        builder.setView(dialogView);
        AlertDialog dialog = builder.show();
        expandableListView.expandGroup(adapter.getReleaseGroupPosition());

        // Search box filters version ids; toggles persist in shared preferences
        // (same keys the desktop launcher uses, so Sync carries them over).
        EditText search = dialogView.findViewById(R.id.cxw_version_search);
        if (search != null) {
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    adapter.setFilter(s.toString());
                    expandableListView.expandGroup(adapter.getReleaseGroupPosition());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        bindToggle(dialogView, R.id.cxw_toggle_snapshots, "cxw_show_snapshot_versions", showSnapshots, adapter, expandableListView);
        bindToggle(dialogView, R.id.cxw_toggle_beta, "cxw_show_beta_versions", showBeta, adapter, expandableListView);
        bindToggle(dialogView, R.id.cxw_toggle_alpha, "cxw_show_alpha_versions", showAlpha, adapter, expandableListView);

        expandableListView.setOnChildClickListener((parent, v1, groupPosition, childPosition, id) -> {
            String version = adapter.getChild(groupPosition, childPosition);
            listener.onVersionSelected(version, adapter.isSnapshotSelected(groupPosition));
            dialog.dismiss();
            return true;
        });
    }

    private static void bindToggle(View root, int checkId, String prefKey, boolean initial,
                                   VersionListAdapter adapter, ExpandableListView listView) {
        CheckBox check = root.findViewById(checkId);
        if (check == null) return;
        check.setChecked(initial);
        check.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
            if (prefs != null) prefs.edit().putBoolean(prefKey, isChecked).apply();
            adapter.setShowTypes(
                    isCheckedState(root, R.id.cxw_toggle_snapshots),
                    isCheckedState(root, R.id.cxw_toggle_beta),
                    isCheckedState(root, R.id.cxw_toggle_alpha));
            listView.expandGroup(adapter.getReleaseGroupPosition());
        });
    }

    private static boolean isCheckedState(View root, int checkId) {
        CheckBox check = root.findViewById(checkId);
        return check != null && check.isChecked();
    }
}
