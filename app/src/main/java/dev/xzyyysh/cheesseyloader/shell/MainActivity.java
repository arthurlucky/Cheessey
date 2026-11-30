package dev.xzyyysh.cheesseyloader.shell;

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

    private Fragment mainFragment;
    private Fragment settingsFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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

        show(R.id.nav_main);

        BottomNavigationView nav = findViewById(R.id.shell_nav);
        nav.setSelectedItemId(R.id.nav_main);
        nav.setOnItemSelectedListener(item -> {
            show(item.getItemId());
            return true;
        });
        Cheessey.i("shell ready, guest=" + ChessyConfig.PACKAGE_NAME);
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
