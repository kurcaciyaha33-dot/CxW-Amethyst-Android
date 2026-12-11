package net.kdt.pojavlaunch.fragments;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

/** Skins page: active account preview (face) + account info + change account. */
public class CxwSkinsFragment extends Fragment {
    public static final String TAG = "CXW_SKINS";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public CxwSkinsFragment() {
        super(R.layout.fragment_cxw_skins);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ImageView face = view.findViewById(R.id.cxw_skins_face);
        TextView noFace = view.findViewById(R.id.cxw_skins_no_face);
        TextView info = view.findViewById(R.id.cxw_skins_info);
        Button change = view.findViewById(R.id.cxw_skins_change);
        change.setOnClickListener(v -> Tools.swapFragment(
                requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null));

        MinecraftAccount account = PojavProfile.getCurrentProfileContent(requireContext(), null);
        if (account == null) {
            face.setVisibility(View.GONE);
            noFace.setVisibility(View.VISIBLE);
            return;
        }
        info.setText(account.username + " · " + account.getAccountType() + "\nUUID: " + account.profileId);
        Bitmap bitmap = account.getSkinFace();
        if (bitmap != null) {
            face.setImageBitmap(bitmap);
        } else {
            noFace.setVisibility(View.VISIBLE);
            // Fetch the face once (online accounts), then refresh the preview.
            PojavApplication.sExecutorService.execute(() -> {
                account.updateSkinFace();
                Bitmap refreshed = account.getSkinFace();
                MAIN.post(() -> {
                    if (refreshed != null && face != null) {
                        face.setImageBitmap(refreshed);
                        noFace.setVisibility(View.GONE);
                    }
                });
            });
        }
    }
}
