package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Log page (desktop LogPage equivalent): tail of latestlog.txt + share/open. */
public class CxwLogFragment extends Fragment {
    public static final String TAG = "CXW_LOG";
    private static final int MAX_TAIL_BYTES = 200_000;

    public CxwLogFragment() {
        super(R.layout.fragment_cxw_log);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        TextView logText = view.findViewById(R.id.cxw_log_text);
        Button share = view.findViewById(R.id.cxw_log_share);
        Button open = view.findViewById(R.id.cxw_log_open);
        share.setOnClickListener(v -> Tools.shareLog(requireContext()));
        open.setOnClickListener(v -> {
            try {
                Tools.openPath(requireContext(), new File(Tools.DIR_GAME_HOME), false);
            } catch (Exception ignored) {}
        });
        loadLog(logText);
    }

    private void loadLog(TextView logText) {
        try {
            File logFile = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
            if (!logFile.canRead()) {
                logText.setText(R.string.cxw_log_empty);
                return;
            }
            byte[] bytes = Files.readAllBytes(logFile.toPath());
            String text;
            if (bytes.length > MAX_TAIL_BYTES) {
                text = "…\n" + new String(bytes, bytes.length - MAX_TAIL_BYTES, MAX_TAIL_BYTES, StandardCharsets.UTF_8);
            } else {
                text = new String(bytes, StandardCharsets.UTF_8);
            }
            logText.setText(text.isEmpty() ? getString(R.string.cxw_log_empty) : text);
        } catch (Exception e) {
            logText.setText(e.toString());
        }
    }
}
