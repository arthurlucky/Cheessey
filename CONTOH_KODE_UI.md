# Contoh Kode - Integrasi Maia3 ke UI

## 1. Engine Selection Dialog

**File baru: `EngineSelectionDialog.java`**

```java
package dev.xzyyysh.chessengine.ui;

import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.engine.ChessyEngineManager;

/**
 * Dialog untuk memilih engine: Auto, Stockfish, atau Maia3
 */
public class EngineSelectionDialog extends Dialog {

    private RadioGroup engineGroup;
    private TextView statusText;
    private ChessySettings settings;
    private Context context;

    public EngineSelectionDialog(Context context) {
        super(context);
        this.context = context;
        this.settings = ChessySettings.active();
        setupUI();
    }

    private void setupUI() {
        setTitle("Select Chess Engine");
        setContentView(R.layout.dialog_engine_selection);

        engineGroup = findViewById(R.id.engine_group);
        statusText = findViewById(R.id.status_text);
        
        RadioButton autoBtn = findViewById(R.id.radio_auto);
        RadioButton stockfishBtn = findViewById(R.id.radio_stockfish);
        RadioButton maiaBtn = findViewById(R.id.radio_maia3);
        
        // Set current selection
        int current = settings.engineType();
        switch (current) {
            case ChessySettings.ENGINE_STOCKFISH:
                stockfishBtn.setChecked(true);
                break;
            case ChessySettings.ENGINE_MAIA3:
                maiaBtn.setChecked(true);
                break;
            case ChessySettings.ENGINE_AUTO:
            default:
                autoBtn.setChecked(true);
        }

        // Listen for changes
        engineGroup.setOnCheckedChangeListener((group, checkedId) -> {
            int selected;
            if (checkedId == R.id.radio_stockfish) {
                selected = ChessySettings.ENGINE_STOCKFISH;
            } else if (checkedId == R.id.radio_maia3) {
                selected = ChessySettings.ENGINE_MAIA3;
            } else {
                selected = ChessySettings.ENGINE_AUTO;
            }
            
            updateEngineStatus(selected);
        });

        // Update initial status
        updateEngineStatus(current);

        // OK button
        findViewById(R.id.btn_ok).setOnClickListener(v -> {
            int selected = getSelectedEngine();
            settings.setEngineType(selected);
            CheesseyInit.i("engine changed to: " + selected);
            dismiss();
        });

        // Cancel button
        findViewById(R.id.btn_cancel).setOnClickListener(v -> dismiss());
    }

    private int getSelectedEngine() {
        int checkedId = engineGroup.getCheckedRadioButtonId();
        if (checkedId == R.id.radio_stockfish) {
            return ChessySettings.ENGINE_STOCKFISH;
        } else if (checkedId == R.id.radio_maia3) {
            return ChessySettings.ENGINE_MAIA3;
        } else {
            return ChessySettings.ENGINE_AUTO;
        }
    }

    private void updateEngineStatus(int engineType) {
        String status = "";
        
        switch (engineType) {
            case ChessySettings.ENGINE_AUTO:
                status = "Auto: Will use best available engine";
                break;
            case ChessySettings.ENGINE_STOCKFISH:
                boolean sfAvailable = ChessyUci.available(context);
                status = sfAvailable ? "✓ Stockfish available" : "✗ Stockfish not available";
                break;
            case ChessySettings.ENGINE_MAIA3:
                File maiaModel = ChessyEngineManager.getMaiaModelPath(context);
                boolean maiaAvailable = maiaModel != null && maiaModel.isFile();
                status = maiaAvailable 
                    ? "✓ Maia3 available (" + maiaModel.getAbsolutePath() + ")"
                    : "✗ Maia3 model not found";
                break;
        }
        
        statusText.setText(status);
    }
}
```

---

## 2. Layout untuk Engine Selection Dialog

**File baru: `res/layout/dialog_engine_selection.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:padding="20dp">

    <TextView
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text="Choose Chess Engine"
        android:textSize="18sp"
        android:textStyle="bold"
        android:layout_marginBottom="16dp" />

    <!-- Radio Group untuk engine selection -->
    <RadioGroup
        android:id="@+id/engine_group"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <!-- Auto Mode -->
        <RadioButton
            android:id="@+id/radio_auto"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Auto (Best Available)"
            android:textSize="14sp"
            android:layout_marginBottom="12dp" />

        <!-- Stockfish -->
        <RadioButton
            android:id="@+id/radio_stockfish"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Stockfish (UCI Protocol)"
            android:textSize="14sp"
            android:layout_marginBottom="12dp" />

        <!-- Maia3 -->
        <RadioButton
            android:id="@+id/radio_maia3"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Maia3 (Neural Network)"
            android:textSize="14sp"
            android:layout_marginBottom="16dp" />

    </RadioGroup>

    <!-- Status text -->
    <TextView
        android:id="@+id/status_text"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text="Status"
        android:textSize="12sp"
        android:textColor="#666666"
        android:layout_marginBottom="16dp" />

    <!-- Buttons -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal"
        android:gravity="end">

        <Button
            android:id="@+id/btn_cancel"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="Cancel"
            android:layout_marginEnd="8dp" />

        <Button
            android:id="@+id/btn_ok"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="OK" />

    </LinearLayout>

</LinearLayout>
```

