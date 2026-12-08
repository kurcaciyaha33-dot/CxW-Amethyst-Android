package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Modrinth browser for all five Minecraft content types. */
public class CxwModsFragment extends Fragment {
    private static final String API = "https://api.modrinth.com/v2";
    private static final String UA = "CxWLauncher/" + BuildConfig.VERSION_NAME + " (https://github.com/kurcaciyaha33-dot/CxW-Launcher)";
    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String[] TYPES = {"mod", "modpack", "resourcepack", "datapack", "shader"};
    private static final String[][] MOD_CATEGORIES = {
            {"Adventure", "adventure"}, {"Cursed", "cursed"}, {"Decoration", "decoration"},
            {"Economy", "economy"}, {"Equipment", "equipment"}, {"Food", "food"},
            {"Game Mechanics", "game-mechanics"}, {"Library", "library"}, {"Magic", "magic"},
            {"Management", "management"}, {"Minigame", "minigame"}, {"Mobs", "mobs"},
            {"Optimization", "optimization"}, {"Social", "social"}, {"Storage", "storage"},
            {"Technology", "technology"}, {"Transportation", "transportation"},
            {"Utility", "utility"}, {"Worldgen", "worldgen"}
    };
    private static final String[] TYPE_LABELS = {"Mods", "Modpacks", "Resource Packs", "Data Packs", "Shaders"};

    private final Set<String> downloading = Collections.synchronizedSet(new HashSet<>());
    private String projectType = "mod";
    private int requestId = 0;
    private String minecraftVersion = "";
    private String loader = "";
    private EditText query;
    private Spinner category;
    private TextView versionLabel;
    private TextView status;
    private ProgressBar progress;
    private RecyclerView results;
    private ProjectAdapter adapter;
    private List<String> categoryLabels = new ArrayList<>();
    private List<String> categorySlugs = new ArrayList<>();
    private boolean settingCategories;

