package net.kdt.pojavlaunch.utils;

import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fragments.CxwEditionFragment;
import net.kdt.pojavlaunch.fragments.CxwInstallationsFragment;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

/**
 * Shared desktop #playBar wiring (instance icon + selector, overflow menu,
 * New Installation fallback, Play) used by the Home and Java play pages.
 */
public class CxwPlayBar {

    public static boolean hasRealProfiles() {
        try {
            LauncherProfiles.load();
            java.util.Map<String, MinecraftProfile> profiles = LauncherProfiles.mainProfileJson.profiles;
            if (profiles == null || profiles.size() > 1) return true;
            for (MinecraftProfile profile : profiles.values()) {
                if (profile.name != null && !"Default".equals(profile.name)) return true;
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    public static void refreshPlayBar(View root) {
        if (root == null) return;
        boolean hasReal = hasRealProfiles();
        View icon = root.findViewById(R.id.playbar_icon);
        View spinner = root.findViewById(R.id.mc_version_spinner);
        View more = root.findViewById(R.id.playbar_more);
        Button newButton = root.findViewById(R.id.playbar_new);
        int barVisibility = hasReal ? View.VISIBLE : View.GONE;
        if (icon != null) icon.setVisibility(barVisibility);
        if (spinner != null) spinner.setVisibility(barVisibility);
        if (more != null) more.setVisibility(barVisibility);
        if (newButton != null) newButton.setVisibility(hasReal ? View.GONE : View.VISIBLE);
        if (spinner instanceof mcVersionSpinner) {
            ((mcVersionSpinner) spinner).reloadProfiles();
        }
    }

    public static void bind(Fragment fragment, View root) {
        mcVersionSpinner spinner = root.findViewById(R.id.mc_version_spinner);
        Button play = root.findViewById(R.id.play_button);
        ImageButton more = root.findViewById(R.id.playbar_more);
        Button newButton = root.findViewById(R.id.playbar_new);
        ImageView icon = root.findViewById(R.id.playbar_icon);
        if (icon != null) icon.setImageResource(R.drawable.ic_cxw_grass);

        if (spinner != null) {
            spinner.setOnProfileSelectedListener(() -> refreshPlayBar(root));
        }
        if (play != null) {
            play.setOnClickListener(v -> {
                if (Tools.hasMods("sodium")
                        && !(LauncherPreferences.DEFAULT_PREF.getBoolean("sodium_override", false))) {
                    new AlertDialog.Builder(fragment.requireContext(), R.style.CxwAlertDialog)
                            .setTitle(R.string.sodium_warning_title)
                            .setMessage(R.string.sodium_warning_message)
                            .setNeutralButton(R.string.delete_sodium, (d, w) -> {
                                Tools.deleteSodiumMods();
                                ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
                            })
                            .create()
                            .show();
                } else {
                    ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
                }
            });
        }
        if (more != null) {
            more.setOnClickListener(v -> showMoreMenu(fragment, root, more));
        }
        if (newButton != null) {
            newButton.setOnClickListener(v -> openInstallations(fragment));
        }
        refreshPlayBar(root);
    }

    public static void openInstallations(Fragment fragment) {
        Fragment parent = fragment.getParentFragment();
        if (parent instanceof CxwEditionFragment) {
            ((CxwEditionFragment) parent).selectTabByKey("installations");
        } else {
            Tools.swapFragment(fragment.requireActivity(), CxwInstallationsFragment.class,
                    CxwInstallationsFragment.TAG, null);
        }
    }

    private static void showMoreMenu(Fragment fragment, View root, View anchor) {
        PopupMenu popup = new PopupMenu(fragment.requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, R.string.cxw_inst_edit);
        popup.getMenu().add(0, 2, 0, R.string.cxw_inst_folder);
        popup.getMenu().add(0, 3, 0, R.string.global_delete);
        popup.setOnMenuItemClickListener(item -> {
            mcVersionSpinner spinner = root.findViewById(R.id.mc_version_spinner);
            if (item.getItemId() == 1) {
                if (spinner != null) spinner.openProfileEditor(fragment.requireActivity());
            } else if (item.getItemId() == 2) {
                try {
                    MinecraftProfile profile = LauncherProfiles.getCurrentProfile();
                    Tools.openPath(fragment.requireContext(), Tools.getGameDirPath(profile), false);
                } catch (Exception e) {
                    Toast.makeText(fragment.requireContext(), R.string.global_error, Toast.LENGTH_LONG).show();
                }
            } else if (item.getItemId() == 3) {
                confirmDeleteCurrent(fragment, root);
            }
            return true;
        });
        popup.show();
    }

    private static void confirmDeleteCurrent(Fragment fragment, View root) {
        MinecraftProfile profile;
        String key;
        try {
            key = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
            profile = LauncherProfiles.mainProfileJson.profiles.get(key);
        } catch (Exception e) {
            return;
        }
        if (profile == null) return;
        new AlertDialog.Builder(fragment.requireContext(), R.style.CxwAlertDialog)
                .setTitle(R.string.cxw_inst_delete_title)
                .setMessage(fragment.getString(R.string.cxw_inst_delete_body, profile.name))
                .setPositiveButton(R.string.global_delete, (dialog, which) -> {
                    LauncherProfiles.mainProfileJson.profiles.remove(key);
                    LauncherProfiles.write();
                    if (LauncherProfiles.mainProfileJson.profiles.isEmpty()) {
                        LauncherProfiles.load();
                        LauncherProfiles.write();
                    }
                    refreshPlayBar(root);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Play immediately (used after arguments where a thread hop is needed). */
    public static void launchGame() {
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
    }
}
