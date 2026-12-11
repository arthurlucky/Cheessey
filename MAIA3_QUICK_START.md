# Maia3 Integration Summary

## ✅ Files Created

Berikut adalah file-file yang telah dibuat untuk integrasi Maia3:

### 1. Java Classes

#### `ChessyMaia.java` 
- **Lokasi**: `src/main/java/dev/xzyyysh/chessengine/engine/ChessyMaia.java`
- **Fungsi**: UCI wrapper untuk Maia3 (sama seperti ChessyUci untuk Stockfish)
- **Fitur**:
  - Load ONNX model via native bridge
  - Proses UCI protocol via stdio
  - Parse info dan bestmove
  - Thread-safe operation
  - Timeout handling

#### `ChessyEngineManager.java`
- **Lokasi**: `src/main/java/dev/xzyyysh/chessengine/engine/ChessyEngineManager.java`
- **Fungsi**: Central engine manager untuk memilih dan menjalankan engine
- **Fitur**:
  - Support 3 mode: Auto, Stockfish, Maia3
  - Auto detection engine availability
  - Fallback mechanism
  - Model path resolution

#### `ChessySettings.java` (Updated)
- **Lokasi**: `src/main/java/dev/xzyyysh/chessengine/ChessySettings.java`
- **Fitur baru**:
  - `engineType()` - Get engine selection
  - `setEngineType()` - Set engine
  - `engineName()` - Get engine display name
  - Constants: ENGINE_AUTO, ENGINE_STOCKFISH, ENGINE_MAIA3

### 2. Native Code

#### `maia3_bridge.cpp`
- **Lokasi**: `src/main/cpp/maia3_bridge.cpp`
- **Fungsi**: C++ wrapper untuk ONNX Runtime
- **Fitur**:
  - Load ONNX model file
  - Implement UCI protocol
  - Handle "uci", "isready", "position", "go" commands
  - Graceful shutdown

#### `CMakeLists.txt`
- **Lokasi**: `src/main/cpp/CMakeLists.txt`
- **Fungsi**: Build configuration untuk compile native bridge
- **Target**: libmaia3.so

#### `build.sh`
- **Lokasi**: `src/main/cpp/build.sh`
- **Fungsi**: Build script dengan auto-detection NDK dan ONNX Runtime
- **Usage**: `bash build.sh`

### 3. Documentation

#### `MAIA3_INTEGRATION.md`
- **Lokasi**: Root folder
- **Konten**:
  - Architecture overview
  - Compilation instructions
  - Integration guide
  - Testing procedures
  - Troubleshooting

## 🔧 Compilation Steps

### Prerequisites
```bash
# Install build tools (Termux/Android)
pkg install clang cmake

# Install ONNX Runtime (atau download binary)
pkg install onnxruntime-dev

# Set environment (opsional, auto-detected)
export NDK_PATH=/path/to/android-ndk
export ONNXRUNTIME_PATH=/usr/local
```

### Build Native Bridge
```bash
cd chessEngine/src/main/cpp

# Make build script executable
chmod +x build.sh

# Run build
./build.sh

# Output: build/libmaia3.so
```

### Copy to Project
```bash
# Option 1: Copy to libs folder
mkdir -p libs/arm64-v8a
cp src/main/cpp/build/libmaia3.so libs/arm64-v8a/

# Option 2: Copy to app native directory
adb push src/main/cpp/build/libmaia3.so /data/data/<package>/lib/
```

## 📝 Integration Checklist

- [ ] **Compile** `libmaia3.so` via build.sh
- [ ] **Copy** `libmaia3.so` ke native lib directory
- [ ] **Verify** `maia3-5m.onnx` sudah ada di project
- [ ] **Update** UI/Settings untuk engine selection dropdown
- [ ] **Replace** analyze calls dengan `ChessyEngineManager.analyze()`
- [ ] **Test** setiap engine type:
  - [ ] Native engine (ENGINE_AUTO dengan native available)
  - [ ] Stockfish (ENGINE_STOCKFISH)
  - [ ] Maia3 (ENGINE_MAIA3)
  - [ ] Auto mode (ENGINE_AUTO)

## 🚀 Usage Example

### Sebelumnya (Hanya Native/Stockfish)
```java
// ChessyLive.java
ChessyEngine.Analysis analysis = ChessyEngine.analyze(paths, fen, depth, lines);
```

### Sesudahnya (Multi-Engine)
```java
// ChessyLive.java
ChessyEngine.Analysis analysis = ChessyEngineManager.analyze(
    context, paths, fen, depth, lines
);
```

### UI Example
```java
// Settings Activity
int[] engines = {
    ChessySettings.ENGINE_AUTO,
    ChessySettings.ENGINE_STOCKFISH,
    ChessySettings.ENGINE_MAIA3
};
String[] labels = {"Auto", "Stockfish", "Maia 3"};

spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels));
spinner.setOnItemSelectedListener((parent, view, position, id) -> {
    ChessySettings.active().setEngineType(engines[position]);
    ChessyEngineManager.stopAll();
    // Restart dengan engine baru
});
```

