# Integrasi Maia3 Chess Engine

## Overview

Dokumentasi ini menjelaskan bagaimana mengintegrasikan **Maia3** (ONNX-based chess engine) sebagai pilihan engine tambahan di dalam aplikasi chess engine Anda, bersama dengan Stockfish.

## Struktur File

```
chessEngine/
├── src/main/java/dev/xzyyysh/chessengine/
│   └── engine/
│       ├── ChessyEngine.java      (Main engine - Native via libcee.so)
│       ├── ChessyUci.java         (Stockfish via UCI protocol)
│       └── ChessyMaia.java        (Maia3 via UCI protocol) ← NEW
├── src/main/cpp/
│   ├── maia3_bridge.cpp           (C++ wrapper untuk ONNX) ← NEW
│   └── CMakeLists.txt             (Build config) ← NEW
└── maia3-5m.onnx                  (Model file - sudah ada)
```

## Cara Kerja

### 1. ChessyEngine.java (Native via libcee.so)
- Engine utama menggunakan JNI
- Support multiple engines (ID 0-14)
- Fastest untuk production

### 2. ChessyUci.java (Stockfish via UCI)
- Jalankan binary `libstockfish.so` sebagai external process
- Komunikasi via UCI protocol (stdin/stdout)
- Format: protobuf

### 3. ChessyMaia.java (Maia3 via UCI) **← BARU**
- Jalankan binary `libmaia3.so` sebagai external process
- Komunikasi via UCI protocol (sama seperti Stockfish)
- Load file ONNX model di startup

## Kompilasi Native Bridge

### Prerequisites
```bash
# Install build tools
pkg install clang cmake onnxruntime-dev

# Atau jika menggunakan NDK:
export NDK_PATH=/path/to/android-ndk
export ABI=arm64-v8a
```

### Build Maia3 Bridge
```bash
cd chessEngine/src/main/cpp

# Create build directory
mkdir -p build
cd build

# Configure dengan CMake
cmake -DANDROID_ABI=arm64-v8a \
      -DANDROID_PLATFORM=android-21 \
      -DCMAKE_TOOLCHAIN_FILE=$NDK_PATH/build/cmake/android.toolchain.cmake \
      ..

# Compile
cmake --build . --config Release

# Output: libmaia3.so akan berada di build/
```

### Copy ke Native Library Directory
```bash
# Copy ke folder native libraries
cp libmaia3.so <project>/libs/arm64-v8a/

# Atau ke app native library directory
adb push libmaia3.so /data/data/<package>/lib/
```

## Integrasi ke Java Code

### 1. Update ChessySettings.java
Tambahkan opsi untuk memilih engine:

```java
// Di ChessySettings.java, tambahkan method:
public int engineType() {
    // 0 = auto/default, 1 = stockfish, 2 = maia3
    return sharedPreferences.getInt("engine_type", 0);
}

public void setEngineType(int type) {
    sharedPreferences.edit().putInt("engine_type", type).apply();
}
```

### 2. Update ChessyLive.java
Modifikasi untuk support multiple engines:

```java
// Di ChessyLive.java analyze method, tambahkan:
ChessyEngine.Analysis analysis = null;

switch (settings.engineType()) {
    case 1: // Stockfish
        analysis = ChessyUci.analyze(context, fen, depth);
        break;
    case 2: // Maia3
        File maiaModel = new File(context.getFilesDir(), "maia3-5m.onnx");
        analysis = ChessyMaia.analyze(context, maiaModel, fen, depth);
        break;
    default: // Native engine
        analysis = ChessyEngine.analyze(paths, fen, depth, lines);
}
```

### 3. UI/Settings
Tambahkan UI untuk memilih engine di popup atau settings:

```java
// Contoh di settings fragment:
Spinner engineSpinner = findViewById(R.id.engine_spinner);
engineSpinner.setOnItemSelectedListener((parent, view, position, id) -> {
    ChessySettings.active().setEngineType(position);
    // Restart engine dengan type baru
});
```

## Cara Kerja Maia3 Integration

