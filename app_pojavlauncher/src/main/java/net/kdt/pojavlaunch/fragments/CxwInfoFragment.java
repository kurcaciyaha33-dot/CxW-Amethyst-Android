package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.io.File;

/**
 * Desktop InfoTab / ExternalEditionTab equivalent: optional hero image,
 * title + body card, and one or more actions (open URL or open folder).
 */
public class CxwInfoFragment extends Fragment {
    public static final String TAG = "CXW_INFO";
    private static final String ARG_TITLE = "title_res";
    private static final String ARG_BODY = "body_res";
    private static final String ARG_BUTTONS = "button_res_array";
    private static final String ARG_URLS = "urls_array";
    private static final String ARG_FOLDERS = "folders_array";
    private static final String ARG_IMAGE = "image_res";

    public CxwInfoFragment() {
        super(R.layout.fragment_cxw_info);
    }

    public static CxwInfoFragment newInstance(int titleRes, int bodyRes, int buttonRes, String url) {
        return newInstance(titleRes, bodyRes,
                new int[]{buttonRes}, new String[]{url}, new String[]{null}, 0);
    }

    public static CxwInfoFragment newInstance(int titleRes, int bodyRes, int[] buttonResArray,
                                              String[] urls, String[] folders, int imageRes) {
        CxwInfoFragment fragment = new CxwInfoFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_TITLE, titleRes);
        args.putInt(ARG_BODY, bodyRes);
        args.putIntArray(ARG_BUTTONS, buttonResArray);
        args.putStringArray(ARG_URLS, urls);
        args.putStringArray(ARG_FOLDERS, folders);
        args.putInt(ARG_IMAGE, imageRes);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        ImageView hero = view.findViewById(R.id.cxw_info_hero);
        TextView title = view.findViewById(R.id.cxw_info_title);
        TextView body = view.findViewById(R.id.cxw_info_body);
        LinearLayout actions = view.findViewById(R.id.cxw_info_actions);
        if (args == null) return;

        int imageRes = args.getInt(ARG_IMAGE);
        if (imageRes != 0 && hero != null) {
            hero.setImageResource(imageRes);
            hero.setVisibility(View.VISIBLE);
        }
        int titleRes = args.getInt(ARG_TITLE);
        if (titleRes != 0) title.setText(titleRes);
        int bodyRes = args.getInt(ARG_BODY);
        if (bodyRes != 0) body.setText(bodyRes);

        int[] buttons = args.getIntArray(ARG_BUTTONS);
        String[] urls = args.getStringArray(ARG_URLS);
        String[] folders = args.getStringArray(ARG_FOLDERS);
        if (buttons != null) {
            for (int i = 0; i < buttons.length; i++) {
                Button button = new Button(requireContext(), null,
                        i == 0 ? R.style.Widget_CxW_Button_Primary : R.style.Widget_CxW_Button_Ghost);
                button.setText(buttons[i]);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) params.topMargin = dp(10);
                button.setLayoutParams(params);
                final String url = urls != null && i < urls.length ? urls[i] : null;
                final String folder = folders != null && i < folders.length ? folders[i] : null;
                button.setOnClickListener(v -> {
                    if (folder != null && !folder.isEmpty()) {
                        try {
                            Tools.openPath(requireContext(), new File(folder), false);
                        } catch (Exception e) {
                            Toast.makeText(requireContext(), R.string.global_error, Toast.LENGTH_LONG).show();
                        }
                    } else if (url != null && !url.isEmpty()) {
                        Tools.openURL(requireActivity(), url);
                    }
                });
                actions.addView(button);
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
