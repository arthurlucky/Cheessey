# Setup & Compilation Guide

## Daftar Lengkap File yang Dibuat

```
chessEngine/
├── src/main/
│   ├── java/dev/xzyyysh/chessengine/
│   │   ├── engine/
│   │   │   ├── ChessyMaia.java              ✓ NEW
│   │   │   ├── ChessyEngineManager.java     ✓ NEW
│   │   │   └── ChessyEngineTest.java        ✓ NEW
│   │   └── ChessySettings.java              ✓ UPDATED
│   │
│   ├── cpp/
│   │   ├── maia3_bridge.cpp                 ✓ NEW
│   │   ├── CMakeLists.txt                   ✓ NEW
│   │   ├── build.sh                         ✓ NEW
│   │   └── build/
│   │       └── libmaia3.so                  (output dari build)
│   │
│   └── res/values/
│       └── engines.xml                      ✓ NEW
│
├── libs/arm64-v8a/
│   └── libmaia3.so                          (copy dari build/)
│
├── MAIA3_INTEGRATION.md                     ✓ NEW
├── MAIA3_QUICK_START.md                     ✓ NEW
└── maia3-5m.onnx                            (sudah ada)
```

## Step 1: Setup Environment

### A. Install Build Tools (Termux)
```bash
# Update package manager
pkg update && pkg upgrade

# Install essential tools
pkg install clang cmake git

# Install ONNX Runtime development files
pkg install onnxruntime-dev

# (Opsional) Install Android NDK jika belum ada
pkg install android-ndk
```

### B. Set Environment Variables
```bash
# Tambahkan ke ~/.bashrc atau ~/.zshrc
export NDK_PATH="$HOME/.termux-build/android-ndk-r25b"  # adjust sesuai NDK version
export ONNXRUNTIME_PATH="/usr/local"
export ABI="arm64-v8a"

# Reload environment
source ~/.bashrc
```

## Step 2: Compile Native Bridge

### Method 1: Automatic (Recommended)
```bash
cd chessEngine/src/main/cpp

# Make script executable
chmod +x build.sh

# Run build (auto-detects NDK & ONNX Runtime)
./build.sh

# Check output
ls -lh build/libmaia3.so
```

### Method 2: Manual CMake
```bash
cd chessEngine/src/main/cpp

# Create build directory
mkdir -p build && cd build

# Configure
cmake -DANDROID_ABI=arm64-v8a \
      -DANDROID_PLATFORM=android-21 \
      -DCMAKE_TOOLCHAIN_FILE=$NDK_PATH/build/cmake/android.toolchain.cmake \
      ..

# Build
cmake --build . --config Release --parallel $(nproc)

# Verify
file libmaia3.so  # Should show: ELF 64-bit LSB shared object
```

### Method 3: Using Gradle (Android Studio)

Jika ingin terintegrasi dengan Gradle:

```gradle
// build.gradle (Module: chessEngine)
android {
    externalNativeBuild {
        cmake {
            path 'src/main/cpp/CMakeLists.txt'
            version '3.22.1'
        }
    }
}
```

Lalu build via Android Studio:
```bash
./gradlew build
```

## Step 3: Copy Native Library

### Option A: Copy to Project (Recommended for Dev)
```bash
# Create libs structure
mkdir -p chessEngine/libs/arm64-v8a

# Copy compiled binary
cp chessEngine/src/main/cpp/build/libmaia3.so \
   chessEngine/libs/arm64-v8a/

# Verify
ls -la chessEngine/libs/arm64-v8a/
```

### Option B: Push to Device (for Testing)
```bash
# Push to device
adb push chessEngine/src/main/cpp/build/libmaia3.so \
         /data/data/com.example.chess/lib/

# Verify
adb shell ls -la /data/data/com.example.chess/lib/
```

### Option C: Include in APK

Update `build.gradle`:
```gradle
android {
    sourceSets {
        main {
            jniLibs.srcDirs = ['libs']
        }
    }
}
```

## Step 4: Verify Model File

```bash
# Check model file exists
ls -lh maia3-5m.onnx

# Expected output: ~20-30 MB file
# -rw-r--r-- 1 user group 25M Dec 11 10:00 maia3-5m.onnx

# Check file integrity
file maia3-5m.onnx  # Should identify as data/ONNX
```