---

## 3. Engine Info Display Widget

**File baru: `EngineInfoView.java`**

```java
package dev.xzyyysh.chessengine.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ProgressBar;

import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.engine.ChessyEngineManager;

/**
 * Widget untuk display engine status dan info
 */
public class EngineInfoView extends LinearLayout {

    private TextView engineNameView;
    private TextView engineStatusView;
    private ProgressBar loadingView;
    private Context context;

    public EngineInfoView(Context context) {
        super(context);
        this.context = context;
        init();
    }

    public EngineInfoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        this.context = context;
        init();
    }

    private void init() {
        setOrientation(VERTICAL);
        setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        
        // Engine Name
        engineNameView = new TextView(context);
        engineNameView.setTextSize(16);
        engineNameView.setTextStyle(android.graphics.Typeface.BOLD);
        addView(engineNameView);

        // Engine Status
        engineStatusView = new TextView(context);
        engineStatusView.setTextSize(12);
        engineStatusView.setTextColor(0xFF666666);
        addView(engineStatusView);

        // Loading indicator
        loadingView = new ProgressBar(context);
        loadingView.setIndeterminate(true);
        addView(loadingView);

        updateEngineInfo();
    }

    public void updateEngineInfo() {
        ChessySettings settings = ChessySettings.active();
        int engineType = settings.engineType();
        
        String name = ChessyEngineManager.getEngineInfo(context, null, engineType);
        String status = getEngineStatus(engineType);
        
        engineNameView.setText(name);
        engineStatusView.setText(status);
    }

    private String getEngineStatus(int engineType) {
        switch (engineType) {
            case ChessySettings.ENGINE_AUTO:
                return "Automatic selection";
            case ChessySettings.ENGINE_STOCKFISH:
                return "Threads: " + ChessySettings.active().threads() + 
                       " | Hash: " + ChessySettings.active().hash() + "MB";
            case ChessySettings.ENGINE_MAIA3:
                File maiaModel = ChessyEngineManager.getMaiaModelPath(context);
                if (maiaModel != null) {
                    return "Model: " + maiaModel.getName() + 
                           " (" + (maiaModel.length() / (1024*1024)) + "MB)";
                }
                return "Model not found";
            default:
                return "Unknown";
        }
    }

    public void setLoading(boolean loading) {
        loadingView.setVisibility(loading ? VISIBLE : GONE);
    }
}
```

---

## 4. Usage dalam Activity

**Contoh: `ChessAnalysisActivity.java`**

```java
public class ChessAnalysisActivity extends AppCompatActivity {

    private EngineInfoView engineInfo;
    private ChessySettings settings;
    private Context context;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_analysis);

        context = this;
        settings = ChessySettings.active();
        
        // Setup engine info view
        engineInfo = findViewById(R.id.engine_info);
        engineInfo.updateEngineInfo();

        // Setup menu button untuk select engine
        findViewById(R.id.btn_select_engine).setOnClickListener(v -> {
            showEngineSelectionDialog();
        });

        // Analyze button
        findViewById(R.id.btn_analyze).setOnClickListener(v -> {
            analyzePosition();
        });
    }

    private void showEngineSelectionDialog() {
        EngineSelectionDialog dialog = new EngineSelectionDialog(this);
        dialog.setOnDismissListener(d -> {
            // Refresh engine info setelah selection
            engineInfo.updateEngineInfo();
        });
        dialog.show();
    }

    private void analyzePosition() {
        engineInfo.setLoading(true);

        // Run analysis di background thread
        new Thread(() -> {
            try {
                String fen = getCurrentPositionFen(); // Implementasi sendiri
                int depth = 15;

                ChessyEngine.Analysis result = ChessyEngineManager.analyze(
                    context,
                    null, // paths
                    fen,
                    depth,
                    1 // lines
                );

                runOnUiThread(() -> {
                    engineInfo.setLoading(false);
                    displayAnalysisResult(result);
                });

            } catch (Exception e) {
                CheesseyInit.e("analysis failed", e);
                runOnUiThread(() -> {
                    engineInfo.setLoading(false);
                    showError("Analysis failed: " + e.getMessage());
                });
            }
        }).start();
    }

    private void displayAnalysisResult(ChessyEngine.Analysis result) {
        if (result.failed) {
            showError("Engine error: " + result.error);
            return;
        }

        // Display best move
        String message = String.format(
            "Best move: %s\nEval: %d cp\nDepth: %d\nPV: %s",
            result.move,
            result.cp,
            result.depth,
            result.pv
        );

        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String getCurrentPositionFen() {
        // Implementasi sendiri untuk get current position
        return "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    }
}
```

