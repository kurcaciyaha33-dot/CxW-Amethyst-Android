package net.kdt.pojavlaunch.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftResolution;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * CxW Sync package (format "cxw-sync" v1) shared with the desktop launcher.
 * Accounts are exported name+type only; settings are whitelisted and clamped
 * to this device; zip entries are validated against path traversal and total
 * extracted size. Mods with a Modrinth source are stored as reference+SHA-1
 * and re-downloaded with hash verification; local mods are bundled.
 *
 * Note: Android loader installation (Fabric/Forge/...) is UI-driven upstream,
 * so imported modded profiles keep their mods but the loader itself must be
 * installed on Android via profile creation; vanilla profiles import 1:1.
 * Desktop import installs the loader automatically on first Play.
 */
public class CxwSync {
    public static final String FORMAT = "cxw-sync";
    public static final int FORMAT_VERSION = 1;
    private static final long MAX_EXTRACT_BYTES = 8L * 1024 * 1024 * 1024;
    private static final int MAX_ENTRIES = 20000;
    private static final String[] CONTENT_KINDS = {"mods", "resourcepacks", "shaderpacks", "datapacks"};
    private static final Map<String, JSONObject> MODRINTH_CACHE = new HashMap<>();

    public interface Progress {
        void onProgress(int done, int total, String text);
    }

    public static class SyncException extends Exception {
        public SyncException(String message) { super(message); }
    }

    public static class CancelledException extends SyncException {
        public CancelledException() { super("Operasi dibatalkan oleh pengguna."); }
    }

    public static class InstancePreview {
        public String name;
        public String folder;
        public JSONObject data;
    }

    public static class Preview {
        public JSONObject manifest;
        public final List<InstancePreview> instances = new ArrayList<>();
        public final List<String[]> accounts = new ArrayList<>(); // [username, type]
        public JSONObject settings = new JSONObject();
        public long totalBytes;
        public int entryCount;
    }

    public static class ImportResult {
        public final List<String> imported = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();
        public final List<String> reloginAccounts = new ArrayList<>();
    }

    private static void checkCancelled(AtomicBoolean cancel) throws CancelledException {
        if (cancel != null && cancel.get()) throw new CancelledException();
    }

    private static void progress(Progress cb, int done, int total, String text) {
        if (cb != null) cb.onProgress(done, total, text);
    }

    // ------------------------------------------------------------------ helpers
    private static String sha1Of(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (Exception e) {
            throw new IOException(e);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : digest.digest()) out.append(String.format(Locale.US, "%02x", b));
        return out.toString();
    }

    private static String slugify(String name) {
        String slug = name == null ? "" : name.replaceAll("[^A-Za-z0-9 _-]+", "_").trim().replaceAll("^_+|_+$", "");
        return slug.isEmpty() ? "instance" : (slug.length() > 60 ? slug.substring(0, 60) : slug);
    }

