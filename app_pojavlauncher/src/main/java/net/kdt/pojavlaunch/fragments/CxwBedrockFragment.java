package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;

/**
 * Minecraft Bedrock entry: plays the installed Android game
 * (com.mojang.minecraftpe), otherwise opens its Google Play listing.
 */
public class CxwBedrockFragment extends Fragment {
    public static final String TAG = "CXW_BEDROCK";
    private static final String BEDROCK_PACKAGE = "com.mojang.minecraftpe";

    private TextView statusView;
    private Button actionButton;

    public CxwBedrockFragment() {
        super(R.layout.fragment_cxw_bedrock);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        statusView = view.findViewById(R.id.cxw_bedrock_status);
        actionButton = view.findViewById(R.id.cxw_bedrock_action);
        Button storeButton = view.findViewById(R.id.cxw_bedrock_store);
        actionButton.setOnClickListener(v -> {
            Intent launch = requireContext().getPackageManager().getLaunchIntentForPackage(BEDROCK_PACKAGE);
            if (launch != null) startActivity(launch);
            else openPlayStore();
        });
        storeButton.setOnClickListener(v -> openPlayStore());
        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (statusView == null || actionButton == null) return;
        boolean installed = requireContext().getPackageManager()
                .getLaunchIntentForPackage(BEDROCK_PACKAGE) != null;
        statusView.setText(installed ? R.string.cxw_bedrock_installed : R.string.cxw_bedrock_not_installed);
        actionButton.setText(installed ? R.string.cxw_bedrock_play : R.string.cxw_bedrock_store);
    }

    private void openPlayStore() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + BEDROCK_PACKAGE)));
        } catch (Exception ignored) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + BEDROCK_PACKAGE)));
        }
    }
}
