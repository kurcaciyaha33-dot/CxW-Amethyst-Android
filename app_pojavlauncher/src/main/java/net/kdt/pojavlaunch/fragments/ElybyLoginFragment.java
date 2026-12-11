package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;

/** Ely.by login form; authentication runs in mcAccountSpinner via ELYBY_LOGIN_TODO (desktop parity). */
public class ElybyLoginFragment extends Fragment {
    public static final String TAG = "ELYBY_LOGIN_FRAGMENT";

    private EditText mUsernameEditText;
    private EditText mPasswordEditText;

    public ElybyLoginFragment() {
        super(R.layout.fragment_elyby_login);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mUsernameEditText = view.findViewById(R.id.elyby_edit_username);
        mPasswordEditText = view.findViewById(R.id.elyby_edit_password);
        view.findViewById(R.id.elyby_login_button).setOnClickListener(v -> {
            String username = mUsernameEditText.getText().toString().trim();
            String password = mPasswordEditText.getText().toString();
            if (username.isEmpty() || password.isEmpty()) {
                Tools.dialog(v.getContext(), getString(R.string.cxw_elyby_login_label),
                        getString(R.string.cxw_elyby_empty_fields));
                return;
            }
            ExtraCore.setValue(ExtraConstants.ELYBY_LOGIN_TODO, new String[]{username, password});
            Tools.swapFragment(requireActivity(), MainMenuFragment.class, MainMenuFragment.TAG, null);
        });
    }
}