---

## 5. Layout Activity

**File: `res/layout/activity_analysis.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="16dp">

    <!-- Toolbar -->
    <androidx.appcompat.widget.Toolbar
        android:id="@+id/toolbar"
        android:layout_width="match_parent"
        android:layout_height="?attr/actionBarSize"
        android:background="?attr/colorPrimary"
        android:elevation="4dp" />

    <!-- Engine Info -->
    <dev.xzyyysh.chessengine.ui.EngineInfoView
        android:id="@+id/engine_info"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="16dp"
        android:layout_marginBottom="16dp" />

    <!-- Engine Selection Button -->
    <Button
        android:id="@+id/btn_select_engine"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text="Select Engine"
        android:layout_marginBottom="16dp" />

    <!-- Chess Board (placeholder) -->
    <FrameLayout
        android:id="@+id/board_container"
        android:layout_width="match_parent"
        android:layout_height="300dp"
        android:layout_marginBottom="16dp"
        android:background="#D2B48C"
        android:elevation="2dp" />

    <!-- Analysis Button -->
    <Button
        android:id="@+id/btn_analyze"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text="Analyze Position"
        android:layout_marginBottom="16dp" />

    <!-- Analysis Result -->
    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

        <TextView
            android:id="@+id/result_text"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:textSize="12sp"
            android:textIsSelectable="true"
            android:text="Waiting for analysis..." />

    </ScrollView>

</LinearLayout>
```

---

## 6. Settings Fragment (Preferences)

**File baru: `EngineSettingsFragment.java`**

```java
package dev.xzyyysh.chessengine.ui;

import android.os.Bundle;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.ListPreference;

import dev.xzyyysh.chessengine.ChessySettings;

/**
 * Settings fragment untuk engine configuration
 */
public class EngineSettingsFragment extends PreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences_engine, rootKey);

        // Setup engine type preference
        ListPreference enginePref = findPreference("engine_type");
        if (enginePref != null) {
            enginePref.setOnPreferenceChangeListener((preference, newValue) -> {
                int engineType = Integer.parseInt((String) newValue);
                ChessySettings.active().setEngineType(engineType);
                updateEngineEntries(enginePref, engineType);
                return true;
            });
        }
    }

    private void updateEngineEntries(ListPreference pref, int engineType) {
        switch (engineType) {
            case ChessySettings.ENGINE_AUTO:
                pref.setSummary("Automatic selection");
                break;
            case ChessySettings.ENGINE_STOCKFISH:
                pref.setSummary("Stockfish");
                break;
            case ChessySettings.ENGINE_MAIA3:
                pref.setSummary("Maia3 Neural Network");
                break;
        }
    }
}
```

---

## 7. Preferences XML

**File baru: `res/xml/preferences_engine.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">

    <PreferenceCategory android:title="Engine Selection">

        <ListPreference
            android:key="engine_type"
            android:title="Chess Engine"
            android:summary="Select engine for analysis"
            android:entries="@array/engine_entries"
            android:entryValues="@array/engine_values"
            android:defaultValue="0" />

    </PreferenceCategory>

    <PreferenceCategory android:title="Stockfish Settings">

        <SeekBarPreference
            android:key="stockfish_threads"
            android:title="Threads"
            android:summary="Number of threads for Stockfish"
            android:defaultValue="4"
            android:max="16" />

        <SeekBarPreference
            android:key="stockfish_hash"
            android:title="Hash Memory (MB)"
            android:summary="Hash table size for Stockfish"
            android:defaultValue="128"
            android:max="2048" />

    </PreferenceCategory>

</PreferenceScreen>
```

---

## 8. String Resources

**File: `res/values/strings.xml` - tambahkan:**

```xml
<string-array name="engine_entries">
    <item>Automatic (Best Available)</item>
    <item>Stockfish</item>
    <item>Maia3 Neural Network</item>
</string-array>

<string-array name="engine_values">
    <item>0</item>
    <item>1</item>
    <item>2</item>
</string-array>
```

---

## 🎯 Workflow Implementasi

1. **Copy file layout & Java classes** ke project
2. **Add strings & preferences** ke res/
3. **Update AndroidManifest.xml** (jika punya activity baru)
4. **Build & test**

```bash
# Build
./gradlew build

# Test di emulator atau device
adb install -r app-release.apk

# Check logs
adb logcat | grep "chessy"
```

---

## ✨ Fitur yang bisa ditambahkan

- [ ] Depth selection slider
- [ ] Time control
- [ ] Multi-line analysis (top 3 moves)
- [ ] Save analysis ke file
- [ ] Engine benchmark
- [ ] Network play (online opponent)

---