## Step 5: Update Java Code

### A. Update ChessySettings (Already Done)
File sudah di-update dengan engine type constants.

### B. Update ChessyLive.java

Cari method `analyzePosition` atau main analyze method:

```java
// Sebelum:
ChessyEngine.Analysis analysis = ChessyEngine.analyze(paths, fen, depth, lines);

// Sesudah:
ChessyEngine.Analysis analysis = ChessyEngineManager.analyze(
    context, paths, fen, depth, lines
);
```

### C. Add to Activity/Fragment untuk Engine Selection

```java
public class SettingsActivity extends AppCompatActivity {
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        
        // Setup engine spinner
        Spinner engineSpinner = findViewById(R.id.engine_spinner);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_item,
            getResources().getStringArray(R.array.engine_names)
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        engineSpinner.setAdapter(adapter);
        
        // Set current selection
        int currentEngine = ChessySettings.active().engineType();
        engineSpinner.setSelection(currentEngine);
        
        // Handle changes
        engineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                ChessySettings.active().setEngineType(position);
                ChessyEngineManager.stopAll();  // Stop current engine
                updateEngineInfo();
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        
        updateEngineInfo();
    }
    
    private void updateEngineInfo() {
        int engineType = ChessySettings.active().engineType();
        String info = ChessyEngineManager.getEngineInfo(this, null, engineType);
        TextView infoText = findViewById(R.id.engine_info);
        infoText.setText(info);
    }
}
```

### D. Add to AndroidManifest.xml (jika diperlukan)

```xml
<!-- Permissions untuk access model file -->
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />

<!-- Features -->
<uses-feature
    android:name="android.hardware.neon"
    android:required="false" />
```

## Step 6: Testing

### A. Manual Testing - Direct Binary

```bash
# Test libmaia3.so via UCI protocol
cd chessEngine/src/main/cpp/build

# Create test input
cat > test.uci << 'EOF'
uci
isready
position fen rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1
go depth 15
quit
EOF

# Run test
./libmaia3.so --model ../../../maia3-5m.onnx < test.uci

# Expected output:
# id name Maia 3
# id author Facebook Chess
# readyok
# info depth 1 score cp 25 pv e2e4
# info depth 2 score cp 20 pv d2d4 d7d5
# ...
# bestmove e2e4 ponder e7e5
```

### B. Java Unit Test

```java
public class EngineTest extends AndroidTestCase {
    
    @Test
    public void testMaia3Engine() {
        Context context = getContext();
        File modelFile = ChessyEngineManager.getMaiaModelPath(context);
        
        assertNotNull("Model file should exist", modelFile);
        assertTrue("Model file should be readable", modelFile.canRead());
        
        ChessyEngine.Analysis result = ChessyMaia.analyze(
            context,
            modelFile,
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            10
        );
        
        assertTrue("Analysis should be OK", result.ok);
        assertNotNull("Move should not be null", result.move);
        assertTrue("Move should be valid", result.move.length() == 4 || result.move.length() == 5);
    }
    
    @Test
    public void testEngineManager() {
        Context context = getContext();
        ChessySettings.init(context);
        
        // Test auto mode
        ChessySettings.active().setEngineType(ChessySettings.ENGINE_AUTO);
        assertTrue("Auto engine should be available", 
            ChessyEngineManager.isEngineAvailable(context, null, ChessySettings.ENGINE_AUTO));
        
        // Test specific engines
        boolean maia3Available = ChessyEngineManager.isEngineAvailable(
            context, null, ChessySettings.ENGINE_MAIA3
        );
        Log.i("TEST", "Maia3 available: " + maia3Available);
    }
}
```

### C. Run Diagnostics

```java
// Di Activity/Fragment
public void runDiagnostics() {
    ChessyEngineTest.runDiagnostics(getContext(), null);
    ChessyEngineTest.testEngineAvailability(getContext(), null);
    ChessyEngineTest.compareEnginePerformance(getContext(), null);
    ChessyEngineTest.displayEngineConfig(getContext());
}
```

## Step 7: Troubleshooting

### Issue: `maia binary not found`
```bash
# Check if libmaia3.so exists
find . -name "libmaia3.so"

# If not found:
# 1. Run build.sh again
# 2. Verify NDK path is correct
# 3. Check CMakeLists.txt configuration
```

