package dev.xzyyysh.cheesseyloader.shell;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.xzyyysh.cheesseyloader.BuildConfig;
import dev.xzyyysh.cheesseyloader.R;
import dev.xzyyysh.cheesseyloader.splash.ChessySplashActivity;
import dev.xzyyysh.cheesseyloader.update.UpdateChecker;
import dev.xzyyysh.cheesseyloader.update.UpdatePrompt;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.loader.ChessyPackage;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.loader.ChessySupport;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;

public class MainFragment extends Fragment {

    private static final String TAG = "MainFragment";
    private static final long OVERLAY_BOOT_GRACE_MS = 10000L;
    private static final long OVERLAY_LAUNCH_TIMEOUT_MS = 25000L;
    private static final long RGB_STEP_MS = 60L;
    private static final long LAUNCHER_FINISH_MS = 2000L;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable overlayFallback = this::showSplashOverlay;
    private final Runnable finishShell = this::finishShell;
    private final Runnable rgbTick = new Runnable() {
        @Override
        public void run() {
            hue = (hue + 4f) % 360f;
            paintTitle();
            handler.postDelayed(this, RGB_STEP_MS);
        }
    };
    private final BroadcastReceiver bootFinished = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Cheessey.i(TAG + " guest boot finished");
            handler.removeCallbacks(overlayFallback);
            handler.postDelayed(overlayFallback, OVERLAY_BOOT_GRACE_MS);
        }
    };
    private final BroadcastReceiver activityReady = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Cheessey.i(TAG + " guest activity ready");
            showSplashOverlay();
        }
    };
    private final BroadcastReceiver splashShown = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Cheessey.i(TAG + " guest splash overlay shown");
            finishShell();
        }
    };

    private final UpdateChecker.Listener updateListener = this::showUpdate;

    private TextView loaderTitle;
    private TextView loaderVersion;
    private Button launchButton;
    private AlertDialog updateDialog;
    private float hue;
    private boolean overlayShown;
    private boolean checking;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_main, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ContextCompat.registerReceiver(requireContext(), splashShown,
                new IntentFilter(ChessyConfig.ACTION_SPLASH_SHOWN), ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        loaderTitle = view.findViewById(R.id.loader_title);
        loaderVersion = view.findViewById(R.id.loader_version);
        launchButton = view.findViewById(R.id.launch_button);

        loaderVersion.setText(view.getContext().getString(R.string.loader_version,
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        launchButton.setEnabled(!checking);
        launchButton.setText(checking ? R.string.checking : R.string.launch);
        launchButton.setOnClickListener(clicked -> startChessyCheck());
        paintTitle();
        Cheessey.i(TAG + " created, device abi=" + ChessySource.deviceAbi());
    }

    @Override
    public void onStart() {
        super.onStart();
        ContextCompat.registerReceiver(requireContext(), bootFinished,
                new IntentFilter(ChessyConfig.ACTION_BOOT_FINISHED), ContextCompat.RECEIVER_NOT_EXPORTED);
        ContextCompat.registerReceiver(requireContext(), activityReady,
                new IntentFilter(ChessyConfig.ACTION_ACTIVITY_READY), ContextCompat.RECEIVER_NOT_EXPORTED);
        UpdateChecker.listen(updateListener);
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.post(rgbTick);
    }

    @Override
    public void onPause() {
        handler.removeCallbacks(rgbTick);
        super.onPause();
    }

    @Override
    public void onStop() {
        UpdateChecker.unlisten(updateListener);
        try {
            requireContext().unregisterReceiver(bootFinished);
        } catch (Throwable ignored) {
        }
        try {
            requireContext().unregisterReceiver(activityReady);
        } catch (Throwable ignored) {
        }
        super.onStop();
    }

    @Override
    public void onDestroy() {
        if (updateDialog != null && updateDialog.isShowing()) {
            updateDialog.dismiss();
        }
        handler.removeCallbacks(overlayFallback);
        handler.removeCallbacks(finishShell);
        handler.removeCallbacks(rgbTick);
        executor.shutdownNow();
        try {
            requireContext().unregisterReceiver(splashShown);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private void paintTitle() {
        if (loaderTitle == null) {
            return;
        }
        String label = getString(R.string.loader_title);
        SpannableString title = new SpannableString(label);
        int accent = label.lastIndexOf(' ') + 1;
        if (accent > 0 && accent < label.length()) {
            int color = Color.HSVToColor(new float[]{hue, 0.72f, 1f});
            title.setSpan(new ForegroundColorSpan(color), accent, label.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        loaderTitle.setText(title);
    }

    private void showUpdate(UpdateChecker.Info info) {
        if (!isAdded() || (updateDialog != null && updateDialog.isShowing())) {
            return;
        }
        Cheessey.i(TAG + " update available: " + info.version);
        UpdateChecker.clearPending();
        updateDialog = UpdatePrompt.show(this, info, null);
    }

    private void startChessyCheck() {
        checking = true;
        launchButton.setEnabled(false);
        launchButton.setText(R.string.checking);
        Cheessey.i(TAG + " checking chessy");

        executor.execute(() -> {
            Context context = requireContext().getApplicationContext();
            CheesseyPaths paths = CheesseyPaths.of(context);
            ChessySource source = ChessySource.resolve(context, paths);
            ChessyPackage chessy = ChessyPackage.readLight(context.getPackageManager(), source,
                    new File(paths.getRoot(), ChessyPackage.CACHE_NAME));
            handler.post(() -> finishChessyCheck(source, chessy));
        });
    }

    private void finishChessyCheck(ChessySource source, ChessyPackage chessy) {
        checking = false;
        if (launchButton == null) {
            return;
        }
        launchButton.setText(R.string.launch);
        launchButton.setEnabled(true);

        ChessySupport.Status status = ChessySupport.evaluate(source, chessy);
        if (status != ChessySupport.Status.READY) {
            Cheessey.e(TAG + " " + ChessySupport.describe(status, source, chessy));
            showStatus(status, chessy);
            return;
        }

        Cheessey.i(TAG + " chessy ready: " + chessy.getPackageName()
                + " v" + chessy.getVersionName()
                + " origin=" + source.getOrigin()
                + " launcher=" + chessy.getLauncherActivity()
                + " splits=" + chessy.getSplits());
        launchChessy();
    }

    private void showStatus(ChessySupport.Status status, ChessyPackage chessy) {
        if (!isAdded()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(title(status))
                .setMessage(message(status, chessy))
                .setPositiveButton(android.R.string.ok, null);
        if (status == ChessySupport.Status.NO_SOURCE) {
            builder.setNeutralButton(R.string.install, (dialog, which) -> install());
        } else if (status == ChessySupport.Status.UNREADABLE) {
            builder.setNeutralButton(R.string.reinstall, (dialog, which) -> install());
        }
        builder.show();
    }

    private void install() {
        Context context = requireContext();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + ChessyConfig.PACKAGE_NAME)));
        } catch (Throwable throwable) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id="
                                + ChessyConfig.PACKAGE_NAME)));
            } catch (Throwable ignored) {
                Cheessey.w(TAG + " no store app for " + ChessyConfig.PACKAGE_NAME);
            }
        }
    }

    private int title(ChessySupport.Status status) {
        switch (status) {
            case DEVICE_ABI:
                return R.string.unsupported_device_title;
            case GUEST_ABI:
                return R.string.unsupported_abi_title;
            case VERSION:
                return R.string.unsupported_version_title;
            case UNREADABLE:
                return R.string.unreadable_title;
            default:
                return R.string.not_installed_title;
        }
    }

    private CharSequence message(ChessySupport.Status status, ChessyPackage chessy) {
        switch (status) {
            case DEVICE_ABI:
                return getString(R.string.unsupported_device, ChessyConfig.REQUIRED_ABI);
            case GUEST_ABI:
                return getString(R.string.unsupported_abi, ChessyConfig.REQUIRED_ABI);
            case VERSION:
                return getString(R.string.unsupported_version,
                        chessy.getVersionName(), chessy.getVersionCode(),
                        ChessyConfig.SUPPORTED_VERSION_NAME, ChessyConfig.SUPPORTED_VERSION_CODE);
            case UNREADABLE:
                return getString(R.string.unreadable);
            default:
                return getString(R.string.not_installed);
        }
    }

    private void launchChessy() {
        Context context = requireContext();
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(context, ChessyConfig.LAUNCHER_ACTIVITY));
        startActivity(intent);
        Cheessey.i(TAG + " launching " + ChessyConfig.LAUNCHER_ACTIVITY + " in :chessy");
        handler.postDelayed(overlayFallback, OVERLAY_LAUNCH_TIMEOUT_MS);
    }

    private void showSplashOverlay() {
        if (overlayShown || isRemoving() || !isAdded()) {
            return;
        }
        overlayShown = true;
        handler.removeCallbacks(overlayFallback);
        startActivity(new Intent(requireContext(), ChessySplashActivity.class));
        handler.postDelayed(finishShell, LAUNCHER_FINISH_MS);
    }

    private void finishShell() {
        handler.removeCallbacks(finishShell);
        if (isAdded()) {
            requireActivity().finish();
        }
    }
}
