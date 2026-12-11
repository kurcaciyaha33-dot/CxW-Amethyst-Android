package net.kdt.pojavlaunch.prefs.screens;


import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.fragments.CxwAboutFragment;
import net.kdt.pojavlaunch.fragments.CxwLogFragment;
import net.kdt.pojavlaunch.fragments.CxwSyncFragment;
import net.kdt.pojavlaunch.fragments.CxwUpdateFragment;
import net.kdt.pojavlaunch.fragments.SelectAuthFragment;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/**
 * Preference for the main screen, any sub-screen should inherit this class for consistent behavior,
 * overriding only onCreatePreferences
 */
public class LauncherPreferenceFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener {

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.setBackgroundColor(getResources().getColor(R.color.cxw_bg));
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_main);
        setupNotificationRequestPreference();
        addCxwUpdatePreference();
    }

    private void addCxwUpdatePreference() {
        // CxW category first (negative order), mirroring desktop Settings tab order:
        // Accounts · Updates · Sync · Log · About.
        PreferenceCategory category = new PreferenceCategory(requireContext());
        category.setTitle("CxW Launcher");
        category.setOrder(-100);
        getPreferenceScreen().addPreference(category);

        Preference accounts = new Preference(requireContext());
        accounts.setKey("cxw_accounts");
        accounts.setOrder(-99);
        accounts.setTitle(R.string.cxw_settings_accounts);
        accounts.setIcon(android.R.drawable.ic_menu_myplaces);
        category.addPreference(accounts);
        accounts.setOnPreferenceClickListener(preference -> {
            if (getActivity() instanceof LauncherActivity) {
                Tools.swapFragment((LauncherActivity) getActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null);
            }
            return true;
        });

        Preference update = new Preference(requireContext());
        update.setKey("cxw_update_in_app");
        update.setOrder(-98);
        update.setTitle("Update in App");
        update.setSummary("Periksa release GitHub yang cocok dengan ABI Android ini.");
        update.setIcon(R.drawable.ic_menu_install_jar);
        category.addPreference(update);
        update.setOnPreferenceClickListener(preference -> {
            if (getActivity() instanceof LauncherActivity) {
                Tools.swapFragment((LauncherActivity) getActivity(), CxwUpdateFragment.class, "CXW_UPDATE", null);
            }
            return true;
        });

        addSyncPreference(category, "Ekspor Sync", R.string.cxw_sync_export_intro, CxwSyncFragment.MODE_EXPORT, -97);
        addSyncPreference(category, "Impor Sync", R.string.cxw_sync_import_intro, CxwSyncFragment.MODE_IMPORT, -96);

        Preference log = new Preference(requireContext());
        log.setKey("cxw_log");
        log.setOrder(-95);
        log.setTitle(R.string.cxw_settings_log);
        log.setIcon(android.R.drawable.ic_menu_recent_history);
        category.addPreference(log);
        log.setOnPreferenceClickListener(preference -> {
            if (getActivity() instanceof LauncherActivity) {
                Tools.swapFragment((LauncherActivity) getActivity(), CxwLogFragment.class, CxwLogFragment.TAG, null);
            }
            return true;
        });

        Preference about = new Preference(requireContext());
        about.setKey("cxw_about");
        about.setOrder(-94);
        about.setTitle(R.string.app_name);
        about.setSummary(R.string.cxw_about_license_summary);
        about.setIcon(R.drawable.ic_menu_info_details);
        category.addPreference(about);
        about.setOnPreferenceClickListener(preference -> {
            if (getActivity() instanceof LauncherActivity) {
                Tools.swapFragment((LauncherActivity) getActivity(), CxwAboutFragment.class, CxwAboutFragment.TAG, null);
            }
            return true;
        });
    }

    private void addSyncPreference(PreferenceCategory category, String title, int summaryRes, String mode, int order) {
        Preference sync = new Preference(requireContext());
        sync.setKey("cxw_sync_" + mode);
        sync.setOrder(order);
        sync.setTitle(title);
        sync.setSummary(summaryRes);
        sync.setIcon(R.drawable.ic_menu_install_jar);
        category.addPreference(sync);
        sync.setOnPreferenceClickListener(preference -> {
            if (getActivity() instanceof LauncherActivity) {
                Tools.swapFragment((LauncherActivity) getActivity(), CxwSyncFragment.class,
                        CxwSyncFragment.TAG, CxwSyncFragment.argsFor(mode));
            }
            return true;
        });
    }

    private void setupNotificationRequestPreference() {
        Preference mRequestNotificationPermissionPreference = requirePreference("notification_permission_request");
        Preference mMicrophonePermissionPreference = requirePreference("microphone_permission_request");
        Activity activity = getActivity();
        if(activity instanceof LauncherActivity) {
            LauncherActivity launcherActivity = (LauncherActivity)activity;
            mRequestNotificationPermissionPreference.setVisible(!launcherActivity.checkForNotificationPermission());
            mRequestNotificationPermissionPreference.setOnPreferenceClickListener(preference -> {
                launcherActivity.askForNotificationPermission(()->mRequestNotificationPermissionPreference.setVisible(false));
                return true;
            });
            mMicrophonePermissionPreference.setVisible(!launcherActivity.checkForMicrophonePermission());
            mMicrophonePermissionPreference.setOnPreferenceClickListener(preference -> {
                launcherActivity.askForMicrophonePermission(()->mMicrophonePermissionPreference.setVisible(false));
                return true;
            });
        }else{
            mRequestNotificationPermissionPreference.setVisible(false);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if(sharedPreferences != null) sharedPreferences.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onPause() {
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if(sharedPreferences != null) sharedPreferences.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        LauncherPreferences.loadPreferences(getContext());
    }

    protected Preference requirePreference(CharSequence key) {
        Preference preference = findPreference(key);
        if(preference != null) return preference;
        throw new IllegalStateException("Preference "+key+" is null");
    }
    @SuppressWarnings("unchecked")
    protected <T extends Preference> T requirePreference(CharSequence key, Class<T> preferenceClass) {
        Preference preference = requirePreference(key);
        if(preferenceClass.isInstance(preference)) return (T)preference;
        throw new IllegalStateException("Preference "+key+" is not an instance of "+preferenceClass.getSimpleName());
    }
}