    public CxwModsFragment() {
        super(R.layout.fragment_cxw_mods);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        query = view.findViewById(R.id.cxw_mods_query);
        category = view.findViewById(R.id.cxw_mods_category);
        versionLabel = view.findViewById(R.id.cxw_mods_version);
        status = view.findViewById(R.id.cxw_mods_status);
        progress = view.findViewById(R.id.cxw_mods_progress);
        results = view.findViewById(R.id.cxw_mods_results);
        adapter = new ProjectAdapter(requireContext());
        results.setLayoutManager(new LinearLayoutManager(requireContext()));
        results.setAdapter(adapter);

        Button[] tabs = {
                view.findViewById(R.id.content_mod), view.findViewById(R.id.content_modpack),
                view.findViewById(R.id.content_resourcepack), view.findViewById(R.id.content_datapack),
                view.findViewById(R.id.content_shader)
        };
        for (int i = 0; i < tabs.length; i++) {
            final String type = TYPES[i];
            tabs[i].setOnClickListener(v -> setProjectType(type, tabs));
        }
        Button search = view.findViewById(R.id.cxw_mods_search);
        search.setOnClickListener(v -> searchProjects());
        query.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) searchProjects();
            return actionId == EditorInfo.IME_ACTION_SEARCH;
        });
        category.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View item, int position, long id) {
                if (!settingCategories && adapter != null) searchProjects();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        loadProfile();
        setProjectType("mod", tabs);
    }

    private void loadProfile() {
        try {
            LauncherProfiles.load();
            MinecraftProfile profile = LauncherProfiles.getCurrentProfile();
            minecraftVersion = profile.lastVersionId == null ? "" : profile.lastVersionId;
            try {
                minecraftVersion = Tools.getSelectedVanillaMcVer();
            } catch (Exception ignored) {
                if (minecraftVersion.contains("-")) minecraftVersion = minecraftVersion.split("-")[0];
            }
            String versionId = profile.lastVersionId == null ? "" : profile.lastVersionId.toLowerCase(Locale.ROOT);
            if (versionId.contains("neoforge")) loader = "neoforge";
            else if (versionId.contains("fabric")) loader = "fabric";
            else if (versionId.contains("quilt")) loader = "quilt";
            else if (versionId.contains("forge")) loader = "forge";
            versionLabel.setText("Minecraft " + minecraftVersion + (loader.isEmpty() ? "" : "  ·  " + loader));
        } catch (Exception e) {
            versionLabel.setText("Pilih installation Minecraft untuk mencari konten yang cocok.");
        }
    }

    private void setProjectType(String type, Button[] tabs) {
        projectType = type;
        for (int i = 0; i < tabs.length; i++) tabs[i].setSelected(TYPES[i].equals(type));
        query.setHint("Cari " + typeLabel(type).toLowerCase(Locale.ROOT) + " di Modrinth");
        updateCategories();
        searchProjects();
    }

    private void updateCategories() {
        categoryLabels = new ArrayList<>();
        categorySlugs = new ArrayList<>();
        categoryLabels.add("Semua kategori");
        categorySlugs.add("");
        if ("mod".equals(projectType)) {
            for (String[] item : MOD_CATEGORIES) {
                categoryLabels.add(item[0]);
                categorySlugs.add(item[1]);
            }
        }
        settingCategories = true;
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<String>(requireContext(), android.R.layout.simple_spinner_item, categoryLabels) {
            private TextView styled(View view, int backgroundColor) {
                if (view instanceof TextView) {
                    TextView text = (TextView) view;
                    text.setTextColor(android.graphics.Color.WHITE);
                    text.setPadding(dp(requireContext(), 10), dp(requireContext(), 8), dp(requireContext(), 10), dp(requireContext(), 8));
                    if (backgroundColor != 0) text.setBackgroundColor(backgroundColor);
                }
                return (TextView) view;
            }

            @NonNull @Override public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                return styled(super.getView(position, convertView, parent), 0);
            }

            @NonNull @Override public View getDropDownView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                return styled(super.getDropDownView(position, convertView, parent), android.graphics.Color.rgb(35, 35, 35));
            }
        };
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(spinnerAdapter);
        category.setSelection(0);
        settingCategories = false;
    }

    private void searchProjects() {
        if (minecraftVersion.isEmpty()) {
            status.setText("Tidak dapat membaca versi Minecraft dari installation aktif.");
            return;
        }
        if ("mod".equals(projectType) && loader.isEmpty()) {
            adapter.setItems(Collections.emptyList());
            status.setText("Mods memerlukan Fabric, Quilt, Forge, atau NeoForge.");
            return;
        }
        final int id = ++requestId;
        final String type = projectType;
        final String text = query.getText().toString().trim();
        final String selectedCategory = categorySlugs.get(Math.max(0, category.getSelectedItemPosition()));
        status.setText("Mencari konten...");
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        progress.setProgress(0);
        WORKERS.execute(() -> {
            try {
                List<Project> found = search(text, type, selectedCategory, minecraftVersion, loader);
                MAIN.post(() -> {
                    if (!isAdded() || id != requestId || !type.equals(projectType)) return;
                    adapter.setItems(found);
                    progress.setVisibility(View.GONE);
                    status.setText(found.isEmpty() ? "Tidak ada konten yang cocok dengan versi ini." : found.size() + " hasil · Modrinth");
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    if (!isAdded() || id != requestId) return;
                    progress.setVisibility(View.GONE);
                    status.setText("Pencarian gagal: " + e.getMessage());
                });
            }
        });
    }

    private List<Project> search(String text, String type, String selectedCategory, String mcVersion, String selectedLoader) throws Exception {
        JSONArray facets = new JSONArray();
        JSONArray project = new JSONArray(); project.put("project_type:" + type); facets.put(project);
        JSONArray versions = new JSONArray(); versions.put("versions:" + mcVersion); facets.put(versions);
        if ("mod".equals(type)) {
            JSONArray loaders = new JSONArray();
            loaders.put("categories:" + selectedLoader);
            if ("quilt".equals(selectedLoader)) loaders.put("categories:fabric");
            facets.put(loaders);
        }
        if (selectedCategory != null && !selectedCategory.isEmpty()) {
            JSONArray categories = new JSONArray(); categories.put("categories:" + selectedCategory); facets.put(categories);
        }
        String endpoint = API + "/search?query=" + enc(text) + "&facets=" + enc(facets.toString()) + "&index=relevance&offset=0&limit=30";
        JSONObject response = requestJson(endpoint);
        JSONArray hits = response.optJSONArray("hits");
        List<Project> found = new ArrayList<>();
        if (hits == null) return found;
        for (int i = 0; i < hits.length(); i++) {
            JSONObject hit = hits.optJSONObject(i);
            if (hit == null) continue;
            Project item = new Project();
            item.id = hit.optString("project_id");
            item.title = hit.optString("title", "Untitled");
            item.author = hit.optString("author", "Unknown");
            item.description = hit.optString("description", "");
            item.iconUrl = hit.optString("icon_url", "");
            item.downloads = hit.optLong("downloads", 0);
            item.type = type;
            if (!item.id.isEmpty()) found.add(item);
        }
        return found;
    }

    private void download(Project project, Button button) {
        if (!downloading.isEmpty()) {
            status.setText("Satu unduhan sedang berjalan. Tunggu sampai selesai.");
            return;
        }
        if (!downloading.add(project.id)) return;
        button.setEnabled(false);
        button.setText("... ");
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        status.setText("Mencari versi kompatibel untuk " + project.title + "...");
        WORKERS.execute(() -> {
            File temporary = null;
            try {
                MinecraftProfile profile = LauncherProfiles.getCurrentProfile();
                JSONObject params = new JSONObject();
                params.put("game_versions", new JSONArray().put(minecraftVersion).toString());
                if ("mod".equals(project.type)) {
                    JSONArray loaderList = new JSONArray();
                    loaderList.put(loader);
                    if ("quilt".equals(loader)) loaderList.put("fabric");
                    params.put("loaders", loaderList.toString());
                }
                String versionsUrl = API + "/project/" + enc(project.id) + "/version?game_versions=" + enc(params.getString("game_versions"));
                if (params.has("loaders")) versionsUrl += "&loaders=" + enc(params.getString("loaders"));
                JSONArray versions = requestArray(versionsUrl);
                JSONObject version = chooseVersion(versions);
                if (version == null) throw new IllegalStateException("versi yang kompatibel tidak tersedia");
                JSONArray files = version.optJSONArray("files");
                if (files == null || files.length() == 0) throw new IllegalStateException("file unduhan tidak tersedia");
                JSONObject file = chooseFile(files);
                String filename = new File(file.getString("filename")).getName();
                String directory = contentDirectory(project.type);
                File destinationDir = new File(Tools.getGameDirPath(profile), directory);
                if (!destinationDir.exists() && !destinationDir.mkdirs()) throw new IllegalStateException("folder konten tidak dapat dibuat");
                File destination = new File(destinationDir, filename);
                temporary = new File(destinationDir, filename + ".part");
                downloadFile(file.getString("url"), temporary,
                        file.optJSONObject("hashes") == null ? "" : file.optJSONObject("hashes").optString("sha1", ""),
                        (downloaded, total) -> MAIN.post(() -> {
                            if (!isAdded()) return;
                            if (total > 0) {
                                progress.setIndeterminate(false);
                                progress.setMax((int) Math.min(total, Integer.MAX_VALUE));
                                progress.setProgress((int) Math.min(downloaded, Integer.MAX_VALUE));
                                status.setText("Mengunduh " + project.title + " · " + (downloaded * 100 / total) + "%");
                            }
                        }));
                if (destination.exists() && !destination.delete()) throw new IllegalStateException("file lama tidak dapat diganti");
                if (!temporary.renameTo(destination)) throw new IllegalStateException("file hasil unduhan tidak dapat disimpan");
                String savedName = destination.getName();
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    status.setText("Terunduh: " + savedName + " · folder " + directory);
                    if (project.id.equals(button.getTag())) {
                        button.setText("Downloaded");
                        button.setEnabled(false);
                    }
                });
            } catch (Exception e) {
                if (temporary != null) temporary.delete();
                MAIN.post(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    status.setText("Unduhan gagal: " + e.getMessage());
                    if (project.id.equals(button.getTag())) {
                        button.setText("Download");
                        button.setEnabled(true);
                    }
                });
            } finally {
                downloading.remove(project.id);
            }
        });
    }

    private static JSONObject chooseVersion(JSONArray versions) {
        if (versions == null || versions.length() == 0) return null;
        JSONObject fallback = versions.optJSONObject(0);
        for (int i = 0; i < versions.length(); i++) {
            JSONObject version = versions.optJSONObject(i);
            if (version != null && "release".equals(version.optString("version_type"))) return version;
        }
        return fallback;
    }

    private static JSONObject chooseFile(JSONArray files) {
        JSONObject fallback = files.optJSONObject(0);
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.optJSONObject(i);
            if (file != null && file.optBoolean("primary")) return file;
        }
        return fallback;
    }

    private static String contentDirectory(String type) {
        switch (type) {
            case "modpack": return "modpacks";
            case "resourcepack": return "resourcepacks";
            case "datapack": return "datapacks";
            case "shader": return "shaderpacks";
            default: return "mods";
        }
    }

    private static void downloadFile(String url, File destination, String expectedSha1, DownloadProgress listener) throws Exception {
        HttpURLConnection connection = open(url);
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        long total = connection.getContentLength();
        long downloaded = 0;
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                sha1.update(buffer, 0, read);
                downloaded += read;
                if (listener != null) listener.onProgress(downloaded, total);
            }
        } catch (Exception e) {
            destination.delete();
            throw e;
        } finally {
            connection.disconnect();
        }
        if (expectedSha1 != null && !expectedSha1.isEmpty() && !toHex(sha1.digest()).equalsIgnoreCase(expectedSha1)) {
            destination.delete();
            throw new IllegalStateException("checksum SHA-1 tidak cocok");
        }
    }

    private static JSONObject requestJson(String url) throws Exception {
        HttpURLConnection connection = open(url);
        try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
            byte[] data = readAll(input);
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    private static JSONArray requestArray(String url) throws Exception {
        HttpURLConnection connection = open(url);
        try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
            return new JSONArray(new String(readAll(input), StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", UA);
        connection.setRequestProperty("Accept", "application/json");
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) {
            connection.disconnect();
            throw new IllegalStateException("HTTP " + code);
        }
        return connection;
    }

    private static byte[] readAll(InputStream input) throws Exception {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        return output.toByteArray();
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    private static String typeLabel(String type) {
        int index = Arrays.asList(TYPES).indexOf(type);
        return index < 0 ? "Konten" : TYPE_LABELS[index];
    }

    @Override
    public void onDestroyView() {
        requestId++;
        super.onDestroyView();
    }

    private static class Project {
        String id;
        String title;
        String author;
        String description;
        String iconUrl;
        String type;
        long downloads;
    }

    private class ProjectAdapter extends RecyclerView.Adapter<ProjectAdapter.Holder> {
        private final Context context;
        private final List<Project> items = new ArrayList<>();
        ProjectAdapter(Context context) { this.context = context; }

        void setItems(List<Project> projects) {
            items.clear(); items.addAll(projects); notifyDataSetChanged();
        }

        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int padding = dp(context, 12);
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(padding, padding, padding, padding);
            row.setBackgroundResource(R.drawable.background_overlay);
            RecyclerView.LayoutParams rowParams = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(context, 6);
            row.setLayoutParams(rowParams);

            ImageView image = new ImageView(context);
            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(context, 52), dp(context, 52));
            imageParams.setMarginEnd(dp(context, 12));
            image.setLayoutParams(imageParams);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageResource(R.drawable.ic_menu_install_jar);

            LinearLayout textColumn = new LinearLayout(context);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            textColumn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView title = new TextView(context);
            title.setTextColor(ContextCompat.getColor(context, R.color.primary_text));
            title.setTextSize(15);
            title.setMaxLines(1);
            TextView author = new TextView(context);
            author.setTextColor(ContextCompat.getColor(context, R.color.secondary_text));
            author.setTextSize(12);
            TextView description = new TextView(context);
            description.setTextColor(ContextCompat.getColor(context, R.color.secondary_text));
            description.setTextSize(12);
            description.setMaxLines(2);
            textColumn.addView(title); textColumn.addView(author); textColumn.addView(description);

            Button button = new Button(context);
            button.setText("Download");
            button.setAllCaps(false);
            button.setTextColor(ContextCompat.getColor(context, R.color.primary_text));
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.minebutton_color)));
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(dp(context, 112), dp(context, 42));
            buttonParams.setMarginStart(dp(context, 10));
            button.setLayoutParams(buttonParams);
            row.addView(image); row.addView(textColumn); row.addView(button);
            return new Holder(row, image, title, author, description, button);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Project project = items.get(position);
            holder.title.setText(project.title);
            holder.author.setText(project.author + "  ·  " + String.format(Locale.US, "%,d", project.downloads) + " downloads");
            holder.description.setText(project.description);
            holder.button.setTag(project.id);
            boolean busy = downloading.contains(project.id);
            holder.button.setEnabled(!busy);
            holder.button.setText(busy ? "..." : "Download");
            holder.button.setOnClickListener(v -> download(project, holder.button));
            holder.image.setTag(project.iconUrl);
            if (project.iconUrl != null && !project.iconUrl.isEmpty()) {
                WORKERS.execute(() -> {
                    Bitmap bitmap = null;
                    try (InputStream input = new URL(project.iconUrl).openStream()) { bitmap = BitmapFactory.decodeStream(input); } catch (Exception ignored) { }
                    final Bitmap result = bitmap;
                    MAIN.post(() -> {
                        if (result != null && project.iconUrl.equals(holder.image.getTag())) holder.image.setImageBitmap(result);
                    });
                });
            }
        }

        @Override public int getItemCount() { return items.size(); }

        class Holder extends RecyclerView.ViewHolder {
            final ImageView image;
            final TextView title, author, description;
            final Button button;
            Holder(View view, ImageView image, TextView title, TextView author, TextView description, Button button) {
                super(view); this.image = image; this.title = title; this.author = author; this.description = description; this.button = button;
            }
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private interface DownloadProgress {
        void onProgress(long downloaded, long total);
    }
}
