package net.kdt.pojavlaunch.fragments;

import static net.kdt.pojavlaunch.Tools.hasMods;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    public void openVersionSelector() {
        if (mVersionSpinner != null) mVersionSpinner.performClick();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ImageButton mEditProfileButton = view.findViewById(R.id.edit_profile_button);
        Button mPlayButton = view.findViewById(R.id.play_button);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);
        ScrollView homeScroll = view.findViewById(R.id.cxw_home_scroll);

        // Desktop Java Edition tabs (Play · Installations · Realms · Skins · Patch Notes · Mods).
        // Former menu buttons moved to their desktop homes: Install JAR -> Installations
        // page, Share logs/Open directory -> Log/Installations pages, Custom controls ->
        // Settings > Control, Wiki/Discord -> About/What's New links.
        Button tabPlay = view.findViewById(R.id.tab_play);
        if (tabPlay != null) tabPlay.setOnClickListener(v -> {
            if (homeScroll != null) homeScroll.fullScroll(View.FOCUS_UP);
        });
        Button tabInstallations = view.findViewById(R.id.tab_installations);
        if (tabInstallations != null) tabInstallations.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwInstallationsFragment.class, CxwInstallationsFragment.TAG, null));
        Button tabMods = view.findViewById(R.id.tab_mods);
        if (tabMods != null) tabMods.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwModsFragment.class, "CXW_MODS", null));
        Button tabRealms = view.findViewById(R.id.tab_realms);
        if (tabRealms != null) tabRealms.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwInfoFragment.class, CxwInfoFragment.TAG,
                CxwInfoFragment.newInstance(R.string.cxw_page_realms_title, R.string.cxw_page_realms_body,
                        R.string.cxw_page_realms_btn, "https://www.minecraft.net/en-us/realms").getArguments()));
        Button tabSkins = view.findViewById(R.id.tab_skins);
        if (tabSkins != null) tabSkins.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwSkinsFragment.class, CxwSkinsFragment.TAG, null));
        Button tabPatch = view.findViewById(R.id.tab_patch);
        if (tabPatch != null) tabPatch.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwNewsFragment.class, CxwNewsFragment.TAG,
                CxwNewsFragment.newInstance("javaPatchNotes.json", R.string.cxw_patch_title).getArguments()));
        Button promoNew = view.findViewById(R.id.cxw_promo_new);
        if (promoNew != null) promoNew.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), CxwInstallationsFragment.class, CxwInstallationsFragment.TAG, null));

        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));

        mPlayButton.setOnClickListener(v -> {
            if (hasMods("sodium") && !(LauncherPreferences.DEFAULT_PREF.getBoolean("sodium_override", false))) {
                AlertDialog sodiumWarningDialog = new AlertDialog.Builder(requireContext(), R.style.CxwAlertDialog)
                        .setTitle(R.string.sodium_warning_title)
                        .setMessage(R.string.sodium_warning_message)
                        .setNeutralButton(R.string.delete_sodium, (d, w) -> {
                            Tools.deleteSodiumMods();
                            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
                        })
                        .create();
                sodiumWarningDialog.show();
            } else ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        mVersionSpinner.reloadProfiles();
        // Like desktop: the "Your next world awaits" hero promo disappears
        // automatically once at least one installation/profile exists.
        View promo = getView() != null ? getView().findViewById(R.id.cxw_promo_card) : null;
        if (promo != null) {
            LauncherProfiles.load();
            boolean hasProfiles = LauncherProfiles.mainProfileJson != null
                    && LauncherProfiles.mainProfileJson.profiles != null
                    && !LauncherProfiles.mainProfileJson.profiles.isEmpty();
            promo.setVisibility(hasProfiles ? View.GONE : View.VISIBLE);
        }
    }
}
