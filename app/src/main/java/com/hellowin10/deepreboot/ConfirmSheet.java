package com.hellowin10.deepreboot;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.slider.Slider;
import com.google.android.material.textview.MaterialTextView;

/** Material 3 modal bottom sheet with a slide-to-confirm control. */
final class ConfirmSheet {

    private ConfirmSheet() {
    }

    static BottomSheetDialog show(final Activity activity, String question, String description,
                                  int iconRes, boolean destructive, final Runnable onConfirm) {
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View content = activity.getLayoutInflater().inflate(R.layout.sheet_confirm, null);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);

        FrameLayout iconFrame = content.findViewById(R.id.confirmIconFrame);
        ImageView icon = content.findViewById(R.id.confirmIcon);
        MaterialTextView title = content.findViewById(R.id.confirmTitle);
        MaterialTextView descriptionView = content.findViewById(R.id.confirmDescription);
        final MaterialTextView sliderHint = content.findViewById(R.id.sliderHint);
        final Slider slider = content.findViewById(R.id.confirmSlider);
        MaterialButton cancel = content.findViewById(R.id.btnCancel);

        iconFrame.setBackgroundResource(destructive
                ? R.drawable.bg_icon_error
                : R.drawable.bg_icon_primary);
        int iconTint = MaterialColors.getColor(iconFrame, destructive
                ? com.google.android.material.R.attr.colorOnErrorContainer
                : com.google.android.material.R.attr.colorOnPrimaryContainer);
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(iconTint));
        icon.setImageResource(iconRes);

        title.setText(question);
        descriptionView.setText(description);
        sliderHint.setText(R.string.slide_to_confirm);

        int accent = MaterialColors.getColor(slider, destructive
                ? com.google.android.material.R.attr.colorError
                : com.google.android.material.R.attr.colorPrimary);
        ColorStateList accentList = ColorStateList.valueOf(accent);
        slider.setTrackTintList(accentList);
        slider.setThumbTintList(accentList);
        slider.setHaloTintList(ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(accent, 0x33)));
        sliderHint.setTextColor(accent);

        slider.addOnChangeListener(new Slider.OnChangeListener() {
            @Override
            public void onValueChange(@NonNull Slider s, float value, boolean fromUser) {
                if (value >= 99f) {
                    sliderHint.setText(R.string.slide_release_to_confirm);
                } else {
                    sliderHint.setText(R.string.slide_to_confirm);
                }
            }
        });

        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider s) {
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider s) {
                if (s.getValue() >= 99f) {
                    dialog.dismiss();
                    onConfirm.run();
                } else {
                    s.setValue(0f);
                    sliderHint.setText(R.string.slide_confirm_hint);
                }
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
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
        return dialog;
    }
}