### Issue: `ONNX Runtime error`
```bash
# Check ONNX Runtime installation
pkg list-installed | grep onnxruntime

# If not installed:
pkg install onnxruntime-dev

# Check version
pkg show onnxruntime-dev | grep Version
```

### Issue: `Model file not found`
```bash
# Verify model file location
adb shell find /data/data/<package> -name "*.onnx"

# Or in Java:
File modelFile = ChessyEngineManager.getMaiaModelPath(context);
Log.d("DEBUG", "Model: " + (modelFile != null ? modelFile.getAbsolutePath() : "NOT FOUND"));
```

### Issue: `Inference too slow`
```
Penyebab:
1. CPU-only inference (normal untuk ONNX tanpa GPU)
2. Depth search terlalu dalam
3. ONNX Runtime tidak optimal

Solusi:
1. Reduce search depth (default 15 for Maia3)
2. Enable GPU jika tersedia
3. Cache inference results
4. Use smaller model variant
```

## Step 8: Performance Optimization

### A. Reduce Latency
```java
// Use lower depth for Maia3
int depth = engineType == ChessySettings.ENGINE_MAIA3 ? 15 : 20;
ChessyEngineManager.analyze(context, paths, fen, depth, lines);
```

### B. Cache Results
```java
// Simple cache implementation
private static final Map<String, ChessyEngine.Analysis> cache = new LinkedHashMap<>();

public static ChessyEngine.Analysis analyzeWithCache(String fen, int depth) {
    String key = fen + "_" + depth;
    if (cache.containsKey(key)) {
        return cache.get(key);
    }
    ChessyEngine.Analysis result = ChessyEngineManager.analyze(...);
    cache.put(key, result);
    return result;
}
```

### C. Parallel Analysis
```java
// Analyze dengan multiple engines untuk comparison
ExecutorService executor = Executors.newFixedThreadPool(2);

Future<ChessyEngine.Analysis> sf = executor.submit(() -> 
    ChessyUci.analyze(context, fen, depth)
);
Future<ChessyEngine.Analysis> maia = executor.submit(() -> 
    ChessyMaia.analyze(context, modelFile, fen, depth)
);

ChessyEngine.Analysis sfResult = sf.get();
ChessyEngine.Analysis maiaResult = maia.get();
```

## Step 9: Distribution

### For Release APK
```bash
# Ensure libs are included
./gradlew assembleRelease

# Verify APK contents
unzip -l app/release/app-release.apk | grep "libmaia3.so"

# Should output:
# lib/arm64-v8a/libmaia3.so
```

### For Source Distribution
```bash
# Include necessary files
git add chessEngine/src/main/cpp/
git add chessEngine/src/main/java/dev/xzyyysh/chessengine/engine/ChessyMaia.java
git add chessEngine/src/main/java/dev/xzyyysh/chessengine/engine/ChessyEngineManager.java
git add chessEngine/src/main/java/dev/xzyyysh/chessengine/engine/ChessyEngineTest.java
git add MAIA3_INTEGRATION.md
git add MAIA3_QUICK_START.md

git commit -m "Add Maia3 engine support via ONNX Runtime"
git push origin feature/maia3-integration
```

## Checklist Completion

- [ ] Install build tools (clang, cmake, NDK, ONNX Runtime)
- [ ] Compile libmaia3.so via build.sh
- [ ] Copy libmaia3.so to libs/arm64-v8a/
- [ ] Verify maia3-5m.onnx exists
- [ ] Update ChessyLive.java to use ChessyEngineManager
- [ ] Add engine selection UI
- [ ] Run diagnostics via ChessyEngineTest
- [ ] Test all 3 engine types (auto, stockfish, maia3)
- [ ] Performance test & benchmark
- [ ] Integration with APK build
- [ ] Final testing on device

## Support

Jika ada masalah:
1. Check logs via `adb logcat | grep Chessy`
2. Run diagnostics: `ChessyEngineTest.runDiagnostics()`
3. Verify build output: `file build/libmaia3.so`
4. Check model file: `ls -lh maia3-5m.onnx`

---

**Last Updated**: 2026-12-11
**Status**: Ready for Implementation
