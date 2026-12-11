package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Installations page mirroring desktop InstallationsTab: search, sort,
 * version-type filters, and per-row Play / Edit / Folder / Delete actions.
 */
public class CxwInstallationsFragment extends Fragment {
    public static final String TAG = "CXW_INSTALLATIONS";

    private LinearLayout rowsLayout;
    private TextView emptyView;
    private EditText searchView;
    private Spinner sortSpinner;
    private CheckBox releaseCheck;
    private CheckBox snapshotCheck;
    private CheckBox moddedCheck;
    private final Map<String, String> versionTypes = new HashMap<>();

    public CxwInstallationsFragment() {
        super(R.layout.fragment_cxw_installations);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        rowsLayout = view.findViewById(R.id.cxw_inst_rows);
        emptyView = view.findViewById(R.id.cxw_inst_empty);
        searchView = view.findViewById(R.id.cxw_inst_search);
        sortSpinner = view.findViewById(R.id.cxw_inst_sort);
        releaseCheck = view.findViewById(R.id.cxw_inst_f_release);
        snapshotCheck = view.findViewById(R.id.cxw_inst_f_snapshot);
        moddedCheck = view.findViewById(R.id.cxw_inst_f_modded);

        ArrayAdapter<CharSequence> sortAdapter = ArrayAdapter.createFromResource(
                requireContext(), R.array.cxw_inst_sorts, android.R.layout.simple_spinner_item);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sortSpinner.setAdapter(sortAdapter);

        loadVersionTypes();
        rebuild();

        searchView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { rebuild(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        sortSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) { rebuild(); }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        releaseCheck.setOnCheckedChangeListener((b, checked) -> rebuild());
        snapshotCheck.setOnCheckedChangeListener((b, checked) -> rebuild());
        moddedCheck.setOnCheckedChangeListener((b, checked) -> rebuild());

        view.findViewById(R.id.cxw_inst_new).setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), ProfileTypeSelectFragment.class, ProfileTypeSelectFragment.TAG, null));
        view.findViewById(R.id.cxw_inst_install_mod).setOnClickListener(v -> {
            if (com.kdt.mcgui.ProgressLayout.hasProcesses()) {
                Toast.makeText(requireContext(), R.string.tasks_ongoing, Toast.LENGTH_LONG).show();
            } else {
                Tools.installMod(requireActivity(), false);
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        loadVersionTypes();
        rebuild();
    }

    private void loadVersionTypes() {
        versionTypes.clear();
        Object table = ExtraCore.getValue(ExtraConstants.RELEASE_TABLE);
        if (table instanceof JMinecraftVersionList) {
            JMinecraftVersionList.Version[] versions = ((JMinecraftVersionList) table).versions;
            if (versions != null) {
                for (JMinecraftVersionList.Version version : versions) {
                    if (version != null && version.id != null && version.type != null) {
                        versionTypes.put(version.id, version.type);
                    }
                }
            }
        }
    }

    private static boolean isModded(MinecraftProfile profile) {
        String versionId = profile.lastVersionId == null ? "" : profile.lastVersionId.toLowerCase(Locale.US);
        return versionId.contains("fabric") || versionId.contains("forge")
                || versionId.contains("quilt") || versionId.contains("optifine")
                || versionId.contains("lwjgl") || versionId.contains("bta");
    }

    private static String loaderLabel(MinecraftProfile profile) {
        String v = profile.lastVersionId == null ? "" : profile.lastVersionId.toLowerCase(Locale.US);
        if (v.contains("fabric")) return "Fabric";
        if (v.contains("quilt")) return "Quilt";
        if (v.contains("neoforge")) return "NeoForge";
        if (v.contains("forge")) return "Forge";
        if (v.contains("optifine")) return "OptiFine";
        if (v.contains("lwjgl3ify")) return "LWJGL3ify";
        if (v.contains("bta")) return "BTA";
        return "Vanilla";
    }

    private String typeOf(MinecraftProfile profile) {
        String type = versionTypes.get(profile.lastVersionId);
        if (type != null) return type;
        if (MinecraftProfile.LATEST_RELEASE.equals(profile.lastVersionId)) return "release";
        if (MinecraftProfile.LATEST_SNAPSHOT.equals(profile.lastVersionId)) return "snapshot";
        return "release";
    }

    private void rebuild() {
        if (rowsLayout == null) return;
        LauncherProfiles.load();
        Map<String, MinecraftProfile> profiles = LauncherProfiles.mainProfileJson.profiles;
        String query = searchView == null ? "" : searchView.getText().toString().trim().toLowerCase(Locale.US);
        int sort = sortSpinner == null ? 0 : sortSpinner.getSelectedItemPosition();

        List<Map.Entry<String, MinecraftProfile>> entries = new ArrayList<>(profiles.entrySet());
        entries.removeIf(e -> {
            MinecraftProfile profile = e.getValue();
            String name = profile.name == null ? "" : profile.name;
            if (!query.isEmpty() && !name.toLowerCase(Locale.US).contains(query)) return true;
            String type = typeOf(profile);
            // old_beta/old_alpha count as snapshot-group for filtering.
            boolean snapshotGroup = "snapshot".equals(type) || "old_beta".equals(type) || "old_alpha".equals(type);
            boolean showRelease = releaseCheck != null && releaseCheck.isChecked();
            boolean showSnapshot = snapshotCheck != null && snapshotCheck.isChecked();
            boolean showModded = moddedCheck != null && moddedCheck.isChecked();
            return !((!snapshotGroup && showRelease) || (snapshotGroup && showSnapshot) || (isModded(profile) && showModded));
        });
        entries.sort((a, b) -> {
            MinecraftProfile pa = a.getValue();
            MinecraftProfile pb = b.getValue();
            if (sort == 1) {
                return nullSafe(pb.lastUsed).compareTo(nullSafe(pa.lastUsed));
            } else if (sort == 2) {
                return nullSafe(pb.created).compareTo(nullSafe(pa.created));
            }
            return nullSafe(pa.name).compareToIgnoreCase(nullSafe(pb.name));
        });

        rowsLayout.removeAllViews();
        for (Map.Entry<String, MinecraftProfile> entry : entries) {
            rowsLayout.addView(buildRow(entry.getKey(), entry.getValue()));
        }
        boolean hasAny = !profiles.isEmpty();
        emptyView.setText(hasAny ? R.string.cxw_inst_none_filtered : R.string.cxw_inst_empty);
        emptyView.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private View buildRow(String key, MinecraftProfile profile) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.cxw_card);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(8);
        row.setLayoutParams(rowParams);

        ImageView icon = new ImageView(requireContext());
        icon.setImageResource(R.drawable.ic_cxw_grass);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        row.addView(icon);

        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = dp(12);
        texts.setLayoutParams(textParams);
        TextView nameView = new TextView(requireContext());
        nameView.setText(profile.name);
        nameView.setTextColor(getResources().getColor(R.color.cxw_text));
        nameView.setTextSize(15);
        nameView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        texts.addView(nameView);
        TextView descView = new TextView(requireContext());
        StringBuilder desc = new StringBuilder();
        desc.append(profile.lastVersionId).append(" · ").append(loaderLabel(profile));
        if (profile.lastUsed != null && !profile.lastUsed.isEmpty()) {
            desc.append(" · ").append(getString(R.string.cxw_inst_last_played,
                    profile.lastUsed.length() > 10 ? profile.lastUsed.substring(0, 10) : profile.lastUsed));
        }
        descView.setText(desc.toString());
        descView.setTextColor(getResources().getColor(R.color.cxw_subtle));
        descView.setTextSize(14);
        texts.addView(descView);
        row.addView(texts);

        // Desktop row actions: Play (fixed 92dp pill), then 48dp icon buttons.
        Button play = makeButton(getString(R.string.main_play), R.style.Widget_CxW_Button_Primary,
                v -> playProfile(key));
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(dp(92), dp(44));
        playParams.leftMargin = dp(8);
        play.setLayoutParams(playParams);
        row.addView(play);
        row.addView(makeIconButton(R.drawable.ic_edit_profile, R.string.cxw_inst_edit,
                v -> editProfile(key)));
        row.addView(makeIconButton(R.drawable.ic_folder, R.string.cxw_inst_folder,
                v -> openFolder(profile)));
        row.addView(makeIconButton(R.drawable.ic_menu_delete_forever, R.string.global_delete,
                v -> confirmDelete(key, profile)));
        return row;
    }

    private View makeIconButton(int drawableRes, int descRes, View.OnClickListener listener) {
        android.widget.ImageButton button = new android.widget.ImageButton(requireContext());
        button.setImageResource(drawableRes);
        button.setColorFilter(0xFFE6E6E6);
        button.setBackgroundResource(R.drawable.cxw_btn_secondary);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setContentDescription(getString(descRes));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
        params.leftMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private Button makeButton(String text, int styleRes, View.OnClickListener listener) {
        Button button = new Button(requireContext(), null, styleRes);
        button.setText(text);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(48));
        params.leftMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setCurrentProfile(String key) {
        if (LauncherPreferences.DEFAULT_PREF != null) {
            LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, key).apply();
        }
    }

    private void playProfile(String key) {
        setCurrentProfile(key);
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        Tools.backToMainMenu(requireActivity());
    }

    private void editProfile(String key) {
        setCurrentProfile(key);
        Tools.swapFragment(requireActivity(), ProfileEditorFragment.class, ProfileEditorFragment.TAG, null);
    }

    private void openFolder(MinecraftProfile profile) {
        try {
            Tools.openPath(requireContext(), Tools.getGameDirPath(profile), false);
        } catch (Exception e) {
            Toast.makeText(requireContext(), R.string.global_error, Toast.LENGTH_LONG).show();
        }
    }

    private void confirmDelete(String key, MinecraftProfile profile) {
        new AlertDialog.Builder(requireContext(), R.style.CxwAlertDialog)
                .setTitle(R.string.cxw_inst_delete_title)
                .setMessage(getString(R.string.cxw_inst_delete_body, profile.name))
                .setPositiveButton(R.string.global_delete, (dialog, which) -> {
                    LauncherProfiles.mainProfileJson.profiles.remove(key);
                    LauncherProfiles.write();
                    if (LauncherProfiles.mainProfileJson.profiles.isEmpty()) {
                        LauncherProfiles.load();
                        LauncherProfiles.write();
                    }
                    rebuild();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
