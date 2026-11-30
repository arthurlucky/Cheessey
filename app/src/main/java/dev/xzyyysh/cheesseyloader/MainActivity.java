package dev.xzyyysh.cheesseyloader;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.loader.ChessyPackage;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.loader.ChessySupport;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

public class MainActivity extends AppCompatActivity {

    private static final String ACTIVITY_TAG = "MainActivity";
    private static final long OVERLAY_BOOT_GRACE_MS = 10000L;
    private static final long OVERLAY_LAUNCH_TIMEOUT_MS = 25000L;
    private static final long RGB_STEP_MS = 60L;
    private static final long LAUNCHER_FINISH_MS = 400L;
    private static final float TITLE_GAP_RATIO = 0.035f;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable overlayFallback = this::showSplashOverlay;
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
            Cheessey.i(ACTIVITY_TAG + " guest boot finished");
            handler.removeCallbacks(overlayFallback);
            handler.postDelayed(overlayFallback, OVERLAY_BOOT_GRACE_MS);
        }
    };
    private final BroadcastReceiver activityReady = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Cheessey.i(ACTIVITY_TAG + " guest activity ready");
            showSplashOverlay();
        }
    };
    private TextView loaderTitle;
    private TextView loaderVersion;
    private Button launchButton;
    private float hue;
    private boolean overlayShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        loaderTitle = findViewById(R.id.loader_title);
        loaderVersion = findViewById(R.id.loader_version);
        launchButton = findViewById(R.id.launch_button);

        loaderVersion.setText(String.format(Locale.US, "v%s (%d)",
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        launchButton.setOnClickListener(view -> startChessyCheck());

        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) launchButton.getLayoutParams();
        params.topMargin = (int) (getResources().getDisplayMetrics().heightPixels * TITLE_GAP_RATIO);
        launchButton.setLayoutParams(params);
        paintTitle();
        ContextCompat.registerReceiver(this, bootFinished,
                new IntentFilter(ChessyConfig.ACTION_BOOT_FINISHED), ContextCompat.RECEIVER_NOT_EXPORTED);
        ContextCompat.registerReceiver(this, activityReady,
                new IntentFilter(ChessyConfig.ACTION_ACTIVITY_READY), ContextCompat.RECEIVER_NOT_EXPORTED);
        Cheessey.i(ACTIVITY_TAG + " created, device abi=" + ChessySource.deviceAbi());
    }

    private void paintTitle() {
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

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(rgbTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(rgbTick);
        super.onPause();
    }

    private void startChessyCheck() {
        launchButton.setEnabled(false);
        launchButton.setText(R.string.checking);
        Cheessey.i(ACTIVITY_TAG + " checking chessy");

        executor.execute(() -> {
            CheesseyPaths paths = CheesseyPaths.of(this);
            ChessySource source = ChessySource.resolve(this, paths);
            ChessyPackage chessy = ChessyPackage.readLight(getPackageManager(), source);
            runOnUiThread(() -> finishChessyCheck(source, chessy));
        });
    }

    private void finishChessyCheck(ChessySource source, ChessyPackage chessy) {
        launchButton.setText(R.string.launch);
        launchButton.setEnabled(true);

        ChessySupport.Status status = ChessySupport.evaluate(source, chessy);
        if (status != ChessySupport.Status.READY) {
            Cheessey.e(ACTIVITY_TAG + " " + ChessySupport.describe(status, source, chessy));
            showStatus(status);
            return;
        }

        Cheessey.i(ACTIVITY_TAG + " chessy ready: " + chessy.getPackageName()
                + " v" + chessy.getVersionName()
                + " origin=" + source.getOrigin()
                + " launcher=" + chessy.getLauncherActivity()
                + " splits=" + chessy.getSplits());
        launchChessy();
    }

    private void showStatus(ChessySupport.Status status) {
        int message;
        switch (status) {
            case DEVICE_ABI:
                message = R.string.unsupported_device;
                break;
            case GUEST_ABI:
                message = R.string.unsupported_abi;
                break;
            case VERSION:
                message = R.string.unsupported_version;
                break;
            default:
                message = R.string.not_installed;
                break;
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void launchChessy() {
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(this, ChessyConfig.LAUNCHER_ACTIVITY));
        startActivity(intent);
        Cheessey.i(ACTIVITY_TAG + " launching " + ChessyConfig.LAUNCHER_ACTIVITY + " in :chessy");
        handler.postDelayed(overlayFallback, OVERLAY_LAUNCH_TIMEOUT_MS);
    }

    private void showSplashOverlay() {
        if (overlayShown || isFinishing()) {
            return;
        }
        overlayShown = true;
        handler.removeCallbacks(overlayFallback);
        startActivity(new Intent(this, ChessySplashActivity.class));
        handler.postDelayed(this::finish, LAUNCHER_FINISH_MS);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(overlayFallback);
        handler.removeCallbacks(rgbTick);
        try {
            unregisterReceiver(activityReady);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(bootFinished);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
        executor.shutdownNow();
    }
}
