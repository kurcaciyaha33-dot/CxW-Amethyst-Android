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

/** Desktop InfoTab equivalent: title + body + one primary action (opens a URL). */
public class CxwInfoFragment extends Fragment {
    public static final String TAG = "CXW_INFO";
    private static final String ARG_TITLE = "title_res";
    private static final String ARG_BODY = "body_res";
    private static final String ARG_BUTTON = "button_res";
    private static final String ARG_URL = "url";

    public CxwInfoFragment() {
        super(R.layout.fragment_cxw_info);
    }

    public static CxwInfoFragment newInstance(int titleRes, int bodyRes, int buttonRes, String url) {
        CxwInfoFragment fragment = new CxwInfoFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_TITLE, titleRes);
        args.putInt(ARG_BODY, bodyRes);
        args.putInt(ARG_BUTTON, buttonRes);
        args.putString(ARG_URL, url);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        TextView title = view.findViewById(R.id.cxw_info_title);
        TextView body = view.findViewById(R.id.cxw_info_body);
        Button open = view.findViewById(R.id.cxw_info_open);
        if (args != null) {
            int titleRes = args.getInt(ARG_TITLE);
            int bodyRes = args.getInt(ARG_BODY);
            int buttonRes = args.getInt(ARG_BUTTON);
            String url = args.getString(ARG_URL);
            if (titleRes != 0) title.setText(titleRes);
            if (bodyRes != 0) body.setText(bodyRes);
            if (buttonRes != 0) open.setText(buttonRes);
            open.setOnClickListener(v -> {
                if (url != null && !url.isEmpty()) Tools.openURL(requireActivity(), url);
            });
            open.setVisibility(url == null || url.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }
}
