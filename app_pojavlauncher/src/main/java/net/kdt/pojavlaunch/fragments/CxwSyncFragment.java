package net.kdt.pojavlaunch.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.CxwSync;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Ekspor/Impor Sync (format cxw-sync, sama dengan desktop). Mode via argumen "mode". */
public class CxwSyncFragment extends Fragment {
    public static final String TAG = "CXW_SYNC";
    public static final String ARG_MODE = "mode";
    public static final String MODE_EXPORT = "export";
    public static final String MODE_IMPORT = "import";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancel = new AtomicBoolean(false);

    private LinearLayout rowsLayout;
    private TextView statusView;
    private ProgressBar progressBar;
    private Button actionButton;
    private Button cancelButton;

    private final Map<String, CheckBox> exportChecks = new LinkedHashMap<>();
    private CheckBox savesCheck;
    private CheckBox configCheck;
    private File pendingImportFile;
    private CxwSync.Preview preview;
    private final Map<String, Spinner> conflictSpinners = new HashMap<>();

    private ActivityResultLauncher<Intent> createDocumentLauncher;
    private ActivityResultLauncher<String> openDocumentLauncher;

    public CxwSyncFragment() {
        super(R.layout.fragment_cxw_sync);
    }

    public static Bundle argsFor(String mode) {
        Bundle bundle = new Bundle();
        bundle.putString(ARG_MODE, mode);
        return bundle;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        cancel.set(false);
        rowsLayout = view.findViewById(R.id.cxw_sync_rows);
        statusView = view.findViewById(R.id.cxw_sync_status);
        progressBar = view.findViewById(R.id.cxw_sync_progress);
        actionButton = view.findViewById(R.id.cxw_sync_action);
        cancelButton = view.findViewById(R.id.cxw_sync_cancel);
        cancelButton.setOnClickListener(v -> cancel.set(true));

        boolean exportMode = MODE_EXPORT.equals(getArguments() != null ? getArguments().getString(ARG_MODE) : MODE_EXPORT);
        actionButton.setText(exportMode ? R.string.cxw_sync_export_action : R.string.cxw_sync_import_action);

        createDocumentLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null
                            && result.getData().getData() != null) {
                        runExport(result.getData().getData());
                    } else {
                        setStatus(getString(R.string.cxw_sync_export_cancelled));
                        setBusy(false);
                    }
                });
        openDocumentLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) runInspect(uri);
                    else setStatus(getString(R.string.cxw_sync_import_no_file));
                });

        if (exportMode) buildExportRows();
        else buildImportIntro();

        actionButton.setOnClickListener(v -> {
            if (exportMode) startExportFlow();
            else if (preview != null) startImportFlow();
            else openDocumentLauncher.launch("application/zip");
        });
    }

    // ------------------------------------------------------------------ export
    private void buildExportRows() {
        LauncherProfiles.load();
        TextView title = new TextView(requireContext());
        title.setText(R.string.cxw_sync_export_intro);
        title.setTextColor(getResources().getColor(R.color.secondary_text));
        title.setTextSize(13);
        rowsLayout.addView(title);

        Map<String, MinecraftProfile> profiles = LauncherProfiles.mainProfileJson.profiles;
        if (profiles.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.cxw_sync_no_profiles);
            empty.setTextColor(getResources().getColor(R.color.secondary_text));
            rowsLayout.addView(empty);
            actionButton.setEnabled(false);
            return;
        }
        for (Map.Entry<String, MinecraftProfile> entry : profiles.entrySet()) {
            CheckBox check = new CheckBox(requireContext());
            check.setText(entry.getValue().name + "  ·  " + entry.getValue().lastVersionId);
            check.setTextColor(getResources().getColor(R.color.primary_text));
            check.setChecked(true);
            rowsLayout.addView(check);
            exportChecks.put(entry.getKey(), check);
        }
        savesCheck = new CheckBox(requireContext());
        savesCheck.setText(R.string.cxw_sync_include_saves);
        savesCheck.setTextColor(getResources().getColor(R.color.primary_text));
        rowsLayout.addView(savesCheck);
        configCheck = new CheckBox(requireContext());
        configCheck.setText(R.string.cxw_sync_include_config);
        configCheck.setTextColor(getResources().getColor(R.color.primary_text));
        rowsLayout.addView(configCheck);
    }

    private void startExportFlow() {
        List<String> selected = new ArrayList<>();
        for (Map.Entry<String, CheckBox> entry : exportChecks.entrySet()) {
            if (entry.getValue().isChecked()) selected.add(entry.getKey());
        }
        if (selected.isEmpty()) {
            setStatus(getString(R.string.cxw_sync_select_one));
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "CxW-Sync.zip");
        setBusy(true);
        createDocumentLauncher.launch(intent);
    }

    private void runExport(Uri target) {
        List<String> selected = new ArrayList<>();
        for (Map.Entry<String, CheckBox> entry : exportChecks.entrySet()) {
            if (entry.getValue().isChecked()) selected.add(entry.getKey());
        }
        boolean saves = savesCheck != null && savesCheck.isChecked();
        boolean config = configCheck != null && configCheck.isChecked();
        PojavApplication.sExecutorService.execute(() -> {
            try (OutputStream out = requireContext().getContentResolver().openOutputStream(target)) {
                if (out == null) throw new IOException("Cannot open output stream");
                CxwSync.exportSync(requireContext(), out, selected, saves, config, this::onSyncProgress, cancel);
                postStatus(getString(R.string.cxw_sync_export_done));
            } catch (Exception e) {
                postStatus(getString(R.string.cxw_sync_failed, e.getMessage()));
            }
            MAIN.post(() -> setBusy(false));
        });
    }

    // ------------------------------------------------------------------ import
    private void buildImportIntro() {
        TextView intro = new TextView(requireContext());
        intro.setText(R.string.cxw_sync_import_intro);
        intro.setTextColor(getResources().getColor(R.color.secondary_text));
        intro.setTextSize(13);
        rowsLayout.addView(intro);
    }

    private void runInspect(Uri uri) {
        setBusy(true);
        setStatus(getString(R.string.cxw_sync_validating));
        PojavApplication.sExecutorService.execute(() -> {
            try {
                File copy = new File(Tools.DIR_CACHE, "cxw-import.zip");
                try (InputStream in = requireContext().getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(copy)) {
                    if (in == null) throw new IOException("Cannot open input stream");
                    byte[] buffer = new byte[65536];
                    int read;
                    long written = 0;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        written += read;
                        if (written > 8L * 1024 * 1024 * 1024) {
                            throw new CxwSync.SyncException("Paket terlalu besar.");
                        }
                    }
                }
                CxwSync.Preview loaded = CxwSync.inspect(copy);
                MAIN.post(() -> {
                    pendingImportFile = copy;
                    showPreview(loaded);
                    setBusy(false);
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    setStatus(getString(R.string.cxw_sync_failed, e.getMessage()));
                    setBusy(false);
                });
            }
        });
    }

    private void showPreview(CxwSync.Preview loaded) {
        preview = loaded;
        rowsLayout.removeAllViews();
        conflictSpinners.clear();

        TextView summary = new TextView(requireContext());
        summary.setText(getString(R.string.cxw_sync_preview_summary,
                loaded.manifest.optString("launcherVersion", "?"),
                loaded.manifest.optString("platform", "?"),
                loaded.entryCount,
                loaded.totalBytes / (1024 * 1024)));
        summary.setTextColor(getResources().getColor(R.color.secondary_text));
        summary.setTextSize(13);
        rowsLayout.addView(summary);

        LauncherProfiles.load();
        Map<String, String> existingNames = new HashMap<>();
        for (MinecraftProfile p : LauncherProfiles.mainProfileJson.profiles.values()) {
            if (p.name != null) existingNames.put(p.name.toLowerCase(Locale.US), p.name);
        }
        for (CxwSync.InstancePreview instance : loaded.instances) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = new TextView(requireContext());
            String counts = "";
            for (String kind : new String[]{"mods", "resourcepacks", "shaderpacks", "datapacks"}) {
                JSONArrayHolder len = new JSONArrayHolder(instance.data.optJSONArray(kind));
                if (len.length > 0) counts += " · " + len.length + " " + kind;
            }
            label.setText(instance.name + " — MC " + instance.data.optString("mcVersion")
                    + " · " + instance.data.optString("loader") + counts);
            label.setTextColor(getResources().getColor(R.color.primary_text));
            label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            if (existingNames.containsKey(instance.name.toLowerCase(Locale.US))) {
                Spinner spinner = new Spinner(requireContext());
                ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(requireContext(),
                        R.array.cxw_sync_conflicts, android.R.layout.simple_spinner_item);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner.setAdapter(adapter);
                row.addView(spinner);
                conflictSpinners.put(instance.name, spinner);
            }
            rowsLayout.addView(row);
        }

        TextView accounts = new TextView(requireContext());
        StringBuilder accText = new StringBuilder();
        for (String[] acc : loaded.accounts) {
            accText.append("• ").append(acc[0]).append(" (").append(acc[1]).append(")\n");
        }
        accounts.setText(accText.length() == 0 ? getString(R.string.cxw_sync_no_accounts)
                : getString(R.string.cxw_sync_accounts_note, accText.toString()));
        accounts.setTextColor(getResources().getColor(R.color.secondary_text));
        accounts.setTextSize(12);
        rowsLayout.addView(accounts);

        actionButton.setText(R.string.cxw_sync_import_action);
        actionButton.setEnabled(true);
        setStatus(getString(R.string.cxw_sync_preview_ready));
    }

    private static class JSONArrayHolder {
        final int length;
        JSONArrayHolder(org.json.JSONArray array) {
            length = array == null ? 0 : array.length();
        }
    }

    private void startImportFlow() {
        Map<String, String> choices = new HashMap<>();
        String[] actions = {"rename", "overwrite", "skip"};
        for (Map.Entry<String, Spinner> entry : conflictSpinners.entrySet()) {
            int pos = Math.max(0, entry.getValue().getSelectedItemPosition());
            choices.put(entry.getKey(), actions[Math.min(pos, actions.length - 1)]);
        }
        File zip = pendingImportFile;
        setBusy(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                CxwSync.ImportResult result = CxwSync.importSync(
                        requireContext(), zip, choices, this::onSyncProgress, cancel);
                MAIN.post(() -> {
                    setBusy(false);
                    StringBuilder summary = new StringBuilder();
                    summary.append(getString(R.string.cxw_sync_import_result,
                            result.imported.isEmpty() ? "-" : String.join(", ", result.imported)));
                    if (!result.skipped.isEmpty()) {
                        summary.append("\n").append(getString(R.string.cxw_sync_skipped,
                                String.join(", ", result.skipped)));
                    }
                    if (!result.reloginAccounts.isEmpty()) {
                        summary.append("\n").append(getString(R.string.cxw_sync_relogin,
                                String.join(", ", result.reloginAccounts)));
                    }
                    if (!result.warnings.isEmpty()) {
                        for (String warning : result.warnings) summary.append("\n• ").append(warning);
                    }
                    setStatus(summary.toString());
                    new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.cxw_sync_import_done_title)
                            .setMessage(summary.toString())
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    setStatus(getString(R.string.cxw_sync_failed, e.getMessage()));
                    setBusy(false);
                });
            }
        });
    }

    // ------------------------------------------------------------------ shared
    private void onSyncProgress(int done, int total, String text) {
        MAIN.post(() -> {
            if (total > 0) {
                progressBar.setIndeterminate(false);
                progressBar.setMax(total);
                progressBar.setProgress(done);
            } else {
                progressBar.setIndeterminate(true);
            }
            if (text != null && !text.isEmpty()) statusView.setText(text);
        });
    }

    private void postStatus(String text) {
        MAIN.post(() -> setStatus(text));
    }

    private void setStatus(String text) {
        if (statusView != null) statusView.setText(text);
    }

    private void setBusy(boolean busy) {
        if (actionButton != null) actionButton.setEnabled(!busy);
        if (cancelButton != null) cancelButton.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (progressBar != null) progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        cancel.set(true);
        super.onDestroyView();
    }
}
