package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** About page mirroring desktop Settings > About: identity, Developer, Contact, Licenses (bundled in APK assets). */
public class CxwAboutFragment extends Fragment {
    public static final String TAG = "CXW_ABOUT";

    private static final List<String> LICENSE_FILES = Arrays.asList(
            "LICENSE", "COPYING.LESSER", "NOTICE.md", "THIRD_PARTY_LICENSES.md");
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TextView licenseText;
    private final Button[] licenseTabs = new Button[LICENSE_FILES.size()];

    public CxwAboutFragment() {
        super(R.layout.fragment_cxw_about);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        TextView version = view.findViewById(R.id.cxw_about_version);
        version.setText(getString(R.string.cxw_about_version, BuildConfig.VERSION_NAME));

        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown";
        String buildDate = DateFormat.getDateInstance(DateFormat.LONG).format(new Date(BuildConfig.BUILD_TIME));
        TextView build = view.findViewById(R.id.cxw_about_build);
        build.setText(getString(R.string.cxw_about_build, buildDate, "Android " + Build.VERSION.RELEASE, abi));

        setOpenUrl(view, R.id.cxw_about_tiktok, "https://tiktok.com/@cocoxwho");
        setOpenUrl(view, R.id.cxw_about_youtube, "https://youtube.com/@cocoxwho");
        setOpenUrl(view, R.id.cxw_about_email, "mailto:cocoxwho@gmail.com");
        setOpenUrl(view, R.id.cxw_about_whatsapp, "https://wa.me/628877028554");

        licenseText = view.findViewById(R.id.cxw_about_license_text);
        int[] tabIds = {R.id.cxw_license_tab_0, R.id.cxw_license_tab_1, R.id.cxw_license_tab_2, R.id.cxw_license_tab_3};
        for (int i = 0; i < tabIds.length; i++) {
            final int index = i;
            licenseTabs[i] = view.findViewById(tabIds[i]);
            if (licenseTabs[i] != null) {
                licenseTabs[i].setOnClickListener(v -> selectLicense(index));
            }
        }
        selectLicense(0);
    }

    private void setOpenUrl(View root, int buttonId, String url) {
        Button button = root.findViewById(buttonId);
        if (button == null) return;
        button.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (intent.resolveActivity(requireContext().getPackageManager()) != null) {
                startActivity(intent);
            }
        });
    }

    private void selectLicense(int index) {
        for (int i = 0; i < licenseTabs.length; i++) {
            if (licenseTabs[i] != null) licenseTabs[i].setSelected(i == index);
        }
        String name = LICENSE_FILES.get(index);
        WORKER.execute(() -> {
            String text;
            try (InputStream stream = requireContext().getAssets().open("licenses/" + name)) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = stream.read(chunk)) != -1) buffer.write(chunk, 0, read);
                text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                text = "(" + name + " " + getString(R.string.cxw_about_license_missing) + ")";
            }
            final String result = text;
            MAIN.post(() -> {
                if (licenseText != null) licenseText.setText(result);
            });
        });
    }
}