```
┌─────────────────────────────────────────┐
│   Java Application (ChessyLive.java)    │
└──────────────────┬──────────────────────┘
                   │ calls
                   ▼
         ┌──────────────────────┐
         │  ChessyMaia.java     │
         │ (Java Wrapper)       │
         └──────────┬───────────┘
                    │ ProcessBuilder.start()
                    ▼
         ┌──────────────────────┐
         │  libmaia3.so         │
         │ (C++ Binary)         │
         └──────────┬───────────┘
                    │ ONNX Runtime C++ API
                    ▼
         ┌──────────────────────┐
         │  maia3-5m.onnx       │
         │ (Neural Network)     │
         └──────────────────────┘

Communication Flow:
1. Java → stdin: "uci"
2. libmaia3 → stdout: "id name Maia 3\nuciok"
3. Java → stdin: "position fen ..."
4. Java → stdin: "go depth 20"
5. libmaia3 → stdout: "info depth 1 score cp 25 pv e2e4"
6. libmaia3 → stdout: "bestmove e2e4 ponder e7e5"
```

## Flow Analisis Posisi

```java
// User requests analysis
ChessyLive.analyzePosition(fen, depth)
    ↓
// ChessyMaia wrapper handles it
ChessyMaia.analyze(context, modelFile, fen, depth)
    ↓
// 1. Start process (if not running)
ChessyMaia.start(context, maiaModel)
    → ProcessBuilder("libmaia3.so", "--model", "maia3-5m.onnx")
    → Exchange: "uci" ↔ "uciok"
    → Exchange: "isready" ↔ "readyok"
    ↓
// 2. Send position
send("position fen " + fen)
    ↓
// 3. Start search
send("go depth " + depth)
    ↓
// 4. Parse output
while (System.currentTimeMillis() < deadline) {
    String line = await(250, null)  // Poll output
    if (line.startsWith("info") && line.contains(" pv "))
        → Extract: depth, cp, mate, pv, moves
    if (line.startsWith("bestmove"))
        → Extract: best move, return Analysis
}
    ↓
// 5. Return result
Analysis { move, cp, depth, line, ok }
```

## Comparison: ChessyEngine vs ChessyUci vs ChessyMaia

| Aspek | ChessyEngine (Native) | ChessyUci (Stockfish) | ChessyMaia (Maia3) |
|-------|----------------------|----------------------|-------------------|
| **Type** | JNI/Native Library | External Process | External Process |
| **Model** | Multiple engines (0-14) | Stockfish binary | ONNX Neural Network |
| **Speed** | Fastest | Fast | Medium (GPU if available) |
| **Strength** | Very Strong (3800+ Elo) | Strong (3600+ Elo) | Medium (2600 Elo) |
| **Memory** | Low | Low | Medium (ONNX Runtime) |
| **Latency** | Direct call | IPC overhead | IPC + Inference |
| **Training** | Traditional eval | Traditional eval | Deep Learning |
| **Best For** | Production/Analysis | Backup engine | Playing humanlike moves |

## File ONNX Model

File `maia3-5m.onnx` yang sudah ada di folder ini adalah:
- **Model**: Maia3 dengan 5 juta parameter
- **Size**: ~20-30 MB
- **Input**: Board tokenization (1, 64, 97)
- **Output**: Move logits (4352 possible moves)
- **Source**: Facebook Chess Research

## Testing

```bash
# Test manual UCI protocol
echo -e "uci\nisready\nposition fen rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1\ngo depth 10\nquit" | \
./libmaia3.so --model maia3-5m.onnx
```

## Troubleshooting

### "maia binary not found"
```
→ Pastikan libmaia3.so di-compile dan tersimpan di native lib directory
→ Check: context.getApplicationInfo().nativeLibraryDir
```

### "maia handshake failed"
```
→ libmaia3.so tidak merespons "uciok"
→ Check: ONNX Runtime library tidak terinstall
→ Verify: Model file path benar
```

### "ONNX Runtime error"
```
→ ONNX Runtime versi tidak compatible
→ Model file corrupt
→ System tidak support ONNX format
```

### "Inference terlalu lambat"
```
→ CPU inference bisa lambat, enable GPU jika available
→ Kurangi depth search
→ Cache hasil inference
```

## Next Steps

1. **Compile** native bridge dengan CMake
2. **Copy** `libmaia3.so` ke native library directory
3. **Update** Java code untuk support engine selection
4. **Test** dengan ChessyMaia.analyze()
5. **Monitor** performance dan latency

## References

- **Maia3 Paper**: https://arxiv.org/abs/2102.11974
- **ONNX Runtime**: https://onnxruntime.ai/
- **UCI Protocol**: http://wbec-ridderkerk.nl/html/UCIProtocol.html
- **ChessHv3**: https://github.com/xzyyysh/ChessHv3

## License

Maia3 model: Facebook Chess Research (Academic/Research Use)
Integration code: Same as your project license
