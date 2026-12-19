package com.hellowin10.deepreboot;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;

public class SettingsActivity extends AppCompatActivity {

    private MaterialCardView dynamicCard;
    private MaterialSwitch dynamicSwitch;
    private MaterialCardView appearanceCard;
    private TextView appearanceValue;
    private MaterialCardView aboutCard;
    private TextView versionValue;
    private View githubRow;
    private TextView githubUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        ThemeManager.applyColors(this);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.settingsToolbar);
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        dynamicCard = findViewById(R.id.dynamicCard);
        dynamicSwitch = findViewById(R.id.dynamicSwitch);
        appearanceCard = findViewById(R.id.appearanceCard);
        appearanceValue = findViewById(R.id.appearanceValue);
        aboutCard = findViewById(R.id.aboutCard);
        versionValue = findViewById(R.id.versionValue);
        githubRow = findViewById(R.id.githubRow);
        githubUrl = findViewById(R.id.githubUrl);

        setupDynamicColor();
        bindAppearance();
        bindVersion();
        bindGithub();
    }

    private void setupDynamicColor() {
        boolean supported = Build.VERSION.SDK_INT >= 31
                && ThemeManager.isDynamicAvailable();
        if (!supported) {
            ThemeManager.setDynamicEnabled(this, false);
            dynamicCard.setVisibility(View.GONE);
            return;
        }

        dynamicCard.setVisibility(View.VISIBLE);
        dynamicSwitch.setEnabled(true);
        dynamicSwitch.setChecked(ThemeManager.isDynamicEnabled(this));
        dynamicSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        ThemeManager.setDynamicEnabled(SettingsActivity.this, isChecked);
                        recreate();
                    }
                });
    }

    private void bindVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            String versionName = info.versionName != null
                    ? info.versionName
                    : getString(R.string.version_unknown);
            versionValue.setText(getString(R.string.version_format, versionName));
        } catch (PackageManager.NameNotFoundException e) {
            versionValue.setText(R.string.version_unknown);
        }
    }

    private void bindAppearance() {
        appearanceValue.setText(appearanceLabel(ThemeManager.getThemeMode(this)));
        appearanceCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppearanceDialog();
            }
        });
    }

    private int appearanceLabel(String mode) {
        if (ThemeManager.MODE_LIGHT.equals(mode)) {
            return R.string.appearance_light;
        }
        if (ThemeManager.MODE_DARK.equals(mode)) {
            return R.string.appearance_dark;
        }
        return R.string.appearance_system;
    }

    private void showAppearanceDialog() {
        ThemeModeDialog.show(this, ThemeManager.getThemeMode(this),
                new ThemeModeDialog.Listener() {
                    @Override
                    public void onSelected(String mode) {
                        ThemeManager.setThemeMode(SettingsActivity.this, mode);
                        appearanceValue.setText(appearanceLabel(mode));
                        int nightMode = ThemeManager.nightModeFor(mode);
                        if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
                            AppCompatDelegate.setDefaultNightMode(nightMode);
                        }
                    }
                });
    }

    private void bindGithub() {
        View.OnClickListener openLink = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGithub();
            }
        };
        githubRow.setOnClickListener(openLink);
        githubUrl.setOnClickListener(openLink);
    }

    private void openGithub() {
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse(getString(R.string.github_url)));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Snackbar.make(aboutCard, R.string.github_open_failed,
                    Snackbar.LENGTH_SHORT).show();
        }
    }
}
