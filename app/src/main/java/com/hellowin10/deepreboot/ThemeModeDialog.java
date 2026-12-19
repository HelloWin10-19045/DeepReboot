package com.hellowin10.deepreboot;

import android.content.Context;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Compact Material 3 dialog for choosing the light/dark mode. */
final class ThemeModeDialog {

    interface Listener {
        void onSelected(String mode);
    }

    private ThemeModeDialog() {
    }

    static void show(Context context, String currentMode, final Listener listener) {
        final String[] modes = {
                ThemeManager.MODE_SYSTEM,
                ThemeManager.MODE_LIGHT,
                ThemeManager.MODE_DARK
        };
        CharSequence[] labels = {
                context.getString(R.string.appearance_system),
                context.getString(R.string.appearance_light),
                context.getString(R.string.appearance_dark)
        };
        int checked = 0;
        if (ThemeManager.MODE_LIGHT.equals(currentMode)) {
            checked = 1;
        } else if (ThemeManager.MODE_DARK.equals(currentMode)) {
            checked = 2;
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.appearance)
                .setSingleChoiceItems(labels, checked,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                dialog.dismiss();
                                if (which >= 0 && which < modes.length) {
                                    listener.onSelected(modes[which]);
                                }
                            }
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
