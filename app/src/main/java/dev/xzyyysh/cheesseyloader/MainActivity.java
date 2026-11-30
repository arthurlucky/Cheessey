package dev.xzyyysh.cheesseyloader;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;

public class MainActivity extends AppCompatActivity {

    private static final String TAG_MAIN = "shell.main";
    private static final String TAG_SETTINGS = "shell.settings";

    private Fragment mainFragment;
    private Fragment settingsFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        hideSystemBars();

        mainFragment = fragment(TAG_MAIN);
        settingsFragment = fragment(TAG_SETTINGS);

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .add(R.id.shell_content, mainFragment, TAG_MAIN)
                    .add(R.id.shell_content, settingsFragment, TAG_SETTINGS)
                    .commitNow();
        }

        show(R.id.nav_main);

        BottomNavigationView nav = findViewById(R.id.shell_nav);
        nav.setSelectedItemId(R.id.nav_main);
        nav.setOnItemSelectedListener(item -> {
            show(item.getItemId());
            return true;
        });
        Cheessey.i("shell ready, guest=" + ChessyConfig.PACKAGE_NAME);
    }

    private void hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.statusBars());
        applyNavigationInsets();
    }

    private void applyNavigationInsets() {
        View root = findViewById(R.id.shell_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            view.setPadding(0, 0, 0, bars.bottom);
            return insets;
        });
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
