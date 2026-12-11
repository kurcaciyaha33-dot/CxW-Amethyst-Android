package net.kdt.pojavlaunch.fragments;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import java.io.File;
import java.util.List;

/** Accounts tab (desktop Settings > Accounts equivalent): list, activate, delete, add. */
public class CxwAccountsFragment extends Fragment {

    private LinearLayout rowsLayout;

    public CxwAccountsFragment() {
        super(R.layout.fragment_cxw_accounts);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        rowsLayout = view.findViewById(R.id.cxw_accounts_rows);
        Button add = view.findViewById(R.id.cxw_accounts_add);
        add.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null));
        rebuild();
    }

    @Override
    public void onResume() {
        super.onResume();
        rebuild();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void rebuild() {
        if (rowsLayout == null) return;
        rowsLayout.removeAllViews();
        List<MinecraftAccount> accounts = PojavProfile.getAllProfiles();
        String activeName = PojavProfile.getCurrentProfileName(requireContext());
        for (MinecraftAccount account : accounts) {
            rowsLayout.addView(buildRow(account, account.username.equals(activeName)));
        }
        if (accounts.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.no_saved_accounts);
            empty.setTextColor(getResources().getColor(R.color.cxw_subtle));
            empty.setTextSize(14);
            rowsLayout.addView(empty);
        }
    }

    private View buildRow(MinecraftAccount account, boolean isActive) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.cxw_card);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(8);
        row.setLayoutParams(rowParams);
        row.setMinimumHeight(dp(56));

        ImageView face = new ImageView(requireContext());
        Bitmap bitmap = account.getSkinFace();
        face.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        if (bitmap != null) {
            face.setImageBitmap(bitmap);
        } else {
            face.setImageResource(android.R.drawable.ic_menu_myplaces);
        }
        row.addView(face);

        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = dp(12);
        texts.setLayoutParams(textParams);
        TextView name = new TextView(requireContext());
        name.setText(account.username);
        name.setTextColor(getResources().getColor(R.color.cxw_text));
        name.setTextSize(15);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        texts.addView(name);
        TextView type = new TextView(requireContext());
        type.setText(account.getAccountType());
        type.setTextColor(getResources().getColor(R.color.cxw_subtle));
        type.setTextSize(14);
        texts.addView(type);
        row.addView(texts);

        if (isActive) {
            TextView active = new TextView(requireContext());
            active.setText(R.string.cxw_accounts_active);
            active.setTextColor(getResources().getColor(R.color.cxw_green_light));
            active.setTextSize(14);
            active.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            row.addView(active);
        } else {
            Button activate = new Button(requireContext(), null, R.style.Widget_CxW_Button_Ghost);
            activate.setText(R.string.cxw_accounts_activate);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(130), dp(48));
            activate.setLayoutParams(params);
            activate.setOnClickListener(v -> {
                PojavProfile.setCurrentProfile(requireContext(), account.username);
                requireActivity().recreate();
            });
            row.addView(activate);
        }

        Button delete = new Button(requireContext(), null, R.style.Widget_CxW_Button_Danger);
        delete.setText(R.string.global_delete);
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(dp(96), dp(48));
        deleteParams.leftMargin = dp(8);
        delete.setLayoutParams(deleteParams);
        delete.setOnClickListener(v -> confirmDelete(account, isActive));
        row.addView(delete);
        return row;
    }

    private void confirmDelete(MinecraftAccount account, boolean isActive) {
        new AlertDialog.Builder(requireContext(), R.style.CxwAlertDialog)
                .setTitle(R.string.global_delete)
                .setMessage(getString(R.string.cxw_accounts_delete_body, account.username))
                .setPositiveButton(R.string.global_delete, (dialog, which) -> {
                    new File(Tools.DIR_ACCOUNT_NEW, account.username + ".json").delete();
                    if (isActive) {
                        List<String> remaining = PojavProfile.getAllProfilesList();
                        PojavProfile.setCurrentProfile(requireContext(),
                                remaining.isEmpty() ? null : remaining.get(0));
                    }
                    rebuild();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