    private static void validateEntryName(String name) throws SyncException {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.startsWith("\\")
                || (name.length() > 1 && name.charAt(1) == ':')) {
            throw new SyncException("Entry zip tidak aman: " + name);
        }
        for (String part : name.replace('\\', '/').split("/")) {
            if (part.equals("..")) {
                throw new SyncException("Entry zip mengandung path traversal: " + name);
            }
        }
    }

    private static File safeJoin(File base, String rel) throws SyncException, IOException {
        validateEntryName(rel);
        File root = new File(base.getAbsolutePath());
        File target = new File(root, rel);
        String rootPath = root.getCanonicalPath();
        String targetPath = target.getCanonicalPath();
        if (!targetPath.equals(rootPath) && !targetPath.startsWith(rootPath + File.separator)) {
            throw new SyncException("Entry zip keluar dari folder tujuan: " + rel);
        }
        return target;
    }

    private static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
    }

    private static JSONObject modrinthByHash(String sha1) {
        if (sha1 == null || sha1.isEmpty()) return null;
        if (MODRINTH_CACHE.containsKey(sha1)) return MODRINTH_CACHE.get(sha1);
        JSONObject result = null;
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(
                    "https://api.modrinth.com/v2/version_file/" + sha1).openConnection();
            conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
            conn.connect();
            if (conn.getResponseCode() == 200) {
                String body = new String(readAll(conn.getInputStream()), StandardCharsets.UTF_8);
                JSONObject version = new JSONObject(body);
                JSONArray files = version.optJSONArray("files");
                if (files != null && files.length() > 0) {
                    JSONObject primary = files.getJSONObject(0);
                    for (int i = 0; i < files.length(); i++) {
                        if (files.getJSONObject(i).optBoolean("primary")) { primary = files.getJSONObject(i); break; }
                    }
                    result = new JSONObject();
                    result.put("type", "modrinth");
                    result.put("projectId", version.optString("project_id"));
                    result.put("versionId", version.optString("id"));
                    result.put("filename", primary.optString("filename"));
                    result.put("url", primary.optString("url"));
                    JSONObject hashes = primary.optJSONObject("hashes");
                    result.put("sha1", hashes != null ? hashes.optString("sha1", sha1) : sha1);
                    result.put("size", primary.optLong("size", 0));
                }
            }
            conn.disconnect();
        } catch (Exception ignored) {
            result = null; // offline: treat as local file (bundled)
        }
        MODRINTH_CACHE.put(sha1, result);
        return result;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        copyStream(in, buffer);
        return buffer.toByteArray();
    }

    private static String detectLoader(String versionId) {
        String v = versionId == null ? "" : versionId.toLowerCase(Locale.US);
        if (v.contains("fabric")) return "fabric";
        if (v.contains("quilt")) return "quilt";
        if (v.contains("neoforge") || v.contains("neo-forge")) return "neoforge";
        if (v.contains("forge")) return "forge";
        if (v.contains("optifine")) return "optifine";
        return "vanilla";
    }

    private static String resolveMcVersion(String versionId) {
        try {
            File json = new File(new File(Tools.DIR_HOME_VERSION, versionId), versionId + ".json");
            if (json.canRead()) {
                JSONObject data = new JSONObject(new String(readAll(new FileInputStream(json)), StandardCharsets.UTF_8));
                String inherits = data.optString("inheritsFrom", "");
                if (!inherits.isEmpty()) return inherits;
            }
        } catch (Exception ignored) {}
        return versionId;
    }

    private static String extractLoaderVersion(String versionId, String loader) {
        if (versionId == null) return "";
        try {
            java.util.regex.Matcher m;
            if ("fabric".equals(loader) || "quilt".equals(loader)) {
                m = java.util.regex.Pattern.compile("(?:fabric|quilt)-loader-([0-9][^-]*)").matcher(versionId);
                if (m.find()) return m.group(1);
            }
            if ("forge".equals(loader)) {
                m = java.util.regex.Pattern.compile("forge-(?:[0-9.]+-)?([0-9][0-9A-Za-z.\\-]*)").matcher(versionId);
                if (m.find()) return m.group(1);
            }
        } catch (Exception ignored) {}
        return "";
    }

    private static int clampRam(Context ctx, int mb) {
        int ceiling = 16384;
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            long totalMb = info.totalMem / (1024 * 1024);
            if (totalMb > 0) ceiling = (int) Math.max(1024, totalMb / 2);
        } catch (Exception ignored) {}
        return Math.max(512, Math.min(mb, ceiling));
    }

    // ------------------------------------------------------------------ export
    public static void exportSync(Context ctx, OutputStream out, List<String> profileKeys,
                                  boolean includeSaves, boolean includeConfig,
                                  Progress progress, AtomicBoolean cancel) throws Exception {
        LauncherProfiles.load();
        Map<String, MinecraftProfile> profiles = LauncherProfiles.mainProfileJson.profiles;
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            JSONArray items = new JSONArray();
            Set<String> usedFolders = new HashSet<>();
            List<String[]> bundledFiles = new ArrayList<>(); // [arcname, sourcePath]
            int counter = 0;

            for (String key : profileKeys) {
                MinecraftProfile profile = profiles.get(key);
                if (profile == null) continue;
                checkCancelled(cancel);
                String name = profile.name != null ? profile.name : "instance";
                String folder = slugify(name);
                String base = folder;
                int n = 2;
                while (usedFolders.contains(folder)) folder = base + " (" + (n++) + ")";
                usedFolders.add(folder);

                File gameDir = Tools.getGameDirPath(profile);
                String versionId = profile.lastVersionId == null ? "" : profile.lastVersionId;
                String loader = detectLoader(versionId);
                JSONObject payload = new JSONObject();
                payload.put("name", name);
                payload.put("mcVersion", resolveMcVersion(versionId));
                payload.put("loader", loader);
                payload.put("loaderVersion", extractLoaderVersion(versionId, loader));
                payload.put("installedId", versionId);
                SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
                payload.put("ramMb", prefs != null ? prefs.getInt("allocation", 4096) : 4096);
                payload.put("jvmArgs", profile.javaArgs != null ? profile.javaArgs : "");
                payload.put("icon", profile.icon != null ? profile.icon : "");

                for (String kind : CONTENT_KINDS) {
                    JSONArray packed = new JSONArray();
                    File dir = new File(gameDir, kind);
                    File[] children = dir.isDirectory() ? dir.listFiles() : null;
                    if (children != null) {
                        java.util.Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                        for (File child : children) {
                            checkCancelled(cancel);
                            if (!child.isFile() || child.getName().startsWith(".")) continue;
                            String hash = sha1Of(child);
                            JSONObject source = modrinthByHash(hash);
                            JSONObject record = new JSONObject();
                            record.put("filename", child.getName());
                            record.put("sha1", hash);
                            record.put("size", child.length());
                            if (source == null) {
                                String arc = "instances/" + folder + "/" + kind + "/" + child.getName();
                                record.put("bundled", arc);
                                bundledFiles.add(new String[]{arc, child.getAbsolutePath()});
                            } else {
                                record.put("source", source);
                            }
                            record.put("source", source == null ? JSONObject.NULL : source);
                            packed.put(record);
                            progress(progress, ++counter, 0, "Memindai " + kind + "/" + child.getName());
                        }
                    }
                    payload.put(kind, packed);
                }
                for (String kind : new String[]{"saves", "config"}) {
                    if ((kind.equals("saves") && !includeSaves) || (kind.equals("config") && !includeConfig)) continue;
                    File root = new File(gameDir, kind);
                    if (!root.isDirectory()) continue;
                    addTree(root, root, "instances/" + folder + "/" + kind, bundledFiles, progress, cancel);
                }
                writeEntry(zos, "instances/" + folder + "/instance.json",
                        payload.toString(2).getBytes(StandardCharsets.UTF_8));
                JSONObject item = new JSONObject();
                item.put("name", name);
                item.put("folder", folder);
                item.put("instance", "instances/" + folder + "/instance.json");
                items.put(item);
            }

            // accounts.json: name + type only, never tokens.
            JSONArray accounts = new JSONArray();
            for (MinecraftAccount account : PojavProfile.getAllProfiles()) {
                JSONObject acc = new JSONObject();
                acc.put("username", account.username);
                acc.put("type", account.getAccountType());
                accounts.put(acc);
            }
            SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
            JSONObject settings = new JSONObject();
            if (prefs != null) {
                settings.put("default_ram_mb", clampRam(ctx, prefs.getInt("allocation", 4096)));
                settings.put("show_snapshot_versions", prefs.getBoolean("cxw_show_snapshot_versions", false));
                settings.put("show_beta_versions", prefs.getBoolean("cxw_show_beta_versions", false));
                settings.put("show_alpha_versions", prefs.getBoolean("cxw_show_alpha_versions", false));
            }
            JSONObject manifest = new JSONObject();
            manifest.put("format", FORMAT);
            manifest.put("formatVersion", FORMAT_VERSION);
            manifest.put("launcherVersion", net.kdt.pojavlaunch.BuildConfig.VERSION_NAME);
            manifest.put("platform", "android/" + (android.os.Build.SUPPORTED_ABIS.length > 0
                    ? android.os.Build.SUPPORTED_ABIS[0] : "unknown"));
            manifest.put("createdAt", nowIso());
            manifest.put("items", items);

            writeEntry(zos, "manifest.json", manifest.toString(2).getBytes(StandardCharsets.UTF_8));
            writeEntry(zos, "accounts.json", accounts.toString(2).getBytes(StandardCharsets.UTF_8));
            writeEntry(zos, "settings.json", settings.toString(2).getBytes(StandardCharsets.UTF_8));

            for (String[] file : bundledFiles) {
                checkCancelled(cancel);
                File source = new File(file[1]);
                zos.putNextEntry(new ZipEntry(file[0]));
                try (InputStream in = new FileInputStream(source)) { copyStream(in, zos); }
                zos.closeEntry();
                progress(progress, ++counter, 0, "Menulis " + file[0]);
            }
        }
        progress(progress, 1, 1, "Paket sync selesai ditulis.");
    }

    private static void addTree(File root, File current, String arcPrefix, List<String[]> out,
                                Progress progress, AtomicBoolean cancel) throws Exception {
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            checkCancelled(cancel);
            if (child.isDirectory()) {
                addTree(root, child, arcPrefix, out, progress, cancel);
            } else if (child.isFile()) {
                String rel = child.getAbsolutePath().substring(root.getAbsolutePath().length() + 1)
                        .replace(File.separatorChar, '/');
                out.add(new String[]{arcPrefix + "/" + rel, child.getAbsolutePath()});
            }
        }
    }

    private static void writeEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private static String nowIso() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    // ------------------------------------------------------------------ inspect
    public static Preview inspect(File zipFile) throws Exception {
        Preview preview = new Preview();
        try (ZipFile zip = new ZipFile(zipFile)) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            long total = 0;
            List<ZipEntry> all = new ArrayList<>();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                validateEntryName(entry.getName());
                all.add(entry);
                total += entry.getSize();
                if (total > MAX_EXTRACT_BYTES) {
                    throw new SyncException("Ukuran total paket melebihi batas aman (8 GB).");
                }
            }
            if (all.size() > MAX_ENTRIES) throw new SyncException("Paket berisi terlalu banyak file.");
            preview.totalBytes = total;
            preview.entryCount = all.size();

            preview.manifest = readJson(zip, "manifest.json", true);
            if (!FORMAT.equals(preview.manifest.optString("format"))) {
                throw new SyncException("File ini bukan paket sinkronisasi CxW Launcher.");
            }
            if (preview.manifest.optInt("formatVersion", -1) != FORMAT_VERSION) {
                throw new SyncException("Versi format paket tidak didukung launcher ini.");
            }
            JSONArray accounts = readJsonArray(zip, "accounts.json");
            for (int i = 0; i < accounts.length(); i++) {
                JSONObject acc = accounts.getJSONObject(i);
                preview.accounts.add(new String[]{acc.optString("username"), acc.optString("type")});
            }
            if (hasEntry(zip, "settings.json")) preview.settings = readJson(zip, "settings.json", false);
            JSONArray items = preview.manifest.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    InstancePreview instance = new InstancePreview();
                    instance.folder = item.optString("folder");
                    instance.data = readJson(zip, item.optString("instance"), true);
                    instance.name = instance.data.optString("name", item.optString("name", "?"));
                    preview.instances.add(instance);
                }
            }
        }
        return preview;
    }

    private static boolean hasEntry(ZipFile zip, String name) {
        return zip.getEntry(name) != null;
    }

    private static JSONObject readJson(ZipFile zip, String name, boolean required) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            if (required) throw new SyncException("Paket tidak berisi " + name + ".");
            return new JSONObject();
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
        }
    }

    private static JSONArray readJsonArray(ZipFile zip, String name) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return new JSONArray();
        try (InputStream in = zip.getInputStream(entry)) {
            return new JSONArray(new String(readAll(in), StandardCharsets.UTF_8));
        }
    }

    // ------------------------------------------------------------------ import
    public static ImportResult importSync(Context ctx, File zipFile, Map<String, String> conflicts,
                                          Progress progress, AtomicBoolean cancel) throws Exception {
        Preview preview = inspect(zipFile);
        ImportResult result = new ImportResult();
        LauncherProfiles.load();
        Map<String, MinecraftProfile> profiles = LauncherProfiles.mainProfileJson.profiles;

        Map<String, Map.Entry<String, MinecraftProfile>> existingByName = new HashMap<>();
        for (Map.Entry<String, MinecraftProfile> e : profiles.entrySet()) {
            if (e.getValue().name != null) {
                existingByName.put(e.getValue().name.toLowerCase(Locale.US), e);
            }
        }
        Set<String> takenNames = new HashSet<>(existingByName.keySet());
        Set<String> usedFolders = new HashSet<>();
        for (MinecraftProfile p : profiles.values()) {
            if (p.gameDir != null) usedFolders.add(p.gameDir.replace(Tools.LAUNCHERPROFILES_RTPREFIX, ""));
        }

        try (ZipFile zip = new ZipFile(zipFile)) {
            for (InstancePreview instance : preview.instances) {
                checkCancelled(cancel);
                JSONObject data = instance.data;
                String name = data.optString("name", instance.name);
                String choice = "rename";
                Map.Entry<String, MinecraftProfile> clash = existingByName.get(name.toLowerCase(Locale.US));
                if (clash != null && conflicts != null && conflicts.containsKey(name)) {
                    choice = conflicts.get(name);
                }
                if (clash != null && "skip".equals(choice)) {
                    result.skipped.add(name);
                    continue;
                }
                String finalName = name;
                if (clash != null && "overwrite".equals(choice)) {
                    MinecraftProfile old = clash.getValue();
                    profiles.remove(clash.getKey());
                    takenNames.remove(name.toLowerCase(Locale.US));
                    if (old.gameDir != null) {
                        deleteTree(Tools.getGameDirPath(old));
                        usedFolders.remove(old.gameDir.replace(Tools.LAUNCHERPROFILES_RTPREFIX, ""));
                    }
                } else if (clash != null) {
                    int suffix = 2;
                    while (takenNames.contains((name + " (" + suffix + ")").toLowerCase(Locale.US))) suffix++;
                    finalName = name + " (" + suffix + ")";
                }
                takenNames.add(finalName.toLowerCase(Locale.US));

                String folder = slugify(finalName);
                String folderBase = folder;
                int folderSuffix = 2;
                while (usedFolders.contains(folder)) folder = folderBase + " (" + (folderSuffix++) + ")";
                usedFolders.add(folder);
                File gameDir = new File(Tools.DIR_GAME_HOME, folder);
                //noinspection ResultOfMethodCallIgnored
                gameDir.mkdirs();

                MinecraftProfile profile = MinecraftProfile.createTemplate();
                profile.name = finalName;
                profile.created = nowIso();
                String loader = data.optString("loader", "vanilla");
                String mcVersion = data.optString("mcVersion", "");
                String installedId = data.optString("installedId", "");
                profile.lastVersionId = !"vanilla".equals(loader) && !installedId.isEmpty()
                        ? installedId : mcVersion;
                profile.gameDir = Tools.LAUNCHERPROFILES_RTPREFIX + folder;
                if (data.has("jvmArgs") && !data.optString("jvmArgs").isEmpty()) {
                    profile.javaArgs = data.optString("jvmArgs");
                }
                if (data.has("width") && data.has("height")) {
                    MinecraftResolution resolution = new MinecraftResolution();
                    resolution.width = data.optInt("width");
                    resolution.height = data.optInt("height");
                    profile.resolution = new MinecraftResolution[]{resolution};
                }
                String profileKey = LauncherProfiles.getFreeProfileKey();
                profiles.put(profileKey, profile);
                existingByName.put(finalName.toLowerCase(Locale.US),
                        new java.util.AbstractMap.SimpleEntry<>(profileKey, profile));

                for (String kind : CONTENT_KINDS) {
                    JSONArray content = data.optJSONArray(kind);
                    if (content == null) continue;
                    for (int i = 0; i < content.length(); i++) {
                        checkCancelled(cancel);
                        JSONObject item = content.getJSONObject(i);
                        String filename = new File(item.optString("filename")).getName();
                        if (filename.isEmpty()) continue;
                        File dest = new File(new File(gameDir, kind), filename);
                        progress(progress, i + 1, content.length(), finalName + ": " + kind + "/" + filename);
                        try {
                            JSONObject source = item.optJSONObject("source");
                            if (source != null && source.has("url") && !source.optString("url").isEmpty()) {
                                downloadVerified(source.optString("url"), dest,
                                        source.optString("sha1", item.optString("sha1")), cancel);
                            } else if (item.has("bundled")) {
                                extractEntry(zip, item.optString("bundled"), gameDir, kind + "/" + filename);
                            } else {
                                result.warnings.add(finalName + ": " + kind + "/" + filename
                                        + " tidak ada sumber unduhan dan tidak ikut dalam paket.");
                            }
                        } catch (CancelledException e) {
                            throw e;
                        } catch (Exception e) {
                            result.warnings.add(finalName + ": " + kind + "/" + filename + " gagal: " + e.getMessage());
                        }
                    }
                }
                String prefix = "instances/" + instance.folder + "/";
                java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String entryName = entry.getName();
                    if (entryName.startsWith(prefix + "saves/") || entryName.startsWith(prefix + "config/")) {
                        checkCancelled(cancel);
                        extractEntry(zip, entryName, gameDir, entryName.substring(prefix.length()));
                    }
                }

                result.imported.add(finalName);
                if (!"vanilla".equals(loader)) {
                    result.warnings.add(finalName + ": loader " + loader
                            + " belum terpasang di Android; pasang lewat Buat Profil "
                            + "(mods sudah tersalin ke folder profil).");
                }
            }
        }

        LauncherProfiles.write();

        // Whitelisted settings, adapted to this device.
        SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
        if (prefs != null) {
            SharedPreferences.Editor editor = prefs.edit();
            boolean changed = false;
            if (preview.settings.has("default_ram_mb")) {
                editor.putInt("allocation", clampRam(ctx, preview.settings.optInt("default_ram_mb", 4096)));
                changed = true;
            }
            for (String key : new String[]{"show_snapshot_versions", "show_beta_versions", "show_alpha_versions"}) {
                if (preview.settings.has(key)) {
                    editor.putBoolean("cxw_" + key, preview.settings.optBoolean(key, false));
                    changed = true;
                }
            }
            if (changed) editor.apply();
        }

        // Accounts: offline accounts are recreated locally; Ely.by/Microsoft need a fresh login.
        for (String[] acc : preview.accounts) {
            if ("offline".equals(acc[1])) {
                if (MinecraftAccount.load(acc[0]) == null && acc[0].matches("[A-Za-z0-9_]{3,16}")) {
                    try {
                        MinecraftAccount offline = new MinecraftAccount();
                        offline.username = acc[0];
                        offline.profileId = MinecraftAccount.offlineUuid(acc[0]);
                        offline.accessToken = "0";
                        offline.clientToken = "0";
                        offline.isMicrosoft = false;
                        offline.accountType = "offline";
                        offline.save();
                    } catch (Exception e) {
                        result.reloginAccounts.add(acc[0] + " (offline): " + e.getMessage());
                    }
                }
            } else if (!acc[0].isEmpty()) {
                result.reloginAccounts.add(acc[0] + " (" + acc[1] + ")");
            }
        }
        progress(progress, 1, 1, "Impor selesai.");
        return result;
    }

    private static void extractEntry(ZipFile zip, String arcname, File destBase, String rel) throws Exception {
        ZipEntry entry = zip.getEntry(arcname);
        if (entry == null) throw new SyncException("Entry tidak ditemukan dalam paket: " + arcname);
        File target = safeJoin(destBase, rel);
        //noinspection ResultOfMethodCallIgnored
        target.getParentFile().mkdirs();
        try (InputStream in = zip.getInputStream(entry); FileOutputStream out = new FileOutputStream(target)) {
            copyStream(in, out);
        }
    }

    private static void downloadVerified(String url, File dest, String expectedSha1,
                                         AtomicBoolean cancel) throws Exception {
        //noinspection ResultOfMethodCallIgnored
        dest.getParentFile().mkdirs();
        File part = new File(dest.getAbsolutePath() + ".part");
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestProperty("User-Agent", Tools.APP_NAME + " (Android)");
        conn.connect();
        if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
            conn.disconnect();
            throw new IOException("HTTP " + conn.getResponseCode() + " for " + url);
        }
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) {
                checkCancelled(cancel);
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        conn.disconnect();
        StringBuilder actual = new StringBuilder();
        for (byte b : digest.digest()) actual.append(String.format(Locale.US, "%02x", b));
        if (expectedSha1 != null && !expectedSha1.isEmpty()
                && !actual.toString().equalsIgnoreCase(expectedSha1)) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new SyncException("SHA-1 " + dest.getName() + " tidak cocok setelah diunduh ulang.");
        }
        //noinspection ResultOfMethodCallIgnored
        part.renameTo(dest);
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