## 📊 Architecture Diagram

```
┌─────────────────────────────────────────┐
│   ChessyLive (Main Analysis Loop)       │
└──────────────────┬──────────────────────┘
                   │
                   ▼
         ┌──────────────────────────┐
         │ ChessyEngineManager      │
         │ (Engine Selection)       │
         └────────┬─────────────────┘
                  │
         ┌────────┴─────────┬──────────────┐
         │                  │              │
         ▼                  ▼              ▼
    ┌────────┐         ┌────────┐    ┌────────┐
    │ Native │         │Stockfish    │ Maia3  │
    │Engine  │         │ (UCI)      │ (UCI)  │
    │(JNI)   │         └────────┘    └────┬───┘
    └────────┘                            │
                                          ▼
                                    ┌────────────┐
                                    │libmaia3.so │
                                    │(C++ Bridge)│
                                    └─────┬──────┘
                                          │
                                          ▼
                                    ┌────────────┐
                                    │ ONNX Rt    │
                                    │ + maia3-   │
                                    │ 5m.onnx    │
                                    └────────────┘
```

## 🧪 Testing

### Manual Test UCI Protocol
```bash
# Test libmaia3.so directly
./libmaia3.so --model maia3-5m.onnx << 'EOF'
uci
isready
position fen rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1
go depth 10
quit
EOF
```

### Java Test
```java
// Test ChessyMaia
File model = new File(context.getFilesDir(), "maia3-5m.onnx");
ChessyEngine.Analysis result = ChessyMaia.analyze(
    context, 
    model, 
    "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
    10
);

Log.i("TEST", "Best move: " + result.move);
Log.i("TEST", "Evaluation: " + result.cp + " cp");
Log.i("TEST", "Depth: " + result.depth);
```

## 📋 File Structure After Integration

```
chessEngine/
├── src/main/
│   ├── java/dev/xzyyysh/chessengine/
│   │   ├── engine/
│   │   │   ├── ChessyEngine.java      (Native - existing)
│   │   │   ├── ChessyUci.java         (Stockfish - existing)
│   │   │   ├── ChessyMaia.java        (Maia3 - NEW)
│   │   │   ├── ChessyEngineManager.java (Manager - NEW)
│   │   │   └── ...
│   │   ├── ChessySettings.java        (Updated)
│   │   └── live/
│   │       └── ChessyLive.java        (Use ChessyEngineManager)
│   │
│   └── cpp/
│       ├── maia3_bridge.cpp           (NEW)
│       ├── CMakeLists.txt             (NEW)
│       └── build.sh                   (NEW)
│
├── libs/arm64-v8a/
│   └── libmaia3.so                    (NEW - compiled)
│
├── maia3-5m.onnx                      (Already exists)
│
└── MAIA3_INTEGRATION.md               (NEW - Documentation)
```

## ⚙️ Key Configuration

### Engine Selection Storage
- **Key**: `engine_type`
- **Values**: 0 (auto), 1 (stockfish), 2 (maia3)
- **Storage**: SharedPreferences

### Model File Locations (Priority)
1. `context.getCacheDir() + "/maia3-5m.onnx"`
2. `context.getFilesDir() + "/maia3-5m.onnx"`
3. `context.getExternalFilesDir() + "/maia3-5m.onnx"`
4. Project folder root (dev)

## 🐛 Common Issues & Solutions

| Issue | Cause | Solution |
|-------|-------|----------|
| `maia binary not found` | libmaia3.so tidak di-compile | Jalankan `build.sh` |
| `maia handshake failed` | ONNX Runtime tidak terinstall | `pkg install onnxruntime-dev` |
| `ONNX Runtime error` | Model file corrupt | Verify `maia3-5m.onnx` integrity |
| `Inference terlalu lambat` | CPU-only inference | Enable GPU jika tersedia |
| `Model not found` | File path salah | Check getMaiaModelPath() |

## 📚 References

- **Maia3 GitHub**: https://github.com/CSSLab/maia
- **ONNX Runtime**: https://onnxruntime.ai/
- **UCI Protocol**: http://wbec-ridderkerk.nl/html/UCIProtocol.html
- **Android NDK**: https://developer.android.com/ndk

## 🎯 Next Steps

1. ✅ Compile native bridge
2. ✅ Copy libmaia3.so ke libs folder
3. ✅ Update ChessyLive.java untuk use ChessyEngineManager
4. ✅ Add UI for engine selection
5. ✅ Test setiap engine mode
6. ✅ Monitor performance & latency
7. ✅ Optimize jika diperlukan

---

**Created**: 2026-12-11
**Integration Type**: Via JNI + Native ONNX Bridge
**Status**: Ready for Implementation
