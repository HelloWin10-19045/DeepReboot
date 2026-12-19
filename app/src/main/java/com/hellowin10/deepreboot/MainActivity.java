package com.hellowin10.deepreboot;

import android.content.Intent;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity {

    private static final int ROOT_TIMEOUT_MS = 30000;
    private static final int COMMAND_TIMEOUT_MS = 25000;
    private static final int FALLBACK_TIMEOUT_MS = 10000;
    private static final int SHIZUKU_REQUEST_CODE = 2001;
    private static final int SHIZUKU_PERMISSION_TIMEOUT_MS = 30000;
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final String STATE_ROOT_GRANTED = "root_granted";
    private static final String STATE_AUTO_ATTEMPTED = "auto_attempted";
    private static final String STATE_AUTO_FAILED = "auto_failed";
    private static final int SHIZUKU_BIND_RETRY_MAX = 5;
    private static final long SHIZUKU_BIND_RETRY_DELAY_MS = 250L;

    private static final RebootAction ACTION_SYSTEM = new RebootAction(
            R.string.reboot_system, R.string.reboot_system_desc,
            R.drawable.ic_restart, "reboot", "system", false);
    private static final RebootAction ACTION_RECOVERY = new RebootAction(
            R.string.reboot_recovery, R.string.reboot_recovery_desc,
            R.drawable.ic_recovery, "reboot recovery", "recovery", false);
    private static final RebootAction ACTION_FASTBOOTD = new RebootAction(
            R.string.reboot_fastbootd, R.string.reboot_fastbootd_desc,
            R.drawable.ic_fastbootd, "reboot fastboot", "fastbootd", false);
    private static final RebootAction ACTION_BOOTLOADER = new RebootAction(
            R.string.reboot_bootloader, R.string.reboot_bootloader_desc,
            R.drawable.ic_bootloader, "reboot bootloader", "bootloader", false);
    private static final RebootAction ACTION_EDL = new RebootAction(
            R.string.reboot_edl, R.string.reboot_edl_desc,
            R.drawable.ic_edl, "reboot edl", "edl", false);
    private static final RebootAction ACTION_POWER_OFF = new RebootAction(
            R.string.power_off, R.string.power_off_desc,
            R.drawable.ic_power, "reboot -p", "poweroff", false);

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private MaterialCardView authCard;
    private MaterialTextView authTitle;
    private TextView rootAuthStatus;
    private TextView shizukuAuthStatus;
    private MaterialButton btnAuth;

    private MaterialCardView cardSystem;
    private MaterialCardView cardRecovery;
    private MaterialCardView cardFastbootd;
    private MaterialCardView cardBootloader;
    private MaterialCardView cardEdl;
    private MaterialCardView cardPowerOff;

    private FrameLayout fastbootdIconFrame;
    private ImageView fastbootdIcon;
    private TextView fastbootdTitle;
    private TextView fastbootdDesc;

    private boolean rootGranted;
    private boolean shizukuGranted;
    private boolean shizukuRunning;
    private boolean rootAuthInFlight;
    private boolean shizukuAuthInFlight;
    private boolean executing;
    private BottomSheetDialog activeConfirmDialog;
    private boolean fastbootdDetected;
    private boolean fastbootdSupported;
    private boolean autoAuthAttempted;
    private boolean autoAuthInProgress;
    private boolean autoAuthFailed;
    private int shizukuBindRetries;

    private boolean appliedDynamic;

    private final Shizuku.OnBinderReceivedListener binderReceived =
            new Shizuku.OnBinderReceivedListener() {
                @Override
                public void onBinderReceived() {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            updateShizukuStatus();
                        }
                    });
                }
            };

    private final Shizuku.OnBinderDeadListener binderDead =
            new Shizuku.OnBinderDeadListener() {
                @Override
                public void onBinderDead() {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            boolean wasAuthenticating = shizukuAuthInFlight;
                            shizukuAuthInFlight = false;
                            updateShizukuStatus();
                            if (autoAuthInProgress && wasAuthenticating) {
                                finishAutoAuth();
                            }
                            updateInteraction();
                        }
                    });
                }
            };

    private final Shizuku.OnRequestPermissionResultListener permissionResult =
            new Shizuku.OnRequestPermissionResultListener() {
                @Override
                public void onRequestPermissionResult(int requestCode, int grantResult) {
                    if (requestCode != SHIZUKU_REQUEST_CODE) {
                        return;
                    }
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            handleShizukuPermissionResult(grantResult);
                        }
                    });
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        appliedDynamic = ThemeManager.isDynamicEnabled(this);
        super.onCreate(savedInstanceState);
        ThemeManager.applyColors(this);
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            rootGranted = savedInstanceState.getBoolean(STATE_ROOT_GRANTED, false);
            autoAuthAttempted = savedInstanceState.getBoolean(STATE_AUTO_ATTEMPTED, false);
            autoAuthFailed = savedInstanceState.getBoolean(STATE_AUTO_FAILED, false);
        }

        bindViews();
        setupToolbar();
        setupActions();

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceived);
            Shizuku.addBinderDeadListener(binderDead);
            Shizuku.addRequestPermissionResultListener(permissionResult);
        } catch (Throwable ignored) {
        }

        updateShizukuStatus();
        updateAuthUi();
        updateInteraction();
        detectFastbootd();

        if (!autoAuthAttempted && !rootGranted) {
            autoAuthAttempted = true;
            autoAuthInProgress = true;
            autoAuthFailed = false;
            updateAuthUi();
            updateInteraction();
            ui.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed() || !autoAuthInProgress) {
                        return;
                    }
                    if (!hasWindowFocus()) {
                        ui.postDelayed(this, 250L);
                        return;
                    }
                    beginAutoRootAuth();
                }
            }, 400L);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedDynamic != ThemeManager.isDynamicEnabled(this)) {
            recreate();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ROOT_GRANTED, rootGranted);
        outState.putBoolean(STATE_AUTO_ATTEMPTED, autoAuthAttempted);
        outState.putBoolean(STATE_AUTO_FAILED, autoAuthFailed);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SHIZUKU_REQUEST_CODE) {
            int result = grantResults != null && grantResults.length > 0
                    ? grantResults[0]
                    : PackageManager.PERMISSION_DENIED;
            handleShizukuPermissionResult(result);
        }
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceived);
            Shizuku.removeBinderDeadListener(binderDead);
            Shizuku.removeRequestPermissionResultListener(permissionResult);
        } catch (Throwable ignored) {
        }
        ui.removeCallbacksAndMessages(null);
        if (activeConfirmDialog != null) {
            activeConfirmDialog.dismiss();
            activeConfirmDialog = null;
        }
        worker.shutdownNow();
        super.onDestroy();
    }

    private void bindViews() {
        authCard = findViewById(R.id.authCard);
        authTitle = findViewById(R.id.authTitle);
        rootAuthStatus = findViewById(R.id.rootAuthStatus);
        shizukuAuthStatus = findViewById(R.id.shizukuAuthStatus);
        btnAuth = findViewById(R.id.btnAuth);

        cardSystem = findViewById(R.id.cardSystem);
        cardRecovery = findViewById(R.id.cardRecovery);
        cardFastbootd = findViewById(R.id.cardFastbootd);
        cardBootloader = findViewById(R.id.cardBootloader);
        cardEdl = findViewById(R.id.cardEdl);
        cardPowerOff = findViewById(R.id.cardPowerOff);

        fastbootdIconFrame = findViewById(R.id.fastbootdIconFrame);
        fastbootdIcon = findViewById(R.id.fastbootdIcon);
        fastbootdTitle = findViewById(R.id.fastbootdTitle);
        fastbootdDesc = findViewById(R.id.fastbootdDesc);
    }

    private void setupToolbar() {
        MaterialToolbar toolbar = findViewById(R.id.topAppBar);
        toolbar.inflateMenu(R.menu.menu_main);
        toolbar.setOnMenuItemClickListener(new Toolbar.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == R.id.action_settings) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                    return true;
                }
                return false;
            }
        });

        MenuItem settings = toolbar.getMenu().findItem(R.id.action_settings);
        if (settings != null) {
            Drawable icon = settings.getIcon();
            if (icon != null) {
                Drawable tinted = DrawableCompat.wrap(icon).mutate();
                DrawableCompat.setTint(tinted, MaterialColors.getColor(
                        toolbar,
                        com.google.android.material.R.attr.colorOnSurfaceVariant));
                settings.setIcon(tinted);
            }
        }
    }

    private void setupActions() {
        cardSystem.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirm(ACTION_SYSTEM);
            }
        });
        cardRecovery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirm(ACTION_RECOVERY);
            }
        });
        cardFastbootd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (fastbootdSupported) {
                    showConfirm(ACTION_FASTBOOTD);
                }
            }
        });
        cardBootloader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirm(ACTION_BOOTLOADER);
            }
        });
        cardEdl.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirm(ACTION_EDL);
            }
        });
        cardPowerOff.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConfirm(ACTION_POWER_OFF);
            }
        });

        btnAuth.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAuthSheet();
            }
        });
        rootAuthStatus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAuthSheet();
            }
        });
        shizukuAuthStatus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAuthSheet();
            }
        });
    }

    // ------------------------------------------------------------- auth

    private void showAuthSheet() {
        if (isBusy()) {
            return;
        }
        AuthSheet.show(this, rootGranted, shizukuRunning, shizukuGranted,
                new Runnable() {
                    @Override
                    public void run() {
                        requestRootAuth();
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        requestShizukuAuth();
                    }
                });
    }

    private void beginAutoRootAuth() {
        if (!autoAuthInProgress) {
            return;
        }
        shizukuBindRetries = 0;
        rootAuthInFlight = true;
        updateAuthUi();
        updateInteraction();
        performRootAuth(true);
    }

    private void requestRootAuth() {
        if (isBusy()) {
            return;
        }
        autoAuthFailed = false;
        rootAuthInFlight = true;
        updateAuthUi();
        updateInteraction();
        performRootAuth(false);
    }

    private void performRootAuth(final boolean automatic) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                final RootShell.Result result = RootShell.requestRoot(ROOT_TIMEOUT_MS);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        rootAuthInFlight = false;
                        rootGranted = result.granted;

                        if (automatic) {
                            if (!autoAuthInProgress) {
                                return;
                            }
                            updateAuthUi();
                            updateInteraction();
                            startAutoShizuku();
                            return;
                        }

                        autoAuthFailed = false;
                        updateAuthUi();
                        updateInteraction();
                        Snackbar.make(authCard,
                                rootGranted ? R.string.auth_root_ok : R.string.auth_root_denied,
                                Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void startAutoShizuku() {
        if (!autoAuthInProgress) {
            return;
        }
        updateShizukuStatus();
        if (shizukuGranted) {
            finishAutoAuth();
            return;
        }

        boolean running;
        try {
            running = Shizuku.pingBinder();
        } catch (Throwable e) {
            running = false;
        }

        if (!running) {
            if (shizukuBindRetries < SHIZUKU_BIND_RETRY_MAX) {
                shizukuBindRetries++;
                ui.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (autoAuthInProgress && !isFinishing() && !isDestroyed()) {
                            startAutoShizuku();
                        }
                    }
                }, SHIZUKU_BIND_RETRY_DELAY_MS);
                return;
            }
            finishAutoAuth();
            return;
        }

        performShizukuAuth(true);
    }

    private void requestShizukuAuth() {
        if (isBusy()) {
            return;
        }
        autoAuthFailed = false;
        performShizukuAuth(false);
    }

    private void performShizukuAuth(final boolean automatic) {
        boolean running;
        try {
            running = Shizuku.pingBinder();
        } catch (Throwable e) {
            running = false;
        }

        if (!running) {
            shizukuRunning = false;
            shizukuGranted = false;
            if (automatic) {
                finishAutoAuth();
                return;
            }
            updateAuthUi();
            updateInteraction();
            Snackbar.make(authCard, R.string.auth_shizuku_unavailable,
                    Snackbar.LENGTH_LONG).show();
            openShizukuApp();
            return;
        }

        try {
            if (Shizuku.isPreV11()
                    || Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                shizukuRunning = true;
                shizukuGranted = true;
                if (automatic) {
                    finishAutoAuth();
                    return;
                }
                updateAuthUi();
                updateInteraction();
                Snackbar.make(authCard, R.string.auth_shizuku_ok,
                        Snackbar.LENGTH_SHORT).show();
                return;
            }

            shizukuAuthInFlight = true;
            updateAuthUi();
            updateInteraction();
            Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
            if (automatic) {
                ui.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (autoAuthInProgress && shizukuAuthInFlight
                                && !isFinishing() && !isDestroyed()) {
                            shizukuAuthInFlight = false;
                            finishAutoAuth();
                        }
                    }
                }, SHIZUKU_PERMISSION_TIMEOUT_MS);
            }
        } catch (Throwable e) {
            shizukuAuthInFlight = false;
            updateShizukuStatus();
            if (automatic) {
                finishAutoAuth();
                return;
            }
            updateInteraction();
            Snackbar.make(authCard, R.string.auth_shizuku_denied,
                    Snackbar.LENGTH_SHORT).show();
        }
    }

    private void handleShizukuPermissionResult(int grantResult) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (!shizukuAuthInFlight) {
            return;
        }
        shizukuAuthInFlight = false;
        updateShizukuStatus();

        if (autoAuthInProgress) {
            finishAutoAuth();
            return;
        }

        updateAuthUi();
        updateInteraction();
        Snackbar.make(authCard,
                grantResult == PackageManager.PERMISSION_GRANTED
                        ? R.string.auth_shizuku_ok
                        : R.string.auth_shizuku_denied,
                Snackbar.LENGTH_SHORT).show();
    }

    private void finishAutoAuth() {
        if (!autoAuthInProgress) {
            return;
        }
        autoAuthInProgress = false;
        rootAuthInFlight = false;
        shizukuAuthInFlight = false;

        updateShizukuStatus();

        if (!rootGranted && !shizukuGranted) {
            autoAuthFailed = true;
            updateAuthUi();
            updateInteraction();
            Snackbar.make(authCard, R.string.auth_failed_message,
                    Snackbar.LENGTH_LONG).show();
        } else {
            autoAuthFailed = false;
            updateAuthUi();
            updateInteraction();
        }
    }

    private void updateShizukuStatus() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        boolean running = false;
        boolean granted = false;
        try {
            running = Shizuku.pingBinder();
            if (running) {
                granted = Shizuku.isPreV11()
                        || Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable ignored) {
            running = false;
            granted = false;
        }
        shizukuRunning = running;
        shizukuGranted = granted;
        updateAuthUi();
        updateInteraction();
    }

    private void updateAuthUi() {
        boolean any = rootGranted || shizukuGranted;
        int ok = ContextCompat.getColor(this, R.color.root_ok);
        int warn = ContextCompat.getColor(this, R.color.root_warn);
        int normal = MaterialColors.getColor(authTitle,
                com.google.android.material.R.attr.colorOnSurfaceVariant);

        if (rootGranted) {
            rootAuthStatus.setText(R.string.auth_root_yes);
            rootAuthStatus.setTextColor(ok);
        } else if (rootAuthInFlight) {
            rootAuthStatus.setText(R.string.auth_root_checking);
            rootAuthStatus.setTextColor(warn);
        } else {
            rootAuthStatus.setText(R.string.auth_root_no);
            rootAuthStatus.setTextColor(normal);
        }

        if (shizukuGranted) {
            shizukuAuthStatus.setText(R.string.auth_shizuku_yes);
            shizukuAuthStatus.setTextColor(ok);
        } else if (shizukuAuthInFlight) {
            shizukuAuthStatus.setText(R.string.auth_shizuku_checking);
            shizukuAuthStatus.setTextColor(warn);
        } else if (shizukuRunning) {
            shizukuAuthStatus.setText(R.string.auth_shizuku_no);
            shizukuAuthStatus.setTextColor(warn);
        } else {
            shizukuAuthStatus.setText(R.string.auth_shizuku_not_running);
            shizukuAuthStatus.setTextColor(normal);
        }

        if (any) {
            authTitle.setText(R.string.auth_granted);
            authTitle.setTextColor(MaterialColors.getColor(authTitle,
                    com.google.android.material.R.attr.colorOnSurface));
        } else if (autoAuthInProgress || rootAuthInFlight || shizukuAuthInFlight) {
            authTitle.setText(R.string.auth_requesting);
            authTitle.setTextColor(MaterialColors.getColor(authTitle,
                    com.google.android.material.R.attr.colorOnSurface));
        } else if (autoAuthFailed) {
            authTitle.setText(R.string.auth_failed);
            authTitle.setTextColor(ContextCompat.getColor(this, R.color.root_error));
        } else {
            authTitle.setText(R.string.auth_none);
            authTitle.setTextColor(MaterialColors.getColor(authTitle,
                    com.google.android.material.R.attr.colorOnSurface));
        }

        btnAuth.setText(any ? R.string.auth_retry : R.string.auth_go);
    }

    private void openShizukuApp() {
        try {
            Intent intent = getPackageManager()
                    .getLaunchIntentForPackage(SHIZUKU_PACKAGE);
            if (intent != null) {
                startActivity(intent);
            } else {
                Snackbar.make(authCard, R.string.auth_shizuku_not_installed,
                        Snackbar.LENGTH_LONG).show();
            }
        } catch (Throwable e) {
            Snackbar.make(authCard, R.string.auth_shizuku_not_installed,
                    Snackbar.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------ actions

    private void showConfirm(final RebootAction action) {
        if (isBusy()) {
            return;
        }
        if (!rootGranted && !shizukuGranted) {
            showAuthSheet();
            return;
        }
        if (action == ACTION_FASTBOOTD && !fastbootdSupported) {
            return;
        }

        String question = getString(R.string.confirm_question, getString(action.titleRes));

        // Only one confirmation can exist. If a second card receives a
        // multi-touch tap, dismiss the old sheet before showing the new one.
        if (activeConfirmDialog != null) {
            activeConfirmDialog.dismiss();
            activeConfirmDialog = null;
        }
        final BottomSheetDialog dialog = ConfirmSheet.show(this, question,
                getString(action.descRes), action.iconRes, action.destructive,
                new Runnable() {
                    @Override
                    public void run() {
                        runAction(action);
                    }
                });
        activeConfirmDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (activeConfirmDialog == dialog) {
                    activeConfirmDialog = null;
                }
            }
        });
    }

    private void runAction(final RebootAction action) {
        if (isBusy()) {
            return;
        }
        if (!rootGranted && !shizukuGranted) {
            showAuthSheet();
            return;
        }

        final boolean useRoot = rootGranted;
        final boolean useShizuku = shizukuGranted;
        executing = true;
        updateInteraction();

        worker.execute(new Runnable() {
            @Override
            public void run() {
                Execution execution = executeCommand(action.command, useRoot, useShizuku);

                if (execution.chosen != null && execution.chosen.code != 0
                        && !execution.chosen.timedOut && !execution.chosen.denied) {
                    String fallback = fallbackFor(action.mode);
                    if (fallback != null) {
                        Execution alternate = executeCommand(fallback,
                                useRoot && !execution.rootLost,
                                useShizuku && !execution.shizukuLost);
                        execution.rootLost |= alternate.rootLost;
                        execution.shizukuLost |= alternate.shizukuLost;
                        if (alternate.chosen != null && alternate.chosen.code == 0) {
                            execution.chosen = alternate.chosen;
                        }
                    }
                }

                final Execution finalExecution = execution;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        executing = false;
                        if (finalExecution.rootLost) {
                            rootGranted = false;
                        }
                        if (finalExecution.shizukuLost) {
                            shizukuGranted = false;
                        }
                        if (finalExecution.chosen != null
                                && finalExecution.chosen.code == 0) {
                            if ("shizuku".equals(finalExecution.chosen.suPath)) {
                                shizukuGranted = true;
                            } else {
                                rootGranted = true;
                            }
                        } else {
                            Snackbar.make(authCard, R.string.command_failed,
                                    Snackbar.LENGTH_LONG).show();
                        }
                        updateAuthUi();
                        updateInteraction();
                    }
                });
            }
        });
    }

    private Execution executeCommand(String command, boolean useRoot, boolean useShizuku) {
        Execution execution = new Execution();
        RootShell.Result rootResult = null;
        RootShell.Result shizukuResult = null;

        if (useRoot) {
            rootResult = RootShell.execute(command, null, COMMAND_TIMEOUT_MS);
            if (rootResult.denied || rootResult.notFound) {
                execution.rootLost = true;
            }
            if (rootResult.code == 0) {
                execution.chosen = rootResult;
                return execution;
            }
        }

        if (useShizuku) {
            shizukuResult = ShizukuRunner.execute(command, COMMAND_TIMEOUT_MS);
            if (shizukuResult.denied) {
                execution.shizukuLost = true;
            }
            if (shizukuResult.code == 0) {
                execution.chosen = shizukuResult;
                return execution;
            }
        }

        execution.chosen = rootResult != null ? rootResult : shizukuResult;
        return execution;
    }

    private String fallbackFor(String mode) {
        if ("bootloader".equals(mode)) {
            return "setprop sys.powerctl reboot,bootloader";
        }
        if ("fastbootd".equals(mode)) {
            return "setprop sys.powerctl reboot,fastboot";
        }
        if ("edl".equals(mode)) {
            return "setprop sys.powerctl reboot,edl";
        }
        return null;
    }

    private boolean isBusy() {
        return executing || rootAuthInFlight || shizukuAuthInFlight || autoAuthInProgress;
    }

    private void updateInteraction() {
        boolean busy = isBusy();

        setCardState(cardSystem, !busy, 1f);
        setCardState(cardRecovery, !busy, 1f);
        setCardState(cardBootloader, !busy, 1f);
        setCardState(cardEdl, !busy, 1f);
        setCardState(cardPowerOff, !busy, 1f);

        if (fastbootdDetected && !fastbootdSupported) {
            setCardState(cardFastbootd, false, 0.38f);
        } else {
            setCardState(cardFastbootd, !busy && fastbootdSupported,
                    fastbootdSupported ? (busy ? 0.55f : 1f) : 0.55f);
        }

        btnAuth.setEnabled(!busy);
        btnAuth.setAlpha(busy ? 0.55f : 1f);
    }

    private void setCardState(MaterialCardView card, boolean enabled, float alpha) {
        card.setEnabled(enabled);
        card.setAlpha(alpha);
    }

    // ------------------------------------------------------------ fastbootd

    private void detectFastbootd() {
        fastbootdDesc.setText(R.string.reboot_fastbootd_detecting);
        cardFastbootd.setEnabled(false);
        cardFastbootd.setAlpha(0.55f);

        worker.execute(new Runnable() {
            @Override
            public void run() {
                final boolean supported = DeviceSupport.supportsFastbootd();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        applyFastbootdSupport(supported);
                    }
                });
            }
        });
    }

    private void applyFastbootdSupport(boolean supported) {
        fastbootdDetected = true;
        fastbootdSupported = supported;

        int onSurface = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorOnSurface);
        int onSurfaceVariant = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        int onPrimaryContainer = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorOnPrimaryContainer);
        int primaryContainer = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorPrimaryContainer);
        int surfaceVariant = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorSurfaceVariant);
        int outline = MaterialColors.getColor(fastbootdTitle,
                com.google.android.material.R.attr.colorOutline);

        if (supported) {
            fastbootdDesc.setText(R.string.reboot_fastbootd_desc);
            fastbootdTitle.setTextColor(onSurface);
            fastbootdDesc.setTextColor(onSurfaceVariant);
            fastbootdIcon.setImageTintList(ColorStateList.valueOf(onPrimaryContainer));
            ViewCompat.setBackgroundTintList(fastbootdIconFrame,
                    ColorStateList.valueOf(primaryContainer));
        } else {
            fastbootdDesc.setText(R.string.reboot_fastbootd_unsupported);
            fastbootdTitle.setTextColor(outline);
            fastbootdDesc.setTextColor(outline);
            fastbootdIcon.setImageTintList(ColorStateList.valueOf(outline));
            ViewCompat.setBackgroundTintList(fastbootdIconFrame,
                    ColorStateList.valueOf(surfaceVariant));
        }

        updateInteraction();
    }

    // ------------------------------------------------------------- model

    private static final class RebootAction {
        final int titleRes;
        final int descRes;
        final int iconRes;
        final String command;
        final String mode;
        final boolean destructive;

        RebootAction(int titleRes, int descRes, int iconRes,
                     String command, String mode, boolean destructive) {
            this.titleRes = titleRes;
            this.descRes = descRes;
            this.iconRes = iconRes;
            this.command = command;
            this.mode = mode;
            this.destructive = destructive;
        }
    }

    private static final class Execution {
        RootShell.Result chosen;
        boolean rootLost;
        boolean shizukuLost;
    }
}
