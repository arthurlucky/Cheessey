package dev.xzyyysh.chessengine.ui;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;

import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.R;
import dev.xzyyysh.chessengine.engine.ChessyEngineManager;
import dev.xzyyysh.chessengine.engine.ChessyEngineTest;

/**
 * Engine Settings Activity
 * Handle engine selection and configuration
 */
public class EngineSettingsActivity extends AppCompatActivity {

    private static final String TAG = "EngineSettings";

    private Spinner engineSpinner;
    private SeekBar depthSlider, threadsSlider, hashSlider;
    private TextView depthValue, threadsValue, hashValue;
    private TextView engineInfoName, engineInfoElo, engineInfoType, engineInfoDescription, engineInfoFull;
    private Button btnDiagnostics, btnTestEngine;
    private Handler mainHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings_engine);
        
        mainHandler = new Handler(Looper.getMainLooper());
        
        // Initialize settings
        ChessySettings.init(this);
        
        // Find views
        initializeViews();
        
        // Setup listeners
        setupEngineSpinner();
        setupSliders();
        setupButtons();
        
        // Load current settings
        loadSettings();
        updateEngineInfo();
    }

    private void initializeViews() {
        engineSpinner = findViewById(R.id.engine_spinner);
        depthSlider = findViewById(R.id.depth_slider);
        threadsSlider = findViewById(R.id.threads_slider);
        hashSlider = findViewById(R.id.hash_slider);
        
        depthValue = findViewById(R.id.depth_value);
        threadsValue = findViewById(R.id.threads_value);
        hashValue = findViewById(R.id.hash_value);
        
        engineInfoName = findViewById(R.id.engine_info_name);
        engineInfoElo = findViewById(R.id.engine_info_elo);
        engineInfoType = findViewById(R.id.engine_info_type);
        engineInfoDescription = findViewById(R.id.engine_info_description);
        engineInfoFull = findViewById(R.id.engine_info_full);
        
        btnDiagnostics = findViewById(R.id.btn_diagnostics);
        btnTestEngine = findViewById(R.id.btn_test_engine);
    }

    private void setupEngineSpinner() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_item,
            getResources().getStringArray(R.array.engine_names)
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        engineSpinner.setAdapter(adapter);
        
        engineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                ChessySettings.active().setEngineType(position);
                ChessyEngineManager.stopAll();
                updateEngineInfo();
                Log.i(TAG, "Engine changed to: " + position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupSliders() {
        // Depth Slider
        depthSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int depth = Math.max(5, progress);
                    depthValue.setText(String.valueOf(depth));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int depth = Math.max(5, seekBar.getProgress());
                // Save to settings if needed
                Log.d(TAG, "Depth set to: " + depth);
            }
        });

        // Threads Slider
        threadsSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int threads = Math.max(1, progress);
                    threadsValue.setText(String.valueOf(threads));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int threads = Math.max(1, seekBar.getProgress());
                ChessySettings.active().setThreads(threads);
                Log.d(TAG, "Threads set to: " + threads);
            }
        });

        // Hash Slider
        hashSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int hash = Math.max(16, progress);
                    hashValue.setText(hash + " MB");
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int hash = Math.max(16, seekBar.getProgress());
                ChessySettings.active().setHash(hash);
                Log.d(TAG, "Hash set to: " + hash);
            }
        });
    }

    private void setupButtons() {
        btnDiagnostics.setOnClickListener(v -> runDiagnostics());
        btnTestEngine.setOnClickListener(v -> testSelectedEngine());
    }

    private void loadSettings() {
        ChessySettings settings = ChessySettings.active();
        
        // Engine type
        int engineType = settings.engineType();
        engineSpinner.setSelection(engineType);
        
        // Depth
        int depth = 20;
        depthSlider.setProgress(depth);
        depthValue.setText(String.valueOf(depth));
        
        // Threads
        int threads = settings.threads();
        threadsSlider.setProgress(threads);
        threadsValue.setText(String.valueOf(threads));
        
        // Hash
        int hash = settings.hash();
        hashSlider.setProgress(hash);
        hashValue.setText(hash + " MB");
    }

    private void updateEngineInfo() {
        int engineType = ChessySettings.active().engineType();
        String[] names = getResources().getStringArray(R.array.engine_names);
        String[] descriptions = getResources().getStringArray(R.array.engine_descriptions);
        String[] elos = getResources().getStringArray(R.array.engine_elos);
        String[] types = {
            getString(R.string.engine_type_auto),
            getString(R.string.engine_type_stockfish),
            getString(R.string.engine_type_maia3)
        };
        
        engineInfoName.setText(names[engineType]);
        engineInfoDescription.setText(descriptions[engineType]);
        engineInfoElo.setText(elos[engineType]);
        engineInfoType.setText(types[engineType]);
        
        // Check availability
        boolean available = ChessyEngineManager.isEngineAvailable(this, null, engineType);
        String status = available ? "✓ Available" : "✗ Not Available";
        engineInfoFull.setText(status + "\n\n" + descriptions[engineType]);
    }

    private void runDiagnostics() {
        btnDiagnostics.setEnabled(false);
        btnDiagnostics.setText("Running diagnostics...");
        
        new Thread(() -> {
            try {
                ChessyEngineTest.testEngineAvailability(this, null);
                ChessyEngineTest.testModelFileIntegrity(this);
                
                mainHandler.post(() -> {
                    Toast.makeText(this, "Diagnostics complete - check logs", Toast.LENGTH_SHORT).show();
                    btnDiagnostics.setEnabled(true);
                    btnDiagnostics.setText(R.string.btn_run_diagnostics);
                });
            } catch (Exception ex) {
                Log.e(TAG, "Diagnostics failed", ex);
                mainHandler.post(() -> {
                    Toast.makeText(this, "Diagnostics failed: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
                    btnDiagnostics.setEnabled(true);
                    btnDiagnostics.setText(R.string.btn_run_diagnostics);
                });
            }
        }).start();
    }

    private void testSelectedEngine() {
        btnTestEngine.setEnabled(false);
        btnTestEngine.setText("Testing engine...");
        
        new Thread(() -> {
            try {
                int engineType = ChessySettings.active().engineType();
                String testFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
                int depth = Integer.parseInt(depthValue.getText().toString());
                
                long startTime = System.currentTimeMillis();
                
                dev.xzyyysh.chessengine.engine.ChessyEngine.Analysis result =
                    ChessyEngineManager.analyze(this, null, testFen, depth, 1);
                
                long elapsed = System.currentTimeMillis() - startTime;
                
                String message;
                if (result.ok) {
                    message = String.format(
                        "✓ Engine test successful!\n\n" +
                        "Move: %s\n" +
                        "Evaluation: %d cp\n" +
                        "Depth: %d\n" +
                        "Time: %.2fs",
                        result.move, result.cp, result.depth, elapsed / 1000.0
                    );
                } else {
                    message = "✗ Engine test failed: " + result.error;
                }
                
                final String finalMessage = message;
                mainHandler.post(() -> {
                    Toast.makeText(this, finalMessage, Toast.LENGTH_LONG).show();
                    btnTestEngine.setEnabled(true);
                    btnTestEngine.setText(R.string.btn_test_engine);
                    
                    if (result.ok) {
                        engineInfoFull.setText(finalMessage);
                    }
                });
            } catch (Exception ex) {
                Log.e(TAG, "Engine test failed", ex);
                mainHandler.post(() -> {
                    Toast.makeText(this, "Engine test error: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
                    btnTestEngine.setEnabled(true);
                    btnTestEngine.setText(R.string.btn_test_engine);
                });
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Stop engines on activity destroy
        ChessyEngineManager.stopAll();
    }
}
