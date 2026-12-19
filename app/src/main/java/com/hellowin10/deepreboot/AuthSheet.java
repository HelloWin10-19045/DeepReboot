package com.hellowin10.deepreboot;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textview.MaterialTextView;

import androidx.core.content.ContextCompat;

/** Material 3 bottom sheet for choosing Root or Shizuku authorization. */
final class AuthSheet {

    private AuthSheet() {
    }

    static void show(final Activity activity,
                     boolean rootGranted,
                     boolean shizukuRunning,
                     boolean shizukuGranted,
                     final Runnable requestRoot,
                     final Runnable requestShizuku) {
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View content = activity.getLayoutInflater().inflate(R.layout.sheet_auth, null);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);

        MaterialCardView rootRow = content.findViewById(R.id.authRootRow);
        MaterialCardView shizukuRow = content.findViewById(R.id.authShizukuRow);
        TextView rootState = content.findViewById(R.id.authRootState);
        TextView shizukuState = content.findViewById(R.id.authShizukuState);
        MaterialTextView shizukuDesc = content.findViewById(R.id.authShizukuDesc);
        MaterialButton close = content.findViewById(R.id.btnAuthClose);

        int ok = ContextCompat.getColor(activity, R.color.root_ok);
        int normal = MaterialColors.getColor(rootState,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        int warn = ContextCompat.getColor(activity, R.color.root_error);

        rootState.setText(rootGranted
                ? R.string.auth_state_granted
                : R.string.auth_state_denied);
        rootState.setTextColor(rootGranted ? ok : normal);

        if (shizukuGranted) {
            shizukuState.setText(R.string.auth_state_granted);
            shizukuState.setTextColor(ok);
            shizukuDesc.setText(R.string.auth_shizuku_desc);
        } else if (shizukuRunning) {
            shizukuState.setText(R.string.auth_state_denied);
            shizukuState.setTextColor(warn);
            shizukuDesc.setText(R.string.auth_shizuku_desc);
        } else {
            shizukuState.setText(R.string.auth_state_unavailable);
            shizukuState.setTextColor(normal);
            shizukuDesc.setText(R.string.auth_shizuku_hint);
        }

        rootRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                requestRoot.run();
            }
        });

        shizukuRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                requestShizuku.run();
            }
        });

        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.setOnShowListener(d -> {
            FrameLayout sheet = dialog.findViewById(
                    com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        dialog.show();
    }
}
