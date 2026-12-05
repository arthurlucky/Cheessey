package dev.xzyyysh.cheesseyloader.splash;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.AnimatedVectorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import dev.xzyyysh.cheesseyloader.R;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;

public class ChessySplashActivity extends Activity {

    private static final long TIMEOUT_MS = 30000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::finishNow;
    private final BroadcastReceiver firstFrame = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Cheessey.i("splash released by first frame");
            finishNow();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        dev.xzyyysh.cheesseyloader.shell.ChessyTheme.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chessy_splash);

        ImageView logo = findViewById(R.id.splash_logo);
        if (logo.getDrawable() instanceof AnimatedVectorDrawable) {
            ((AnimatedVectorDrawable) logo.getDrawable()).start();
        }
        logo.postDelayed(() -> {
            if (logo.getDrawable() instanceof AnimatedVectorDrawable) {
                ((AnimatedVectorDrawable) logo.getDrawable()).start();
            }
        }, 800L);

        ContextCompat.registerReceiver(this, firstFrame,
                new IntentFilter(ChessyConfig.ACTION_FIRST_FRAME), ContextCompat.RECEIVER_NOT_EXPORTED);
        sendBroadcast(new Intent(ChessyConfig.ACTION_SPLASH_SHOWN).setPackage(getPackageName()));
        handler.postDelayed(timeout, TIMEOUT_MS);
        Cheessey.i("splash overlay shown");
    }

    private void finishNow() {
        if (isFinishing()) {
            return;
        }
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(timeout);
        try {
            unregisterReceiver(firstFrame);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
