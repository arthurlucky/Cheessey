package dev.xzyyysh.cheesseyloader.shell;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import dev.xzyyysh.cheesseyloader.R;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;

public class MainActivity extends AppCompatActivity {

    private static final String TAG_MAIN = "shell.main";
    private static final String TAG_SETTINGS = "shell.settings";
    private static final String KEY_TAB = "tab";

    private Fragment mainFragment;
    private Fragment settingsFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ChessyTheme.apply(this);
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null && forward(getIntent())) {
            return;
        }

        setContentView(R.layout.activity_main);
        applySystemBarInsets();

        mainFragment = fragment(TAG_MAIN);
        settingsFragment = fragment(TAG_SETTINGS);

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .add(R.id.shell_content, mainFragment, TAG_MAIN)
                    .add(R.id.shell_content, settingsFragment, TAG_SETTINGS)
                    .commitNow();
        }

        int tab = tab();
        show(tab);

        BottomNavigationView nav = findViewById(R.id.shell_nav);
        nav.setSelectedItemId(tab);
        nav.setOnItemSelectedListener(item -> {
            remember(item.getItemId());
            show(item.getItemId());
            return true;
        });
        ChessyTheme.fadeIn(this);
        Cheessey.i("shell ready, guest=" + ChessyConfig.PACKAGE_NAME);
    }

    private boolean forward(Intent intent) {
        if (!external(intent)) {
            return false;
        }
        Intent guest = new Intent(intent);
        Uri data = intent.getData();
        guest.setComponent(new ComponentName(this, data == null
                ? ChessyConfig.LAUNCHER_ACTIVITY : ChessyConfig.HOME_ACTIVITY));
        guest.setPackage(null);
        startActivity(guest);
        Cheessey.i("shell forwarding external intent action=" + intent.getAction() + " data=" + data);
        finish();
        return true;
    }

    private static boolean external(Intent intent) {
        if (intent == null) {
            return false;
        }
        if (intent.getData() != null || intent.hasExtra(Intent.EXTRA_SHORTCUT_ID)) {
            return true;
        }
        String action = intent.getAction();
        return action != null && !Intent.ACTION_MAIN.equals(action);
    }

    private void applySystemBarInsets() {
        View root = findViewById(R.id.shell_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });
    }

    private int tab() {
        int stored = prefs().getInt(KEY_TAB, R.id.nav_main);
        return stored == R.id.nav_settings ? stored : R.id.nav_main;
    }

    private void remember(int itemId) {
        prefs().edit().putInt(KEY_TAB, itemId).apply();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(ChessyTheme.PREFS, Context.MODE_PRIVATE);
    }

    @NonNull
    private Fragment fragment(String tag) {
        Fragment existing = getSupportFragmentManager().findFragmentByTag(tag);
        if (existing != null) {
            return existing;
        }
        return TAG_MAIN.equals(tag) ? new MainFragment() : new SettingsFragment();
    }

    private void show(int itemId) {
        Fragment target = itemId == R.id.nav_settings ? settingsFragment : mainFragment;
        getSupportFragmentManager().beginTransaction()
                .hide(mainFragment)
                .hide(settingsFragment)
                .show(target)
                .commitNow();
    }
}
